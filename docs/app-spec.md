# AIHOT Android 壳：实现规格（v1）

## 目标

把 `https://aihot.news` 包装成 Android 应用，网页负责内容与响应式布局，原生壳负责：

- 正确的视口（不强制 980px 宽视口，保持站点 `width=device-width` 断点：≤960 手机壳 / ≥961 桌面壳）
- 边到边显示 + 系统栏 / 刘海 / 输入法 inset 处理
- 主题同步（站点 `data-theme` + `--bg` / `--surface` → 状态栏、导航栏、WebView 底色、下拉刷新指示器）
- 返回键：页内弹层 → 网页历史 → 首页 → 双击退出
- 下拉刷新（原生手势，全宽度可用）
- 外链 / 下载 / 文件上传 / 错误页 / 进程崩溃恢复
- 手机与平板：同一套壳，靠站点断点自然适配；壳本身只做 inset 与手势适配

## 工程结构（无 Gradle，直接 aapt2 + javac + d8）

```
aihot-android/
├── app/
│   ├── AndroidManifest.xml
│   ├── res/...
│   └── src/main/java/news/aihot/app/
│       ├── MainActivity.java          # 装配、WebView 配置、返回、外链、错误页
│       ├── ThemeController.java       # 颜色解析 + 系统栏同步
│       ├── ShellBridge.java           # @JavascriptInterface
│       ├── Js.java                    # 注入脚本常量
│       ├── PullToRefreshLayout.java   # 原生 PTR（委托）
│       ├── WebDownloader.java         # 下载（委托）
│       └── FileChooser.java           # <input type=file>（委托）
└── tools/build-apk.sh
```

包名 `news.aihot.app`，`minSdk 26`，`targetSdk 35`，Java 8 语法，无 AndroidX / 无第三方依赖。

## 关键约定

### WebView 配置

```java
settings.setUseWideViewPort(false);      // 关键：保持 width=device-width 语义
settings.setLoadWithOverviewMode(false);
settings.setSupportZoom(false);
settings.setJavaScriptEnabled(true);
settings.setDomStorageEnabled(true);
settings.setSupportMultipleWindows(true); // target=_blank 交给 onCreateWindow
settings.setMediaPlaybackRequiresUserGesture(true);
settings.setMixedContentMode(MIXED_CONTENT_NEVER_ALLOW);
webView.setOverScrollMode(OVER_SCROLL_NEVER);
```

### JS Bridge：`AihotShell`

注入对象名 `AihotShell`，方法：

| 方法 | 参数 | 说明 |
| --- | --- | --- |
| `theme(json)` | JSON 字符串 `{dark,bg,surface,modal}` | 颜色为 `#rrggbb`；`modal` 为页内弹层是否打开（`html.style.overflow==="hidden"`） |
| `ready()` | – | 页面完成首帧 |

原生在 `onPageFinished` 注入 `Js.THEME_WATCHER`，`MutationObserver` 监听 `html[data-theme]` / `data-font`，并监听 `prefers-color-scheme`。

### 返回（先问网页）

`Js.BACK_SCRIPT` 返回：

- `"closable"`：存在 `[role="dialog"][aria-modal="true"]`，已派发 Escape（站点 `useModal` 监听 keydown）；原生不计数
- `"handled"`：`history.back()` 或 `location.assign("/")`；原生不计数
- `"root"`：在首页根路径；走双击退出（时间窗 900ms）

每次 `onPageStarted` / URL 变化清空 `lastBackAt`。

### 主题

站点 token：浅色 `--bg:#faf9f6`、`--surface:#ffffff`；深色 `--bg:#13191c`、`--surface:#1a2226`。站点启动脚本会先设 `data-theme`，因此 `onPageFinished` 注入后立刻可读。冷启动兜底用系统夜间模式。

### 下拉刷新

原生 `PullToRefreshLayout`：仅当网页 `canScrollVertically(-1)==false`、单指、纵向向下、超过 touch slop 时接管；`modal` 打开时禁用。刷新 = `webView.reload()`（保留站点自己的数据刷新逻辑不动，站点在 WebView 里 `navigator.standalone` 为 false，不会重复接管）。

### 外链

`aihot.news` 及其子域 → 应用内加载；其它 `http(s)` / `mailto:` / `tel:` / `intent:` → 系统处理。`target=_blank` 由 `onCreateWindow` 捕获后同样按此策略处理。

### 平板

- 站点在 ≤960 CSS px 使用手机壳（PhoneBar + 底部 Tab），≥961 px 使用桌面壳（左侧 Sidebar）；壳不做强制缩放、不覆盖视口。
- 壳只处理：横屏刘海（左右 inset）、分屏 / 折叠屏尺寸变化（`configChanges` 接管，不重建 Activity、不重载网页）、系统字体缩放不强制改写（`textZoom=100` 保持设计，避免断点被撑破）。
- 超过 960px 时站点无底部 Tab，原生下拉刷新仍可用。

---

## 实现状态（v1.0.0，已落地）

已按上述规格实现，并在 Pixel 6（411×914 dp）与 Nexus 10（1280×800 dp）模拟器上验证。与规格的差异 / 补充：

- **分享**：Android WebView 没有 Web Share API，`Js.SHARE_SHIM` 覆盖 `navigator.share`，经 `ShellBridge.share(title, url, text)` 调起系统分享面板；`navigator.share({files})` 未实现，站点海报的「保存图片」走普通 https 下载。
- **原生下拉刷新**：`PullToRefreshLayout` 是唯一刷新入口；没有伪造 `navigator.standalone`，避免和站点自带 PTR 双重触发。站点在 WebView 内 `display-mode` 为 browser，因此自带 PTR 不会接管。
- **错误页**：只处理主框架网络错误与 SSL 错误；HTTP 4xx/5xx 交给站点自己的错误边界渲染。
- **WebView 崩溃恢复**：`onRenderProcessGone` 销毁并重建 WebView，重新加载当前 URL。
- **调试构建**：`build-apk.sh --debug` 产出可调试包（`android:debuggable`），MainActivity 仅在 debuggable 构建里开启 `WebView.setWebContentsDebuggingEnabled(true)`；release 包不开启。
- **字体**：`setTextZoom(100)`；同时开启双指缩放作为放大替代。
- **验证发现**：软件渲染模拟器（swiftshader）下 `adb screencap` 可能漏掉 WebView 文本图层，属截图管线问题；WebView DevTools 的 `Page.captureScreenshot` 可得到正确像素，真机不受影响。

---

## v1.1.0 变更

- **返回栈**：`NAV_HOOK` 把干净的 tab 根（`/` `/hot` `/daily` `/leaderboard` `/more`，无 query/hash）的 `pushState` 改写成 `replaceState`，切 tab 不再累积历史。`MainActivity.handleBack()` 顺序：弹层 → 干净 tab 根直接 `confirmExit()` → 否则 `HISTORY_BACK_SCRIPT` 回退 → 无历史回精选。
- **下拉刷新**：`PullToRefreshLayout` 引入 `MIN_REFRESH_MS = 1000`，`setRefreshing(false)` 在不足 1 秒时延迟到满 1 秒再回弹；旋转周期 900ms。
- **底部导航**：`Js.TAB_BAR_CSS` 通过 `TAB_BAR_INJECT` 注入，仅 `@media (max-width:960px)` 生效；nav 本身透明，内层 grid 变成 60px 高、22px 圆角、毛玻璃 + 描边 + 阴影的悬浮卡片，激活项用 `--accent-soft` 胶囊底。站点原有的点击、激活态、角标与路由保持不变。


---

## v1.1.1 变更

- 图标：用户提供的 AI + 火焰标（JPEG 白底），按色度提取透明通道、裁边，放在 108dp 画布的 60dp 宽；深墨径向背景；新增 Android 13 monochrome 层（`mipmap-anydpi-v33`）与同款启动页。
- Tab 按压反馈：`TAB_BAR_INJECT` 在 pointerdown 时给 tab 加 `.aihot-pressed`（scale 0.92 / accent 16% 底），pointerup/cancel/click 清除；CSS 增加 `touch-action: manipulation` 与 `-webkit-tap-highlight-color: transparent`；毛玻璃 blur 22px → 16px。
- 恢复保护：`restoreState` 后若 WebView 仍是 `about:blank`，450ms 后重新加载起始 URL，避免把空白页持久化。

---

## v1.2.0 变更

- 图标：气泡 + AIHot 字标（原图自带 alpha，1508×1063），62dp 宽，奶油渐变背景；移除了单色主题层（文字/奶油细节不适合剪影）。
- Tab 高亮：`TAB_BAR_INJECT` 注入 `.aihot-tab-pill`，按 `location.pathname` 立即定位（不等待 aria-current 更新），`translateX` 240ms 过渡；目标 tab 加 `.aihot-tab-target` 提前上色。
- 页面切换：`NAV_HOOK` 在顶层 tab 之间设置 `__aihotTabPending`，等站点 `aria-current` 更新时给 `main#main` 加 220ms `aihotTabIn`；1.5s 兜底。
- 历史：tab 切换恢复普通 `pushState`；原生返回在干净 tab 根直接双击退出，子页仍用 `history.state.idx` 回退。


---

## v1.2.1 变更

- 移除 1.2.0 的滑动高亮（`.aihot-tab-pill`、`.aihot-tab-target`）和页面淡入（`main#main.aihot-tab-enter`）。
- 恢复 `a[aria-current='page'] { background: var(--accent-soft) }`，tab 点击后直接切换。
- 保留 `pointerdown` 的即时按压反馈（scale .95 / accent 14%）与 `touch-action: manipulation`。
- `NAV_HOOK` 只保留 history 包装与 `ping`；不再做 tab 间 track/fade。

---

## v1.3.0 变更

- 图标：DuoAImon 品牌包 `D_1024.png`，原图深墨底 `#000214` + 渐变 D；tile 76/108dp，D 内容约 56dp，落在可见圆内。
- 启动页：同一 tile 80% + 深墨圆盘；`splash_icon_bg` 改回 `#000214`。
- 不提供 Android 13 单色层；桌面名称/包名暂不变。


---

## v1.4.0 变更

- `app_name` / launcher label 改为 `DuoAImon`；包名 `news.aihot.app` 不变。
- 图标白天/暗色双资源：`mipmap-anydpi-v26`（白底 D，89dp）与 `mipmap-night-anydpi-v26`（深墨 D，76dp）；`drawable-night-*` 提供暗色 splash。
- Android 无全彩日/夜图标官方 API；`-night` 资源是否刷新由启动器决定，Pixel Launcher 会缓存。保留单色主题层暂缺。


---

## v1.4.1 变更

- 图标前景改为透明 D（56/108dp），背景拆成独立 layer；移除 89dp/76dp 整块 tile，修复部分启动器把前景当整块图标缩放导致的“logo 忽大忽小”。
- 规范：108dp 画布、72dp 可见圆、66dp 安全区；D 56dp = 52% 画布 / 78% 可见圆 / 85% 安全区。
- 背景：白天 `#fefdff`，暗色 `#000214`；日/夜资源与 1.4.0 相同。


---

## v1.4.2 变更

- D 宽度 56 -> 54/108dp；最远点约 33.9dp，仍落在 66dp 安全区。
- 透明前景 + 独立背景结构不变；其余行为与 1.4.1 相同。


---

## v1.4.3 变更

- D 宽度 54 -> 52/108dp；最远点约 32.7dp，仍落在 66dp 安全区。
- 其余行为与 1.4.2 相同。


---

## v1.4.4 变更

- D 宽度 52 -> 50/108dp；左下角最远点约 31.4dp，留出更大圆边余量。
- 其余行为与 1.4.3 相同。


---

## v1.4.5 变更

- 开屏 D 从 74% 画布收到 50% 画布，修复 Android 12+ 系统 splash 圆形遮罩裁切。
- `splash_bg`（旧系统）logo 层 104dp -> 140dp；其余不变。


---

## v1.4.7 / v1.4.8 变更

- 手机精选页：`main#main div.pb-6>section.card` 增加 12px 上外边距，分隔顶部 精选/全部 与“当前热点”卡片。
- splash 源图 96dp -> 288dp，解决系统 splash 约 240dp 显示时的放大模糊；D 仍为画布 50%。


---

## v1.4.9 变更

- D 宽度 50 -> 52/108dp；最远点约 32.7dp，仍落在 66dp 安全区。
- 其余与 1.4.8 相同（288dp 高清 splash、精选页 12px 间距、日/夜图标）。


---

## v1.5.0 变更

- 桌面图标固定白底：删除 night adaptive icon 及 night foreground，只保留 `#fefdff` 背景 + 透明 D。
- 开屏 splash 仍保留日/夜盘（`drawable-night-*`）。
- D 52dp、288dp 高清 splash、精选页 12px 间距不变。


---

## v1.5.2 变更

- 开屏固定白底：新增 `Theme.AIHot.Splash` 启动主题，`splash_bg_fixed`/`splash_circle_fixed` 固定 `#fefdff`；删除 `drawable-night-*`。
- MainActivity 在 `super.onCreate` 前 `setTheme(R.style.Theme_AIHot)`；页面仍按正常主题。
- 图标仍为固定白底 52dp；1.5.0 的桌面图标修复保留。


---

## v1.5.3 / v1.5.4 变更

- 1.5.3：application 和 activity 均使用 `Theme.AIHot.Splash`；MainActivity 切回正常主题。用于 MIUI 先读 application 主题的启动窗口。
- 1.5.4：Manifest 增加 `maxAspectRatio=2.4` 与 `android.max_aspect=2.4`，适配 MIUI 全面屏/防 letterbox。
- MIUI per-app 的“全面屏显示/全屏显示”开关仍需用户在系统设置中确认。


---

## v1.5.5 变更

- 系统状态栏/导航栏颜色和图标明暗改为**跟随页面主题**：显式设置 statusBarColor/navigationBarColor、清除半透明标志、关闭对比度 scrim、decor 背景铺页面底色；同时保留 API 30 WindowInsetsController 与旧 OEM 兼容标志。
- `onResume` / `onWindowFocusChanged` / `onConfigurationChanged` 都会按当前页面主题重新应用。
- 解决“系统暗黑 + app 浅色（或反之）时上下系统栏与 app 不一致”的情况；1.5.3/1.5.4 的 Redmi splash/maxAspect 修复保留。


---

## v1.5.6 变更

- 内部页面主题持久化（SharedPreferences）并在首帧用于窗口/根背景/系统栏；无记录时浅色兜底，消除系统深色 + app 浅色时的黑色中间层。
- Redmi 的系统启动页颜色由 MIUI 决定，app 不改；Redmi 上仍可能黑 splash，但 splash 后直接进入浅色 app。
