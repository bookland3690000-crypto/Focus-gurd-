# Focus Guard — Installation & Sync Guide

## 1. Android App Build & Installation

### Build Debug / Release APK
```bash
gradle :app:assembleDebug
```
The generated APK will be located at:
`app/build/outputs/apk/debug/app-debug.apk`

Install on an Android device via ADB:
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## 2. Chrome Extension Installation (Desktop / ChromeOS)

1. Open Google Chrome and navigate to `chrome://extensions/`.
2. Enable **Developer mode** in the top-right corner.
3. Click **Load unpacked** and select the `chrome-extension/` directory from this repository.
4. Click the **Focus Guard** extension icon -> **Configure Token / Import JSON**.

### Synchronizing Rules & Active Timer
You have two ways to sync your Android Focus Guard app with Chrome:
- **Option A — Live Localhost Bridge (Recommended with ADB or ChromeOS):**
  1. Forward the local sync port from your connected Android device:
     ```bash
     adb forward tcp:48321 tcp:48321
     ```
  2. In the Android app, open **Blocker -> Sync & Test** and copy your 12-character **Pairing Token**.
  3. Paste the token into the Chrome Extension **Options** page and click **Save & Sync Now**.
- **Option B — Sync Bundle JSON Export:**
  1. In the Android app, open **Blocker -> Sync & Test -> Export File** (or **Copy JSON**).
  2. In the Chrome Extension **Options** page, upload or paste `focus-guard-sync.json` and click **Import Rules & Timer State**.

---

## 3. Platform Architecture & Enforcement Scope
- **Chrome Desktop / Chromium (via Extension):** Enforces Blocked vs. Allowed websites using `chrome.declarativeNetRequest` with priority rules (explicit allow > specific subdomain/path > general block) and selectively filters YouTube channels, video URLs, and distraction keywords while keeping educational lectures accessible.
- **Android Built-In Study Browser:** Enforces all website and YouTube rules natively inside the app during active focus sessions.
- **Android Platform Transparency:** Due to Android's app sandboxing, ordinary Android apps cannot inspect or block individual videos inside the official YouTube mobile app or alter standard Chrome mobile tabs without an extension.
