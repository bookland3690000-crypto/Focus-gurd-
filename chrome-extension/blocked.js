const QUOTES = [
  "Discipline beats motivation.",
  "Your future self is watching.",
  "One more distraction is one less achievement.",
  "Stay consistent.",
  "Do the work. Earn the result."
];

const params = new URLSearchParams(window.location.search);
document.getElementById("category-badge").textContent =
  (params.get("category") || "FOCUS GUARD").toUpperCase();
document.getElementById("reason-text").textContent =
  params.get("reason") || "Blocked by Focus Guard distraction rules.";
document.getElementById("target-text").textContent = params.get("target") || "";

const quoteIdx = Math.floor(Math.random() * QUOTES.length);
document.getElementById("motivational-quote").textContent = `"${QUOTES[quoteIdx]}"`;

function formatClock(totalSeconds) {
  const safe = Math.max(0, Math.floor(totalSeconds));
  const m = String(Math.floor(safe / 60)).padStart(2, "0");
  const s = String(safe % 60).padStart(2, "0");
  return `${m}:${s}`;
}

async function refreshTimer() {
  const { syncPayload } = await chrome.storage.local.get(["syncPayload"]);
  const timer = syncPayload?.timer;
  if (!timer) {
    document.getElementById("time-remaining").textContent = "ACTIVE";
    return;
  }
  if (timer.status === "RUNNING" && timer.targetEndEpochMs > 0) {
    const rem = Math.ceil((timer.targetEndEpochMs - Date.now()) / 1000);
    document.getElementById("time-remaining").textContent = formatClock(rem);
  } else {
    document.getElementById("time-remaining").textContent = formatClock(
      timer.remainingSeconds || 0
    );
  }
}

document.getElementById("return-btn").addEventListener("click", () => {
  if (window.history.length > 1) {
    window.history.back();
  } else {
    window.location.href = "https://en.wikipedia.org";
  }
});

refreshTimer();
setInterval(refreshTimer, 1000);
