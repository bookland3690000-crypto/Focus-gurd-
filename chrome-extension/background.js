const DEFAULT_CONFIG = {
  bridgeUrl: "http://127.0.0.1:48321",
  pairingToken: "",
  lastSyncAt: 0,
  lastSyncError: "",
  syncPayload: null
};

chrome.runtime.onInstalled.addListener(async () => {
  const stored = await chrome.storage.local.get(Object.keys(DEFAULT_CONFIG));
  await chrome.storage.local.set({ ...DEFAULT_CONFIG, ...stored });
  chrome.alarms.create("focus-guard-sync", { periodInMinutes: 0.5 });
  await applyDeclarativeRules();
});

chrome.runtime.onStartup.addListener(async () => {
  await syncFromAndroidBridge();
  await applyDeclarativeRules();
});

chrome.alarms.onAlarm.addListener(async (alarm) => {
  if (alarm.name === "focus-guard-sync") {
    await syncFromAndroidBridge();
  }
});

chrome.tabs.onUpdated.addListener(async (tabId, changeInfo, tab) => {
  if (!changeInfo.url && changeInfo.status !== "loading") return;
  const targetUrl = changeInfo.url || tab?.url || "";
  if (!targetUrl.startsWith("http")) return;

  const { lastSyncAt, pairingToken } = await chrome.storage.local.get(["lastSyncAt", "pairingToken"]);
  if (pairingToken && Date.now() - (lastSyncAt || 0) > 5000) {
    await syncFromAndroidBridge();
  }
});

chrome.runtime.onMessage.addListener((message, sender, sendResponse) => {
  if (message?.type === "SYNC_NOW") {
    syncFromAndroidBridge().then(sendResponse);
    return true;
  }
  if (message?.type === "IMPORT_JSON") {
    importSyncJson(message.payload).then(sendResponse);
    return true;
  }
  if (message?.type === "SAVE_CONNECTION") {
    chrome.storage.local
      .set({
        bridgeUrl: message.bridgeUrl || "http://127.0.0.1:48321",
        pairingToken: (message.pairingToken || "").trim()
      })
      .then(() => syncFromAndroidBridge())
      .then(sendResponse);
    return true;
  }
  if (message?.type === "OPEN_BLOCKED_PAGE" && sender?.tab?.id) {
    const reason = encodeURIComponent(message.reason || "Distraction blocked");
    const target = encodeURIComponent(message.target || "");
    const category = encodeURIComponent(message.category || "YouTube");
    const url = chrome.runtime.getURL(
      `blocked.html?reason=${reason}&target=${target}&category=${category}`
    );
    chrome.tabs.update(sender.tab.id, { url });
    sendResponse({ ok: true });
    return false;
  }
  return false;
});

async function syncFromAndroidBridge() {
  const { bridgeUrl, pairingToken } = await chrome.storage.local.get([
    "bridgeUrl",
    "pairingToken"
  ]);
  if (!pairingToken) {
    return { ok: false, error: "Pairing token not configured yet." };
  }
  try {
    const cleanBase = (bridgeUrl || "http://127.0.0.1:48321").replace(/\/+$/, "");
    const response = await fetch(`${cleanBase}/api/v1/sync`, {
      headers: {
        "X-FocusGuard-Token": pairingToken
      }
    });
    if (!response.ok) {
      const errText = `Bridge returned HTTP ${response.status}`;
      await chrome.storage.local.set({ lastSyncError: errText });
      return { ok: false, error: errText };
    }
    const payload = await response.json();
    await chrome.storage.local.set({
      syncPayload: payload,
      lastSyncAt: Date.now(),
      lastSyncError: ""
    });
    await applyDeclarativeRules();
    return { ok: true, payload };
  } catch (err) {
    const message = err?.message || "Unable to reach Focus Guard Android bridge";
    await chrome.storage.local.set({ lastSyncError: message });
    return { ok: false, error: message };
  }
}

async function importSyncJson(rawJson) {
  try {
    const parsed = typeof rawJson === "string" ? JSON.parse(rawJson) : rawJson;
    if (!parsed || !parsed.timer) {
      return { ok: false, error: "Invalid Focus Guard sync JSON format." };
    }
    await chrome.storage.local.set({
      syncPayload: parsed,
      lastSyncAt: Date.now(),
      lastSyncError: ""
    });
    await applyDeclarativeRules();
    return { ok: true, payload: parsed };
  } catch (err) {
    return { ok: false, error: err?.message || "Failed to parse JSON" };
  }
}

function computeSpecificityPriority(pattern, isAllow) {
  const clean = (pattern || "").toLowerCase().replace(/^www\./, "");
  const [hostPart, ...pathParts] = clean.split("/");
  const labelCount = hostPart.split(".").filter(Boolean).length;
  const pathBonus = pathParts.join("/").length > 0 ? 50 : 0;
  // Priority rules:
  // 1. More specific domain/subdomain/path gets higher base priority
  // 2. At equal specificity, ALLOW gets +1 over BLOCK
  return labelCount * 10 + pathBonus + (isAllow ? 2 : 1);
}

const ADULT_SHIELD_DOMAINS = [
  "pornhub.com", "pornhubpremium.com", "xvideos.com", "xvideos2.com", "xnxx.com", "xnxx.health",
  "xhamster.com", "xhamster.desi", "redtube.com", "youporn.com", "tube8.com", "spankbang.com",
  "eporner.com", "hqporner.com", "beeg.com", "txxx.com", "vjav.com", "javhd.com", "missav.com",
  "jable.tv", "supjav.com", "rule34.xxx", "nhentai.net", "hanime.tv", "e-hentai.org",
  "exhentai.org", "fakku.net", "onlyfans.com", "fansly.com", "chaturbate.com", "stripchat.com",
  "bongacams.com", "cam4.com", "myfreecams.com", "livejasmin.com", "brazzers.com", "bangbros.com",
  "realitykings.com", "naughtyamerica.com", "efukt.com", "motherless.com", "literotica.com",
  "sex.com", "porn.com", "tnaflix.com", "drtuber.com", "nuvid.com", "4tube.com", "thumbzilla.com",
  "ixxx.com", "fuq.com", "erome.com", "fapello.com", "coomer.su", "kemono.su", "fetlife.com",
  "ashleymadison.com", "adultfriendfinder.com", "fling.com", "omegle.com", "chatroulette.com",
  "camwhores.tv", "manyvids.com", "clips4sale.com", "imagefap.com", "porntrex.com",
  "yespornplease.sx", "daftsex.com", "faphouse.com", "hclips.com", "voyeurhit.com", "vporn.com",
  "3movs.com", "keezmovies.com", "extremetube.com", "mofos.com", "babes.com", "twistys.com",
  "digitalplayground.com", "teamskeet.com", "wicked.com", "evilangel.com", "vixen.com",
  "tushy.com", "blacked.com", "deeper.com", "slayed.com", "porn300.com", "xtube.com",
  "youjizz.com", "jizzbunker.com", "sunporno.com", "analdin.com", "empflix.com"
];

const ADULT_REGEX_FILTERS = [
  "^https?://([^/]+\\.)?(xxx|porn|sex|adult|sexy|webcam)(/|$|\\?)",
  "(porn|hentai|nsfw|chaturbate|stripchat|onlyfans|xvideos|xhamster|pornhub|redtube|youporn|rule34|nhentai)"
];

async function applyDeclarativeRules() {
  const existing = await chrome.declarativeNetRequest.getDynamicRules();
  const removeRuleIds = existing.map((r) => r.id);

  const { syncPayload } = await chrome.storage.local.get(["syncPayload"]);
  const timer = syncPayload?.timer;
  const isProtectionActive =
    Boolean(timer?.protectionActive) &&
    (timer?.protectionMode !== "CUSTOM" || timer?.customBlockWebsites !== false);

  if (!isProtectionActive) {
    if (removeRuleIds.length > 0) {
      await chrome.declarativeNetRequest.updateDynamicRules({ removeRuleIds });
    }
    return;
  }

  const addRules = [];
  let nextId = 1;
  const blockedPageUrl = chrome.runtime.getURL("blocked.html?category=Website");

  const blockedSites = Array.isArray(syncPayload.blockedWebsites)
    ? syncPayload.blockedWebsites
    : [];
  const allowedSites = Array.isArray(syncPayload.allowedWebsites)
    ? syncPayload.allowedWebsites
    : [];

  for (const rule of blockedSites) {
    if (!rule?.pattern) continue;
    const urlFilter = rule.includeSubdomains
      ? `||${rule.pattern}^`
      : `|https://${rule.pattern}/`;
    addRules.push({
      id: nextId++,
      priority: computeSpecificityPriority(rule.pattern, false),
      action: {
        type: "redirect",
        redirect: {
          url: `${blockedPageUrl}&reason=${encodeURIComponent(
            "Blocked website rule: " + rule.pattern
          )}&target=${encodeURIComponent(rule.pattern)}`
        }
      },
      condition: {
        urlFilter,
        resourceTypes: ["main_frame"]
      }
    });
  }

  if (timer?.blockAdultSites !== false) {
    const adultCategoryUrl = chrome.runtime.getURL("blocked.html?category=" + encodeURIComponent("Adult / NSFW Shield"));
    for (const domain of ADULT_SHIELD_DOMAINS) {
      addRules.push({
        id: nextId++,
        priority: 5,
        action: {
          type: "redirect",
          redirect: {
            url: `${adultCategoryUrl}&reason=${encodeURIComponent(
              "Blocked by Adult / NSFW Shield (" + domain + ")"
            )}&target=${encodeURIComponent(domain)}`
          }
        },
        condition: {
          urlFilter: `||${domain}^`,
          resourceTypes: ["main_frame"]
        }
      });
    }
    for (const regexFilter of ADULT_REGEX_FILTERS) {
      addRules.push({
        id: nextId++,
        priority: 4,
        action: {
          type: "redirect",
          redirect: {
            url: `${adultCategoryUrl}&reason=${encodeURIComponent(
              "Blocked by Adult / NSFW Shield"
            )}&target=${encodeURIComponent("Adult / NSFW content")}`
          }
        },
        condition: {
          regexFilter,
          resourceTypes: ["main_frame"]
        }
      });
    }
  }

  for (const rule of allowedSites) {
    if (!rule?.pattern) continue;
    const urlFilter = rule.includeSubdomains
      ? `||${rule.pattern}^`
      : `|https://${rule.pattern}/`;
    addRules.push({
      id: nextId++,
      priority: computeSpecificityPriority(rule.pattern, true),
      action: { type: "allow" },
      condition: {
        urlFilter,
        resourceTypes: ["main_frame"]
      }
    });
  }

  await chrome.declarativeNetRequest.updateDynamicRules({
    removeRuleIds,
    addRules
  });
}
