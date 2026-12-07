async function loadExisting() {
  const { bridgeUrl, pairingToken } = await chrome.storage.local.get([
    "bridgeUrl",
    "pairingToken"
  ]);
  if (bridgeUrl) document.getElementById("bridge-url").value = bridgeUrl;
  if (pairingToken) document.getElementById("pairing-token").value = pairingToken;
}

document.getElementById("save-conn-btn").addEventListener("click", () => {
  const bridgeUrl = document.getElementById("bridge-url").value.trim();
  const pairingToken = document.getElementById("pairing-token").value.trim();
  const msg = document.getElementById("conn-msg");
  msg.textContent = "Connecting...";
  chrome.runtime.sendMessage(
    { type: "SAVE_CONNECTION", bridgeUrl, pairingToken },
    (res) => {
      msg.style.color = res?.ok ? "#22c55e" : "#ef4444";
      msg.textContent = res?.ok ? "Synced successfully!" : res?.error || "Sync failed.";
    }
  );
});

document.getElementById("json-file").addEventListener("change", (event) => {
  const file = event.target.files?.[0];
  if (!file) return;
  const reader = new FileReader();
  reader.onload = () => {
    document.getElementById("json-input").value = reader.result || "";
  };
  reader.readAsText(file);
});

document.getElementById("import-json-btn").addEventListener("click", () => {
  const raw = document.getElementById("json-input").value.trim();
  const msg = document.getElementById("import-msg");
  chrome.runtime.sendMessage({ type: "IMPORT_JSON", payload: raw }, (res) => {
    msg.style.color = res?.ok ? "#22c55e" : "#ef4444";
    msg.textContent = res?.ok
      ? "Rules imported and declarativeNetRequest updated!"
      : res?.error || "Import failed.";
  });
});

loadExisting();
