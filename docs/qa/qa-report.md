# AIHOT Android — QA report

**Result: 23 PASS / 1 FAIL / 1 BLOCKED** (25 checks)

| | |
| --- | --- |
| App under test | `news.aihot.app` 1.0.0 (versionCode 1) |
| Final APK | `dist/aihot-1.0.0.apk` — sha256 `40fcdc1febf61772571336556fe5cee9bbbba7c281f93c602fe1661268baf4fe` (also the build installed on the phone) |
| Intermediate builds | `109df86f…` (first release) → `b2429526…` (back-script inert/visibility fix + new icons) → `7f5a129e…` (overlay-before-history in `handleBack`) → **`40fcdc1f…` (final)** |
| Debug APK | sha256 `7c9730b9154849c7f7c8f4a5c6582271df7042b220176e95f5bfc80edde52116` (predates the 20:26 back-script/icon changes) |
| Devices | `aihot_test` Pixel 6 — 1080×2400 @420 dpi = 412×842 CSS dp; `aihot_tablet` Nexus 10 — 2560×1600 @320 dpi = 1280×744 CSS dp |
| OS / WebView | Android 15 (API 35), `com.google.android.webview` 124.0.6367.219, Chrome installed |
| Method | Real `adb input tap` / keyevent for native gestures; CDP (`Runtime.evaluate`, `Page.captureScreenshot`) for the web layer on debuggable builds; `uiautomator dump` for native error-panel bounds |
| Screenshots | `docs/qa/screens/` (listed at the end) |

### Builds actually exercised

* **Tablet:** debug APK `7c9730b9…` (pre-fix) for layout, navigation, PTR, error, upload, deep-link, share, kill tests.
* **Phone, release `109df86f…`:** test 1 (cold start) and the portrait baseline.
* **Phone, debug `7c9730b9…` (CDP-driven):** tests 3 (rotation), 8, 9, 10, 13, 14, 15, 16, 17, 22 — the only way to assert “no reload” / modal state without a debuggable build.
* **Phone, release `40fcdc1f…` (final artifact, installed at 20:42):** re-ran the back checks (8, 9), the splash (1), the tab bar (2) and APK hygiene (24); left installed and launched.
* Build lineage while QA was running: `109df86f…` → `b2429526…` (BACK_SCRIPT now ignores inert/hidden dialogs + new icons; fixed the root double-back) → `7f5a129e…` (overlay-first ordering in `handleBack`) → `40fcdc1f…` (final). Theme, IME, PTR and layout code are untouched by these changes, so those results carry over; the back checks were re-run on each relevant build and the final verdict is for `40fcdc1f`.

---

## Results

| # | Check | Verdict | Evidence (one line) |
| --- | --- | --- | --- |
| 1 | Cold start, phone: splash → site, dark status icons, no white flash, content below status bar | **PASS** | Splash `#faf9f6` (page colour) + logo; blank frame same colour (no white); `mLastAppearance=LIGHT_STATUS_BARS LIGHT_NAVIGATION_BARS`; uiautomator WebView top = 128 px. `phone-01-splash-newbuild.png`, `phone-01-coldstart-splash.png`, `phone-01-final-release-home.png` |
| 2 | Phone portrait 412 dp: brand bar + 5-tab bottom nav, tab bar above gesture nav | **PASS** | 412×842 CSS; tabs 精选/热点/日报/模型榜/我的 centred at y=2270 px, gesture pill below. `phone-02-final-release-tabbar.png`, `phone-01-coldstart-loaded.png` |
| 3 | Phone landscape: reflow without reload, no notch/status-bar overlap | **PASS** | 866×364 CSS; JS marker and `scrollY=600` preserved → no reload; brand bar below status bar, tabs above nav. `phone-03-landscape-adb.png`, `phone-03-landscape-cdp.png` |
| 4 | Tablet landscape 1280 dp: desktop shell, sidebar links work, content renders | **PASS** | 1280×744 CSS, 180 px sidebar, no bottom tabs; real taps on /daily and /hot changed page (`h1` + 12/3 articles). `tablet-00-baseline-cdp.png`, `tablet-04-daily-cdp.png`, `tablet-04-hot-cdp.png`, `tablet-04-desktop-adb-bars.png` |
| 5 | Tablet portrait: phone shell at 800 dp, then back | **PASS** | Rotate → 800×1224 CSS, phone shell + tabs, JS marker preserved (no reload); back → 1280×744 desktop. `tablet-05-portrait-cdp.png`, `tablet-05-portrait-adb.png` |
| 6 | Multi-resize `wm size 1200x1600` → reset: no reload/crash | **PASS** | 600×744 CSS phone shell, JS marker preserved, PID unchanged (4112), no crash; reset restores 1280 CSS. `tablet-06-wmsize-1200x1600-cdp.png` |
| 7 | Tap feed item → article; BACK → feed | **PASS** | Real tap on title → `/items/imgp55…` (h1 + 19 paragraphs); `KEYCODE_BACK` → `/`. `tablet-07-article-cdp.png` |
| 8 | BACK twice at home root: toast “再按一次退出”, second press exits | **PASS** | Final build `40fcdc1f`: toast captured, second press within 900 ms exits to launcher (`topResumedActivity=…nexuslauncher`). Old build `109df86f` was a silent no-op (inert/closed search dialog matched the old selector) — fixed. `phone-08-back1-final-apk.png` |
| 9 | Search overlay (magnifier) + BACK → overlay closes, app stays | **PASS (final build)** | On `40fcdc1f`: 日报 → 精选 → open search → BACK (IME) → BACK closes the overlay and stays on 精选 (no history move). Pre-fix builds `109df86f`/`b2429526` navigated to 日报 — fixed by overlay-first `handleBack`. `phone-09-open-with-history-final.png` → `phone-09-back-with-history-final.png` (old failure: `phone-09-back-with-history-newbuild.png`) |
| 10 | Bottom tabs switch pages; BACK from a non-home tab | **PASS** | Taps → /hot, /daily, /leaderboard, /more (h1 热点 / AI 日报 / 模型榜 / 我的); BACK from 我的 → 模型榜 (history back, normal web semantics). `phone-10-tab-*.png`, `phone-10-back-from-me.png` |
| 11 | External link → browser/chooser | **PASS** | Article “打开原文” (`target=_blank`) → `com.android.chrome/…TabbedModeFirstRunActivity`; app returns intact. `tablet-11-external-chrome-adb.png` |
| 12 | Share → native share sheet | **PASS** | 更多操作 → 分享链接 → `com.android.intentresolver/.ChooserActivityLauncher`, sheet shows the item URL + targets. `tablet-12-menu-open-cdp.png`, `tablet-12-share-sheet-adb.png` |
| 13 | Night mode: site + native bars switch | **PASS** | `uimode night yes` → `data-theme=dark`, `--bg #13191c`, bars dark (no LIGHT flags); `night no` → light + `LIGHT_STATUS_BARS LIGHT_NAVIGATION_BARS`. `phone-13-night-on.png`, `phone-13-night-off.png` |
| 14 | 我的 → 外观 深色/浅色/跟随系统: instant, status bar follows | **PASS** | Theme flips in <1 s, JS marker persists (no reload), no path change; bar appearance flips with it. `phone-14-me-before-cdp.png`, `phone-14-dark-adb.png`, `phone-14-light-adb.png` |
| 15 | Cold start with system dark + 跟随系统: first frame dark | **PASS** | Launch frames all `#13191c` (splash/blank/content), no bright flash; status icons light. `phone-15-dark-coldstart-frame.png`, `phone-15-dark-coldstart-loaded.png` |
| 16 | Pull-to-refresh (phone + tablet) | **PASS** | Native indicator (teal arrow) visible during swipe; JS marker gone afterwards → page reloaded, feed usable. `phone-16-ptr-indicator.png`, `phone-16-ptr-after.png`, `tablet-16-ptr-indicator-adb.png` |
| 17 | PTR while a sheet/modal is open must not fire | **PASS** | Poster sheet open (`html.style.overflow=hidden`); swipe down → no reload (marker persists). Same on phone search overlay. `tablet-17-poster-modal-cdp.png` |
| 18 | Offline → error panel 重试 / 在浏览器中打开; retry recovers | **PASS** | Airplane mode + reload → panel “无法连接到 AIHOT / 设备当前处于离线状态…” + both buttons; network on + tap 重试 → home with 20 articles. `tablet-18-offline-error-adb.png`, `tablet-18-offline-recovered-cdp.png` |
| 19 | Downloads (Markdown export / poster) | **BLOCKED (env)** | App shows “开始下载：aihot-…md 保存到系统“下载”目录” and enqueues; emulator image has no `DownloadService` component → row stuck `status=190`, `current_bytes=0`, no file in `/sdcard/Download`. `tablet-19-download-toast.png` |
| 20 | File upload (/feedback): picker opens, cancel keeps page usable | **PASS** | Attachment button → system Photo Picker (`…media.photopicker.PhotoPickerGetContentActivity`); BACK cancels; textarea still accepts input. `tablet-20-feedback-cdp.png`, `tablet-20-filepicker-adb.png` |
| 21 | Deep link `VIEW https://aihot.news/hot` → app opens /hot | **FAIL** | System resolves the URL to Chrome (`IntentDispatcher`), not the app. Explicit `-n news.aihot.app/.MainActivity -a VIEW -d …/hot` correctly loads `/hot`. `tablet-21-deeplink-result.png` |
| 22 | IME: focus search, type, viewport resizes, nothing hidden | **PASS** | `innerHeight` 842 → 530, input at top visible, text “AIHOT” entered, results area above keyboard. `phone-22-ime-keyboard.png`, `phone-22-ime-typed.png` |
| 23 | `am kill` while on article → reopen from recents → recovers | **PASS** | Task brought back, article URL restored, new PID, no crash loop; crash buffer empty. `tablet-23-recovered-cdp.png` |
| 24 | APK hygiene | **PASS** | Final APK `40fcdc1f…`: v2+v3 verified; RSA 4096, `CN=AIHOT App, OU=Mobile, O=AIHOT, L=Beijing, ST=Beijing, C=CN`; package `news.aihot.app` 1.0.0; minSdk 26 / targetSdk 35; INTERNET + ACCESS_NETWORK_STATE; launchable `news.aihot.app.MainActivity`; icon `res/mipmap-anydpi-v26/ic_launcher.xml`, label AIHOT |
| 25 | logcat crash scan | **PASS** | No `FATAL EXCEPTION` / `Process: news.aihot.app`; crash buffer contains only a `UiAutomation` tool-process crash from `uiautomator dump`. Chromium lines are benign (missing wasm cache dir, variations seed). |

---

## DEFECTS

### D1 — BACK did not close a page modal when the WebView had history (MEDIUM, **FIXED in final build**)

**Expected (spec / test 9):** with the search overlay open, BACK closes the overlay and keeps the current page (“页内弹层 → 网页历史 → 首页 → 双击退出”).

**Actual on `109df86f` / `b2429526`:** on any page reached by in-app navigation (history length > 1), BACK walked the WebView history instead. Example: 精选 → 日报 → 精选 → open search → BACK (dismisses IME) → BACK landed on the **AI 日报** page; the overlay disappeared only because the route changed.

**Cause:** `MainActivity.handleBack()` checked `web.canGoBack()` **before** evaluating the page script, so the native history branch always won whenever history existed (the 20:26 script fix only handled closed/inert overlays).

**Fix verified in `40fcdc1f`:** `handleBack()` now runs `Js.OVERLAY_SCRIPT` first and consumes the press when a visible dialog/menu or `html[style*=overflow:hidden]` is present; history/`canGoBack()` runs only after that. Re-test with history: the overlay closes, the page stays on 精选, the app stays foreground.

**Steps:** launch → 日报 tab → 精选 tab → tap magnifier → BACK (IME) → BACK.
**Evidence final:** `phone-09-open-with-history-final.png` (overlay open with history) → `phone-09-back-with-history-final.png` (home, overlay closed, no navigation).
**Historical failure evidence:** `phone-09-back-with-history-newbuild.png`; control `phone-09-freshroot-back-newbuild.png`.

### D2 — Deep links to https://aihot.news open Chrome instead of the app (MEDIUM, product decision)

**Expected (test 21):** `am start -a VIEW -d https://aihot.news/hot` opens the app on `/hot`.

**Actual:** `topResumedActivity = com.android.chrome/…TabbedModeFirstRunActivity`; `cmd package resolve-activity` lists both `news.aihot.app.MainActivity` and Chrome's `IntentDispatcher`, and Chrome wins as the BROWSER-role default. The app itself is fine: an intent addressed to the component loads `/hot` immediately and `onNewIntent` works.
**Evidence:** `tablet-21-deeplink-result.png`; logcat `START … cmp=com.android.chrome/com.google.android.apps.chrome.IntentDispatcher`.
**Note:** the manifest deliberately uses `autoVerify="false"`; making the app the default handler needs a verified App Link (`assetlinks.json`), otherwise this is expected Android behaviour.

### D3 — Downloads cannot complete on this emulator image (BLOCKED, environment)

**Expected (test 19):** DownloadManager notification + file under `/sdcard/Download`.

**Actual:** the app correctly routes the “导出 Markdown” download to `DownloadManager` (toast + row in `downloads.db`, `status=190 STATUS_QUEUED`, `current_bytes=0`, `notificationpackage=news.aihot.app`), but this system image's `com.android.providers.downloads` declares **no `DownloadService`** (`am startservice …/.DownloadService` → “Not found”), so the queue is never processed and no file/notification appears. `dumpsys download` is also SELinux-denied for shell. Treat as environment limitation, not an app defect.

---

## NOTES

1. **Tablet screencap quirk (confirmed, not an app bug).** `adb exec-out screencap` on `aihot_tablet` omits GPU-composited WebView text layers (swiftshader): feed rows show only “AI 评分/收藏” markers and blank bodies. `Page.captureScreenshot` over CDP renders the identical page correctly (`tablet-00-baseline-cdp.png` vs `tablet-04-desktop-adb-bars.png`). All tablet layout evidence therefore uses CDP; adb captures were used only for system bars/IME/pickers.
2. **Back-handling history:** pre-20:26 builds returned `closable` forever because the site always mounts an `inert`, off-screen search `[role=dialog][aria-modal="true"]`; BACK at the root showed no toast and never exited (`tablet-08-back1-toast-adb.png` shows no toast; after test-only DOM removal the toast appeared: `tablet-08-back1-toast-after-dialog-removed.png`). The dialog check was fixed in `b2429526`, and the modal-vs-history ordering in `40fcdc1f`; both re-verified on the final artifact.
3. **One transient bar frame:** one cold-start capture in dark mode showed light system-bar areas for a single frame (content already dark). Not reproducible in a tighter capture sequence; first content frame and splash are dark. No full-screen white flash in either theme.
4. **Deep link / Chrome first run:** the fresh emulator has never completed Chrome's first-run, so external links land on “Welcome to Chrome” rather than the article. App-side routing is correct; device setup issue.
5. **Downloads test needs a real device / Play image** (or a system image whose DownloadProvider includes `DownloadService`).
6. **Tooling artifact:** `FATAL EXCEPTION: UiAutomation` in logcat comes from the `uiautomator dump` process, not from `news.aihot.app`.
7. Debug builds only enable WebView DevTools; release has no CDP, so release checks used screenshots + `dumpsys` + package/DB inspection. The final artifact changed twice during the run (`b2429526` → `7f5a129e` → `40fcdc1f`); every back verdict above is for the installed `40fcdc1f`, verified by hashing the on-device `base.apk`.
8. State restored: rotation 0, `wm size reset`, network on, night mode off, final release `40fcdc1f` installed and launched on `aihot_test`; tablet stopped.

---

## Evidence index (docs/qa/screens)

| Area | Files |
| --- | --- |
| Launch / layout | `phone-01-splash-newbuild.png`, `phone-09-open-with-history-final.png` (final-build splash + icon), `phone-01-coldstart-splash.png`, `phone-01-coldstart-loaded.png`, `phone-01-final-release-home.png`, `phone-02-final-release-tabbar.png`, `phone-03-landscape-adb.png`, `phone-03-landscape-cdp.png` |
| Tablet shell / resize | `tablet-00-baseline-cdp.png`, `tablet-04-daily-cdp.png`, `tablet-04-hot-cdp.png`, `tablet-04-desktop-adb-bars.png`, `tablet-05-portrait-cdp.png`, `tablet-05-portrait-adb.png`, `tablet-06-wmsize-1200x1600-cdp.png` |
| Navigation | `tablet-07-article-cdp.png`, `phone-10-tab-hot.png`, `phone-10-tab-daily.png`, `phone-10-tab-leaderboard.png`, `phone-10-tab-me.png`, `phone-10-back-from-me.png` |
| Back handling | `phone-08-back1-final-apk.png` (final), `phone-09-open-with-history-final.png` → `phone-09-back-with-history-final.png` (final), `phone-08-back1-newbuild-adb.png`, `phone-09-freshroot-back-newbuild.png`, `phone-09-open-with-history.png`, `phone-09-back1-keyboard-hidden.png`, `phone-09-back-with-history-newbuild.png` (historical failure), `tablet-08-back1-toast-adb.png`, `tablet-08-back1-toast-after-dialog-removed.png` |
| Theme | `phone-13-night-on.png`, `phone-13-night-off.png`, `phone-14-me-before-cdp.png`, `phone-14-dark-adb.png`, `phone-14-light-adb.png`, `phone-15-dark-coldstart-frame.png`, `phone-15-dark-coldstart-loaded.png` |
| PTR / offline | `phone-16-ptr-indicator.png`, `phone-16-ptr-after.png`, `tablet-16-ptr-indicator-adb.png`, `tablet-18-offline-error-adb.png`, `tablet-18-offline-recovered-adb.png`, `tablet-18-offline-recovered-cdp.png` |
| Integrations | `tablet-11-external-chrome-adb.png`, `tablet-12-menu-open-cdp.png`, `tablet-12-share-sheet-adb.png`, `tablet-19-download-toast.png`, `tablet-19-download-adb.png`, `tablet-20-feedback-cdp.png`, `tablet-20-filepicker-adb.png`, `tablet-21-deeplink-result.png`, `phone-22-ime-keyboard.png`, `phone-22-ime-typed.png` |
| Recovery | `tablet-23-recovered-cdp.png`, `tablet-23-recovered-adb.png` |


---

## Post-QA rebuild (Lead note, 2026-10-24 21:17)

After this report was written, the launcher/splash **resources only** were replaced with the user's
mascot icon (flame reading a newspaper, warm cream adaptive background + splash mark). No Java code,
manifest logic or WebView behaviour changed.

- Behaviour build tested above: `40fcdc1f…`
- Shipping build: `a75d69ec9840ec5508841e82c845c70acd07323d57fa939f3276d1c1a20336bd` (354,080 bytes)
- Lead re-check on Pixel 6 (API 35): release APK installs, launches, loads the site, and the mascot
  icon appears in the launcher app drawer; screenshot `docs/qa/screens/lead-final-icon-drawer.png`.
- Therefore tests 1/8/9/24 remain representative of the shipping build; only resource bytes differ.

---

## v1.1.0 targeted regression (Lead, 2026-10-27)

The three UX changes were implemented after the 25-item QA above. Scope: back-stack semantics, pull-to-refresh timing, and the floating glass tab bar (CSS only). No changes to downloads, uploads, sharing, external links or error handling.

| # | Check | Result | Evidence |
|---|---|---|---|
| R1 | Switch 精选 → 热点 → 日报 by real taps: `history.length` stays 1 (tab switches are `replaceState`, not `pushState`) | PASS | CDP on debug 1.1.0: `idx` advances but `history.length` does not; `docs/screens/phone-back-toast.png` |
| R2 | At `/daily` (after tab switches) press back: page stays on 日报 and shows "再按一次退出" instead of walking back through tabs | PASS | `docs/screens/phone-back-toast.png` |
| R3 | Second back within 900 ms exits the app (launcher becomes top activity) | PASS | Pixel 6 emulator |
| R4 | Open an article, press back: returns to the tab it came from, not to another tab | PASS | Pixel 6 emulator (debug + release) |
| R5 | Pull-to-refresh: indicator still spinning after release, settles after ~1 s instead of flashing | PASS | `docs/screens/phone-pull-to-refresh.png` |
| R6 | Floating glass tab bar: phone portrait, phone landscape, tablet portrait, light + dark page, real taps | PASS | `docs/screens/phone-portrait-home.png`, `phone-landscape-home.png`, `tablet-portrait-home.png` |
| R7 | APK metadata / signature for 1.1.0 | PASS | `versionCode 2 / 1.1.0`, v2+v3, same certificate, sha256 `ad4a8fe3…` |

Known environment caveat: on this API 35 emulator the **status bar background** sometimes stayed light after switching the system to dark (SystemUI had produced ANRs earlier in the session). The page, glass bar and content correctly turn dark; the theme code is identical to the v1.0.0 build QA verified, so this needs a real-device check rather than a code change.

Not re-run on 1.1.0: the full 25-item matrix (layout/rotation/downloads/uploads/share/IME/offline). Those paths were untouched, and the 1.0.0 results remain the reference.


---

## v1.1.1 targeted regression (Lead, 2026-10-29)

Scope: the AI + flame launcher icon and the tab-bar press feedback. No routing, refresh, download, upload or error-handling code changed.

| # | Check | Result | Evidence |
|---|---|---|---|
| P1 | Launcher icon: adaptive foreground, deep-ink background, Android 13 monochrome layer, splash mark | PASS | `docs/screens/app-icon-launcher.png`, `design/preview/current-icon*.png` |
| P2 | Pointer down on a tab immediately scales it to 0.92 and paints the accent pill; pointer up restores; real taps still navigate | PASS | CDP: `transform: matrix(0.92…)`, `backgroundColor` accent 16%; `docs/screens/phone-tab-pressed.png` |
| P3 | Glass card blur reduced to 16px; card still renders with radius/border/shadow and active pill | PASS | `docs/screens/phone-portrait-home.png` |
| P4 | 1.1.1 installs, launches and loads the site | PASS | Pixel 6 emulator, versionName 1.1.1 / versionCode 3 |

Note: during this session the emulator's resolver temporarily failed (about:blank); after the DNS recovered the app loaded normally. A defensive guard now reloads the start URL if a restored WebView is still `about:blank`.

---

## v1.2.0 targeted regression (Lead, 2026-10-29)

Scope: playful AIHot launcher icon, and smoother tab switching (sliding highlight + page fade). Back semantics were re-verified because tab navigation now writes normal history again.

| # | Check | Result | Evidence |
|---|---|---|---|
| A1 | Launcher icon: cream adaptive background + 62dp playful mark + splash | PASS | `docs/screens/app-icon-launcher.png`, `design/preview/current-icon.png` |
| A2 | Tab highlight: path-based pill slides 0% → 100% with a 240ms ease; target label switches to accent immediately | PASS | CDP: `translateX(100%)` within 350ms; `docs/screens/phone-portrait-home.png` |
| A3 | Page transition between tab roots: 220ms fade/rise on `main#main` | PASS | CDP: `main.aihot-tab-enter` during the switch |
| A4 | Press feedback still immediate; real taps navigate | PASS | `docs/screens/phone-tab-pressed.png` |
| A5 | Back at a tab root exits (double press), even though the history now contains tab switches | PASS | `/hot` + back stayed on `/hot` with the toast; second back reached the launcher |
| A6 | 1.2.0 installs / launches / loads the site | PASS | Pixel 6, versionName 1.2.0 / versionCode 4 |

Note: normal `pushState` is restored for tab switches so the site's router/animation/scroll restoration work; the no-replay guarantee now lives in native back (`isCleanTabRoot → confirmExit`) rather than in a history rewrite.


---

## v1.2.1 targeted regression (Lead, 2026-10-29)

Change requested after trying 1.2.0: the sliding highlight felt less responsive than a normal tap, so it was removed entirely.

| # | Check | Result | Evidence |
|---|---|---|---|
| B1 | No `.aihot-tab-pill` in the DOM; no page fade class | PASS | CDP on 1.2.1 |
| B2 | Tab switch is immediate; the normal active background returns on the current tab | PASS | `rgba(23,107,117,.08)` on the active anchor; `docs/screens/phone-portrait-home.png` |
| B3 | Press feedback still immediate (0.95 scale + accent tint) | PASS | `docs/screens/phone-tab-pressed.png` |
| B4 | Back at a tab root still shows the exit toast and stays put; second back exits | PASS | `docs/screens/phone-back-toast.png` |
| B5 | 1.2.1 installs / launches | PASS | versionName 1.2.1 / versionCode 5 |

---

## v1.3.0 targeted regression (Lead, 2026-12-11)

Scope: launcher/splash icon only (DuoAImon D mark). App code and behaviour unchanged from 1.2.1.

| # | Check | Result | Evidence |
|---|---|---|---|
| C1 | Dark D adaptive icon at 76/108dp, D max radius ≈ 35.4dp inside the 72dp circle | PASS | `docs/screens/app-icon-launcher.png`, `design/preview/current-icon.png` |
| C2 | Splash uses the same tile on the `#000214` disc | PASS | resources / preview |
| C3 | 1.3.0 installs and launches | PASS | versionName 1.3.0 / versionCode 6 |
| C4 | App label and package unchanged (`AIHOT` / `news.aihot.app`) | NOTE | pending decision on renaming to DuoAImon |


---

## v1.4.0 targeted regression (Lead, 2026-12-11)

Scope: launcher label -> DuoAImon, and day/night icon/splash resource variants.

| # | Check | Result | Evidence |
|---|---|---|---|
| D1 | `aapt2 dump badging` reports application-label `DuoAImon`; package remains `news.aihot.app` | PASS | build output |
| D2 | Day foreground (white D tile 89dp) and night foreground (ink D tile 76dp); splash has day/night variants | PASS | `design/preview/current-icon-day.png`, `current-icon-night.png` |
| D3 | Pixel Launcher auto-swap on system dark mode | FAIL (launcher limit) | After `cmd uimode night yes`, launcher still showed the cached day icon; Android has no official full-colour day/night icon API |
| D4 | 1.4.0 installs and launches | PASS | versionName 1.4.0 / versionCode 7 |

Decision: keep the night resources (they work on launchers that re-resolve icons), but document that a guaranteed day/night swap is not possible with standard Android adaptive icons.


---

## v1.4.1 icon scaling fix (Lead, 2026-12-13)

Reported: the D looked correctly sized on vivo but oversized on another launcher. Root cause: the adaptive foreground baked a full white/ink tile (89dp/76dp), so launchers that scale/mask the foreground differently drew a larger square.

| # | Check | Result | Evidence |
|---|---|---|---|
| E1 | Foreground is now a transparent D (56/108dp), background is a separate adaptive layer | PASS | `design/preview/duo-day-night.png` |
| E2 | Safe-zone geometry: 108dp canvas / 72dp visible / 66dp safe; D max radius ≈35.2dp | PASS | generated assets |
| E3 | Launcher renders the transparent icon correctly (Pixel 6) | PASS | `docs/screens/app-icon-launcher.png` |
| E4 | 1.4.1 installs and launches | PASS | versionName 1.4.1 / versionCode 8 |
| E5 | Launcher-specific icon size (vivo vs others) | NOT REPRODUCIBLE HERE | no vivo device; transparent foreground is the standard fix, but launchers may still apply their own icon-size setting |


---

## v1.4.2 icon size tweak (Lead, 2026-12-13)

Follow-up to v1.4.1: the user asked for a slightly smaller mark.

| # | Check | Result | Evidence |
|---|---|---|---|
| F1 | D width 56dp -> 54dp; geometry 50% canvas / 75% visible / 82% safe | PASS | generated assets |
| F2 | Transparent foreground + separate background kept | PASS | `design/preview/duo-day-night.png` |
| F3 | Launcher renders at the new size (Pixel 6) | PASS | `docs/screens/app-icon-launcher.png` |
| F4 | 1.4.2 installs / launches | PASS | versionName 1.4.2 / versionCode 9 |


---

## v1.4.3 icon size tweak (Lead, 2026-12-13)

| # | Check | Result | Evidence |
|---|---|---|---|
| G1 | D width 54dp -> 52dp; geometry 48% canvas / 72% visible / 79% safe | PASS | generated assets |
| G2 | Transparent foreground + separate background kept | PASS | `design/preview/duo-day-night.png` |
| G3 | Launcher renders at the new size (Pixel 6) | PASS | `docs/screens/app-icon-launcher.png` |
| G4 | 1.4.3 installs / launches | PASS | versionName 1.4.3 / versionCode 10 |


---

## v1.4.4 icon size tweak (Lead, 2026-12-14)

User: D's lower-left corner still looked like it poked the circle edge; shrink again.

| # | Check | Result | Evidence |
|---|---|---|---|
| H1 | D width 52dp -> 50dp; geometry 46% canvas / 69% visible / 76% safe | PASS | generated assets |
| H2 | Lower-left corner max radius ≈ 31.4dp, clear of the 66dp safe zone | PASS | preview / screenshot |
| H3 | Transparent foreground + separate background kept | PASS | `design/preview/duo-day-night.png` |
| H4 | Launcher renders at the new size (Pixel 6) | PASS | `docs/screens/app-icon-launcher.png` |
| H5 | 1.4.4 installs / launches | PASS | versionName 1.4.4 / versionCode 11 |


---

## v1.4.5 splash icon clipping fix (Lead, 2026-12-14)

User reported the launch icon looked heavily cropped. Reproduced on Pixel 6 (Android 15): old 74%-of-canvas D bled outside the system splash circle; lower-left tip cut.

| # | Check | Result | Evidence |
|---|---|---|---|
| S1 | Old splash reproduces clipping | PASS (bug reproduced) | `/tmp/splash_old_0.25.png` |
| S2 | New 50%-of-canvas D fits inside system circle | PASS | `docs/screens/splash-1.4.5.png`, `docs/screens/splash-before-after.png` |
| S3 | Legacy splash_bg logo layer 104dp -> 140dp on the 140dp disc | PASS | resources |
| S4 | 1.4.5 installs / launches | PASS | versionName 1.4.5 / versionCode 12 |


---

## v1.4.7 hot-card spacing + v1.4.8 splash resolution (Lead, 2026-12-14)

| # | Check | Result | Evidence |
|---|---|---|---|
| I1 | 精选/全部 nav bottom to hot card top = 12px after fix | PASS | CDP: header 0..48, hot card y=60; `docs/screens/phone-portrait-home.png` |
| I2 | Selector `main#main div.pb-6>section.card:first-child` failed because the section is the 4th child; corrected to `main#main div.pb-6>section.card` | PASS | CDP styles / computed margin 12px |
| I3 | Splash 96dp -> 288dp source; clean cold-start frame | PASS | `docs/screens/splash-1.4.8.png` |
| I4 | 1.4.8 installs / launches | PASS | versionName 1.4.8 / versionCode 15 |


---

## v1.4.9 icon size 52dp (Lead, 2026-12-16)

User: "app logo有点小，要不 改成 52 吧".

| # | Check | Result | Evidence |
|---|---|---|---|
| J1 | D 50 -> 52/108dp; 48% canvas / 72% visible / 79% safe | PASS | generated assets |
| J2 | Splash/gap/day-night fixes retained | PASS | 1.4.8 features unchanged |
| J3 | Launcher renders at 52dp (Pixel 6) | PASS | `docs/screens/app-icon-launcher.png` |
| J4 | 1.4.9 installs / launches | PASS | versionName 1.4.9 / versionCode 16 |


---

## v1.5.0 fixed white-background icon (Lead, 2026-12-16)

User: "你还是打一版固定白底图标吧".

| # | Check | Result | Evidence |
|---|---|---|---|
| K1 | Remove `mipmap-night-anydpi-v26` + `ic_launcher_foreground_night.png`; base adaptive icon uses light background `#fefdff` | PASS | resources / fresh install |
| K2 | In system dark mode, launcher shows white icon (no dark variant) | PASS | `docs/screens/app-icon-launcher.png` (dark mode) |
| K3 | Splash day/night drawables retained; icon size still 52dp | PASS | 1.4.9 behavior retained |
| K4 | 1.5.0 installs / launches | PASS | versionName 1.5.0 / versionCode 17 |


---

## v1.5.2 fixed white splash (Lead, 2026-12-16)

User: "打开的启动页咋还是暗色的呢" — 1.5.0 only fixed the launcher icon; splash still used night resources/theme.

| # | Check | Result | Evidence |
|---|---|---|---|
| L1 | Remove `drawable-night-*`; fixed white splash colors/drawables; `Theme.AIHot.Splash` starting theme | PASS | resources |
| L2 | Dark system cold start shows white splash | PASS | `docs/screens/splash-1.5.2.png` |
| L3 | `MainActivity.onCreate` switches to normal theme before super; app page loads | PASS | CDP href https://aihot.news/ + title |
| L4 | 1.5.2 installs / launches | PASS | versionName 1.5.2 / versionCode 19 |


---

## v1.5.3 / v1.5.4 Redmi splash + fullscreen compatibility (Lead, 2026-12-17)

User reports: on vivo splash is white, on Redmi splash still black; Redmi fullscreen shows top/bottom black bars.

| # | Check | Result | Evidence |
|---|---|---|---|
| M1 | Application theme also `Theme.AIHot.Splash` (MIUI starting-window hypothesis); activity + application | PASS (build) | `app/AndroidManifest.xml` |
| M2 | Manifest declares `android:maxAspectRatio="2.4"` + `android.max_aspect=2.4` metadata | PASS (build) | `app/AndroidManifest.xml` |
| M3 | 1.5.4 installs / starts on Pixel emulator | PASS (installs; page load blocked by emulator DNS `ping: unknown host aihot.news`, not app) | versionName 1.5.4 / versionCode 21 |
| M4 | Real Redmi verification | NOT RUN | no Redmi device; requires user test + MIUI Full-screen display toggle |


---

## v1.5.5 system bars follow app theme (Lead, 2026-12-17)

User clarified the Redmi black bars are the **system status/navigation bars** when system dark and app light (or vice versa), not letterboxing.

| # | Check | Result | Evidence |
|---|---|---|---|
| N1 | ThemeController sets status/nav bar colors, contrast off, legacy + API30 appearance flags, decor background on all APIs | PASS (build) | `ThemeController.java` |
| N2 | Re-applies appearance on resume / window focus / configuration change | PASS (build) | `MainActivity.java` |
| N3 | 1.5.5 installs / starts on Pixel emulator | PASS (install); page load blocked by emulator DNS (`ping: unknown host aihot.news`) | versionName 1.5.5 / versionCode 22 |
| N4 | Redmi with system dark + app light and vice versa | NOT RUN | no Redmi device; requires user test |


---

## v1.5.6 black window flash fix (Lead, 2026-12-17)

User reported: system dark + app light → vivo white splash then black blank then light page; Redmi black splash then black blank then light page. Diagnosis: normal activity window background (`Theme.AIHot` → night `splash_bg`) follows system until WebView reports its own theme; the black blank is the app window, not the page. System splash color is OEM-controlled (vivo white / Redmi black).

| # | Check | Result | Evidence |
|---|---|---|---|
| P1 | Persist internal page theme in native prefs; use it for initial window/root/bars | PASS (build) | `ThemeController.java` |
| P2 | Light fallback before page reports (no system-dark window flash) | PASS (code + emulator) | `/tmp/sl_0.12.png` shows light error page under dark system |
| P3 | 1.5.6 installs / starts | PASS | versionName 1.5.6 / versionCode 23 |
| P4 | Redmi splash color / real Redmi | NOT RUN | OEM system splash; no Redmi device |
