(function () {
  let lastCheckedUrl = "";

  function extractVideoId(urlStr) {
    try {
      const url = new URL(urlStr);
      if (url.hostname === "youtu.be") {
        return url.pathname.replace("/", "").split("/")[0] || null;
      }
      const v = url.searchParams.get("v");
      if (v) return v;
      const parts = url.pathname.split("/").filter(Boolean);
      if (parts.length >= 2 && ["shorts", "embed", "live"].includes(parts[0])) {
        return parts[1];
      }
    } catch (_) {}
    return null;
  }

  function extractPageMetadata() {
    const titleEl =
      document.querySelector("h1.ytd-watch-metadata yt-formatted-string") ||
      document.querySelector("h2.slim-video-information-title") ||
      document.querySelector(".ytShortsVideoTitleViewModelShortsVideoTitle") ||
      document.querySelector("h1.title");
    const title = (titleEl?.textContent || document.title || "").trim();

    const channelEl =
      document.querySelector("ytd-channel-name a") ||
      document.querySelector("#channel-name a") ||
      document.querySelector("#owner #text a") ||
      document.querySelector("ytm-slim-owner-renderer a");
    const channelName = (channelEl?.textContent || "").trim();
    const channelHref = (channelEl?.getAttribute("href") || "").trim();
    return { title, channelName, channelHref };
  }

  async function evaluateCurrentPage() {
    const currentUrl = window.location.href;
    const { syncPayload } = await chrome.storage.local.get(["syncPayload"]);
    const timer = syncPayload?.timer;
    if (!timer?.protectionActive) return;

    const customMode = timer.protectionMode === "CUSTOM";
    const checkYouTube = !customMode || timer.customBlockYouTube !== false;
    const checkKeywords = !customMode || timer.customBlockKeywords !== false;

    const { title, channelName, channelHref } = extractPageMetadata();
    const videoId = extractVideoId(currentUrl);
    let decodedUrl = currentUrl;
    try { decodedUrl = decodeURIComponent(currentUrl); } catch (_) {}
    const searchable = `${title} ${channelName} ${channelHref} ${decodedUrl}`.toLowerCase();

    if (checkYouTube) {
      const blockedVideos = Array.isArray(syncPayload.blockedYouTubeVideos)
        ? syncPayload.blockedYouTubeVideos
        : [];
      const matchedVideo = blockedVideos.find(
        (v) => v?.videoId && videoId && v.videoId.toLowerCase() === videoId.toLowerCase()
      );
      if (matchedVideo) {
        triggerBlock("YouTube Video", `Blocked YouTube video (${matchedVideo.title || videoId})`, currentUrl);
        return;
      }

      const blockedChannels = Array.isArray(syncPayload.blockedYouTubeChannels)
        ? syncPayload.blockedYouTubeChannels
        : [];
      const matchedChannel = blockedChannels.find((ch) => {
        const id = (ch?.identifier || "").toLowerCase().trim();
        const idBare = id.replace(/^@/, "");
        const name = (ch?.displayName || "").toLowerCase().trim();
        const nameBare = name.replace(/^@/, "");
        return (
          (id && searchable.includes(id)) ||
          (idBare.length >= 3 && searchable.includes(idBare)) ||
          (name && searchable.includes(name)) ||
          (nameBare.length >= 3 && searchable.includes(nameBare))
        );
      });
      if (matchedChannel) {
        triggerBlock(
          "YouTube Channel",
          `Blocked YouTube channel: ${matchedChannel.displayName}`,
          currentUrl
        );
        return;
      }
    }

    function containsKeywordBoundary(haystackLower, rawKw) {
      const kw = (rawKw || "").trim().toLowerCase();
      if (!kw) return false;
      const escaped = kw.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
      const re = new RegExp(`(^|[^a-z0-9])${escaped}(?:s|es|ed|ing|er|ers|ger|gers)?(?=$|[^a-z0-9])`);
      return re.test(haystackLower);
    }

    if (
      checkKeywords &&
      (videoId ||
        currentUrl.includes("/shorts/") ||
        currentUrl.includes("/results") ||
        currentUrl.includes("/gaming") ||
        currentUrl.includes("/feed/"))
    ) {
      const eduKeywords = Array.isArray(syncPayload.educationalKeywords)
        ? syncPayload.educationalKeywords
        : [];
      const blockedKeywords = Array.isArray(syncPayload.blockedKeywords)
        ? syncPayload.blockedKeywords
        : [];

      const hasEdu = eduKeywords.some((kw) => containsKeywordBoundary(searchable, kw));
      const matchedBlocked = blockedKeywords.find((kw) => containsKeywordBoundary(searchable, kw));

      if (matchedBlocked && !hasEdu) {
        triggerBlock(
          "Smart Keyword Filter",
          `Blocked by distraction keyword: "${matchedBlocked}"`,
          currentUrl
        );
      }
    }
  }

  function triggerBlock(category, reason, target) {
    chrome.runtime.sendMessage({
      type: "OPEN_BLOCKED_PAGE",
      category,
      reason,
      target
    });
  }

  window.addEventListener("yt-navigate-finish", () => {
    setTimeout(evaluateCurrentPage, 450);
  });

  const observer = new MutationObserver(() => {
    if (window.location.href !== lastCheckedUrl) {
      lastCheckedUrl = window.location.href;
      setTimeout(evaluateCurrentPage, 500);
    }
  });
  observer.observe(document.documentElement, { childList: true, subtree: true });

  setInterval(evaluateCurrentPage, 2500);
  setTimeout(evaluateCurrentPage, 600);
})();
