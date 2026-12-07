function formatClock(totalSeconds) {
  const safe = Math.max(0, Math.floor(totalSeconds));
  const m = String(Math.floor(safe / 60)).padStart(2, "0");
  const s = String(safe % 60).padStart(2, "0");
  return `${m}:${s}`;
}

async function render() {
  const { syncPayload, lastSyncAt, lastSyncError } = await chrome.storage.local.get([
    "syncPayload",
    "lastSyncAt",
    "lastSyncError"
  ]);
  const pill = document.getElementById("protection-pill");
  const clock = document.getElementById("clock");
  const sessionLabel = document.getElementById("session-label");
  const statusMsg = document.getElementById("status-msg");

  const timer = syncPayload?.timer;
  if (timer) {
    const active = Boolean(timer.protectionActive);
    pill.textContent = active ? "ACTIVE" : "STANDBY";
    pill.className = active ? "pill active" : "pill";
    const rem =
      timer.status === "RUNNING" && timer.targetEndEpochMs > 0
        ? Math.ceil((timer.targetEndEpochMs - Date.now()) / 1000)
        : timer.remainingSeconds || 0;
    clock.textContent = formatClock(rem);
    const siteCount = (syncPayload.blockedWebsites || []).length;
    const ytCount =
      (syncPayload.blockedYouTubeChannels || []).length +
      (syncPayload.blockedYouTubeVideos || []).length;
    sessionLabel.textContent = `${timer.sessionType} • ${siteCount} sites, ${ytCount} YouTube rules`;
  }

  if (lastSyncError) {
    statusMsg.textContent = lastSyncError;
  } else if (lastSyncAt) {
    statusMsg.textContent = `Last synced: ${new Date(lastSyncAt).toLocaleTimeString()}`;
  }
}

document.getElementById("sync-btn").addEventListener("click", () => {
  document.getElementById("status-msg").textContent = "Syncing...";
  chrome.runtime.sendMessage({ type: "SYNC_NOW" }, (res) => {
    if (!res?.ok) {
      document.getElementById("status-msg").textContent = res?.error || "Sync failed";
    } else {
      render();
    }
  });
});

document.getElementById("options-btn").addEventListener("click", () => {
  chrome.runtime.openOptionsPage();
});

render();
setInterval(render, 1000);
