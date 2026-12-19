# DuoAImon for Android

把 [aihot.news](https://aihot.news) 包装成原生 Android 应用：网页负责内容与响应式布局，原生壳负责系统栏、主题、返回、刷新、下载、上传、分享和外链。手机、平板、折叠屏、分屏共用同一个包，跟随站点自身的断点自动切换「手机壳 / 桌面壳」。

> **非官方项目。** 本项目与 aihot.news 无隶属关系，也不代表官方客户端；站点内容、AIHOT 名称及相关商标归其权利人。图标与品牌素材由项目作者提供，发布/再分发前请确认你有权使用。本项目只提供 WebView 壳，不内置站点内容。

| | |
| --- | --- |
| 产物 | [`dist/DuoAImon-1.5.6.apk`](dist/DuoAImon-1.5.6.apk) · 649,981 字节 |
| SHA-256 | `eea90153e680a595a9be48a6ad42f12ebdd82e73add8cc78efd1dd785c16ecbe` |
| 包名 / 版本 | `news.aihot.app` · 1.5.6 (versionCode 23) |
| 系统 | Android 8.0+（minSdk 26）· targetSdk 35（Android 15） |
| 签名 | v2 + v3，RSA 4096，自签名；发布密钥不随仓库提供（本地 `keystore/` 已忽略） |
| 依赖 | 无 AndroidX、无第三方库；纯 framework + 手写 aapt2/d8 构建 |
| 许可证 | 代码 MIT；站点内容与品牌素材除外 |

## 安装

1. 把 `dist/DuoAImon-1.5.6.apk` 发到手机/平板，点开安装（需允许「安装未知来源应用」）；或
   `adb install -r dist/DuoAImon-1.5.6.apk`。
2. 首次打开若系统询问用浏览器还是 DuoAImon（包名 `news.aihot.app`）处理 aihot.news 链接，选它并「始终」。
3. 以后换签名重打包必须**先卸载**再装，否则会报 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`。

> 这个 APK 用自签名证书，适合侧载；**不要**用它上传 Google Play（Play 要求你自己的上传密钥）。

## v1.5.6 更新

- **修复开屏后的黑屏闪一下**：系统深色、app 内部浅色时，WebView 页面还没报告内部主题之前，`Theme.AIHot` 的普通窗口背景会按系统 night 资源显示成黑色（这正是 vivo 白 splash 后的黑色空屏，以及 Redmi 黑 splash 后那段持续更久的黑色）。1.5.6 把内部页面主题持久化到原生 SharedPreferences，并用它初始化窗口背景、根布局和系统栏；没有记录时默认浅色，不再用系统深色去铺首帧。
- **Redmi 的系统启动页仍是黑色的**：系统启动窗由 MIUI/Android 在 app 代码执行前绘制，vivo 读了我们的白色 Splash，Redmi 没读/按系统深色显示。这段属于 OEM/系统行为，1.5.6 不能把红米的系统启动页颜色改掉；它只负责让启动页结束后的 app 窗口颜色跟内部设置一致，不再多出一段黑屏。
- 实测（Pixel 模拟器，系统深色、内部浅色）：白 splash 后直接进入浅色页面，没有黑色中间层；Redmi 真机待确认。1.5.5 的栏颜色修复、Redmi splash/maxAspect、固定白底图标保留。

## v1.5.5 更新

- **系统状态栏/导航栏跟随 app 页面主题，而不是跟随系统深色模式**。你补充的“系统暗黑但 app 浅色，或反过来”正是问题所在。
- 之前 API 30+ 只设置栏图标明暗，栏底色依赖 edge-to-edge 的根背景；在 MIUI/HyperOS 上系统栏仍是系统主题色。现在 `ThemeController` 在所有 API 上都会：
  - 把 `statusBarColor` / `navigationBarColor` 显式设为页面 `--bg`；
  - 清掉半透明状态栏标志、设置 `FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS`；
  - 关闭导航栏/状态栏对比度 scrim；
  - 同时设置 `WindowInsetsController` 和兼容旧 OEM 的 `LIGHT_STATUS_BAR` / `LIGHT_NAVIGATION_BAR` 标志；
  - decorView 也铺页面底色，并在 `onResume` / `onWindowFocusChanged` 重新应用一次。
- 这样 app 浅色时栏也是浅色、图标深色；app 深色时栏也是深色、图标浅色，即使系统模式与 app 相反。
- 1.5.3/1.5.4 的 Redmi 开屏与 `maxAspectRatio` 修复保留；1.5.0 固定白底图标、1.5.2 固定白底 splash 保留。
- 没有红米真机；本机模拟器这段网络/DNS 不通，1.5.5 已验证安装/启动，栏颜色需你在 Redmi 上确认。

## v1.5.4 更新

- **Redmi 开屏仍黑**：1.5.3 起把 `<application>` 的主题也设为 `Theme.AIHot.Splash`（不只 Activity）。vivo 之前读取 Activity 主题所以是白的；MIUI 的启动窗口可能先读 application 主题，之前读到的是 night `Theme.AIHot`。`MainActivity.onCreate` 仍在 `super.onCreate` 前切回 `Theme.AIHot`。
- **Redmi 全面屏黑条**：Manifest 增加 `android:maxAspectRatio="2.4"` 和 `<meta-data android:name="android.max_aspect" android:value="2.4"/>`，避免 MIUI 把 sideload app 按 16:9 letterbox。
- **MIUI 自身的开关**：如果红米仍上下黑条，先到 设置 → 显示 → 全面屏显示/全屏显示 → 找到 DuoAImon 打开；这和 app 代码无关，是 MIUI 的 per-app 开关。没有红米真机，1.5.4 只在这个模拟器上验证了安装/启动，Redmi 需你实测。

## v1.5.2 更新

- **开屏也固定白底**：新增启动主题 `Theme.AIHot.Splash`（manifest 的 Activity 使用它，`MainActivity.onCreate` 在 `super.onCreate` 前 `setTheme(R.style.Theme_AIHot)` 切回正常主题）。
- 启动资源：`splash_bg_fixed.xml` + `splash_circle_fixed.xml`，背景/圆盘固定 `#fefdff`；删除 `drawable-night-*` 夜间 splash，`@drawable/splash_logo` 在深色系统也解析到白底版。
- 启动主题强制 `windowLightStatusBar=true` / `windowLightNavigationBar=true`；进入 app 后页面和状态栏仍按正常日/暗主题走。
- 实测：系统深色模式下 cold start 为白底 D，进入 app 后页面正常加载；图标仍是 1.5.0 的固定白底 52dp。

## v1.5.0 更新

- **图标固定白底**：删除 `mipmap-night-anydpi-v26` 和 `mipmap-*/ic_launcher_foreground_night.png`，只保留白底 `#fefdff` + 透明 D 这一套。系统切深色、浅色，桌面图标都显示白底，不受启动器缓存/日夜解析影响。
- 1.5.0 时开屏 splash 仍保留日/夜盘（`drawable-night-*`）；1.5.2 起已固定白底。
- D 仍为 52dp；288dp 高清 splash、精选页 12px 间距保留。

## v1.4.9 更新

- **D 调到 52dp**：画布 48% / 可见圆 72% / 安全区 79%，比 50dp 大一点，仍不顶圆。
- 1.4.8 的 288dp 高清 splash、精选页 12px 间距、日/夜图标都保留。

## v1.4.8 更新

- **开屏模糊**：splash 源图从 96dp 提到 **288dp**。系统 splash 实际把图标画在约 240dp，之前 96dp 位图是被放大，所以糊；288dp 是缩小显示，Pixel 实测清晰。不需要为了这版重新描矢量；如果以后要无限缩放/换色，再转 VectorDrawable 更彻底。
- **精选页顶部分隔**：`精选/全部` 分段控件和“当前热点”卡片之间加 12px 间距（`main#main div.pb-6>section.card{margin-top:12px!important}`，仅 ≤960px），不再贴着上边框；1.4.7 已验证 header 底到卡片顶 = 12px。
- 图标仍是 50dp 透明 D；app 名 DuoAImon、包名不变。

## v1.4.5 更新

- **修复开屏 Logo 被裁切**：Android 12+ 系统 splash 里的 D 从 74% 画布收到 **50% 画布**（与 adaptive icon 安全区同一套逻辑），不再顶到系统圆形遮罩；旧版 74% 时左下角会被切掉。
- 旧版（Android 11 及以下）的 `splash_bg` 里 D 也同步缩小，并把 logo 层从 104dp 调到 140dp 圆盘内，比例一致。
- 图标本体仍是 50dp 透明 D + 独立背景层；app 名 DuoAImon、包名不变。

![开屏修复前后](docs/screens/splash-before-after.png)

> Android 12+ 系统强制显示一个较大的居中 app 图标（约 240dp），这个尺寸和“全屏”是系统行为，app 不能去掉；我们能控制的是把 D 保持在安全区内，不再被圆形裁掉。旧系统走 `splash_bg` 的 140dp 圆盘，不是全屏。

## 手机 / 平板适配

站点的响应式断点是 **961 CSS px**，应用原样保留，不改写视口、不套桌面 UA、不强制缩放：

| 屏幕宽度 | 站点渲染 | 应用侧 |
| --- | --- | --- |
| ≤ 960 px（手机竖屏/横屏、7–10 寸平板竖屏） | 手机壳：48px 顶部品牌栏 + 底部 5 Tab（精选/热点/日报/模型榜/我的），内容单栏 640px 居中 | 底部 Tab 重绘为悬浮玻璃卡片；原生 inset 内缩；下拉刷新；键盘弹起时内容区收缩 |
| ≥ 961 px（平板横屏、大屏平板、分屏） | 桌面壳：180px 左侧 Sidebar，无底部栏，内容随宽度铺开 | 同样的系统栏/刘海处理；下拉刷新仍可用；无重复原生导航 |

关键行为：

- **边到边**：Android 15 强制 edge-to-edge，应用在 API 30+ 用 `WindowInsets(systemBars | displayCutout | ime)` 给根布局加 padding，主题底色铺满系统栏；API 26–29 由系统栏直接着色。横屏刘海不会压住内容。
- **旋转 / 分屏 / 折叠屏不重载**：`configChanges` 覆盖方向、尺寸、密度、字体缩放、uiMode；网页只重新排版，保留滚动位置与表单状态。
- **平板交互**：Sidebar、时间轴、悬停/按压态都由站点提供；触控、触控笔、鼠标、外接键盘均可正常使用。
- **字体缩放**：WebView `textZoom=100`，避免固定 48/50px 的栏被系统大字号撑破；可用双指缩放页面（已开启 pinch zoom）。
- **深色模式**：站点 `data-theme` 与 CSS token 会被监听并同步到页面、玻璃卡片、刷新指示器；页面与卡片在深色下正常（状态栏见「验证结果」的模拟器备注）。

## 原生能力

| 能力 | 行为 |
| --- | --- |
| 主题同步 | JS Bridge 监听 `<html data-theme>` 与 `--bg` / `--surface` / `--accent`，`MutationObserver` 实时上报；冷启动按系统夜间模式兜底色 |
| 返回 | **先关页内弹层**（可见且非 inert 的 `[role=dialog][aria-modal]`、`[role=menu]`、滚动锁）→ 顶层 tab 直接进入双击退出 → 子页回退到所在 tab |
| 返回（Android 13+） | 注册 `OnBackInvokedCallback`，兼容预测性返回手势 |
| 下拉刷新 | 原生手势，手机壳与桌面壳都可用；弹层打开时禁用；最短 1 秒完整旋转 |
| 底部导航 | 注入 CSS 把站点的 5-tab 栏重绘为悬浮玻璃卡片，保留原有点击/激活态/角标 |
| 外链 | `aihot.news` 及子域留在应用内；其它 `http(s)`、`mailto:`、`tel:`、`intent:` 交给系统 |
| 分享 | WebView 没有 Web Share API，注入 shim 后站点的分享按钮走 Android 系统分享面板 |
| 下载 | `DownloadManager`：API 29+ 存系统「下载」目录，API 26–28 存应用专属目录（无需权限）；解析 RFC 6266 文件名 |
| 上传 | `<input type=file>` 走系统文件选择器（多选 / accept 类型），无需权限 |
| 错误页 | 主框架网络错误显示原生错误页（离线识别 / 重试 / 在浏览器打开）；SSL 错误直接拦截 |
| 崩溃恢复 | `onRenderProcessGone` 重建 WebView 并回到原 URL，不闪退 |
| 冷启动 | 主题色启动窗口 + 奶油底品牌图标；深色系统首帧即深色 |
| 深链 | 声明了 `https://aihot.news` VIEW；同签名域未验证，见「已知限制」 |

## 验证结果

v1.0.0 在 Pixel 6 手机模拟器与 Nexus 10 平板模拟器上完成 25 项 QA（23 PASS / 1 FAIL / 1 BLOCKED），详见 [`docs/qa/qa-report.md`](docs/qa/qa-report.md)。

v1.4.4 针对本次改动做了定向回归（同一套模拟器）：

| 检查 | 结果 |
| --- | --- |
| 连续切换 tab 不增长 history；返回不再回放 tab 历史 | PASS（CDP 检查 `history.length` 不变） |
| 在任意 tab 顶层按返回：先提示「再按一次退出」，再次返回退出 App | PASS（手机实机截图） |
| 文章/子页返回：回到所在 tab，而不是上一个 tab | PASS |
| 下拉刷新：松手后指示器完整旋转，约 1 秒后才回弹 | PASS |
| 玻璃卡片：手机竖屏/横屏、平板竖屏、深色页面、真实点击 | PASS |
| Tab 按下反馈：pointerdown 立即缩放 0.92 + 淡青底，pointerup 复原；真实点击仍正常导航 | PASS（CDP 断言 + 截图） |
| 应用名 / 桌面 label | PASS（aapt2 badging: DuoAImon；包名不变） |
| 固定白底图标 | PASS（1.5.0 删除 night 图标；深色桌面实测仍为白底） |
| 图标比例 / mask 稳定性 | PASS（108/72/66dp 规范；透明前景不再把整块底烘进去） |
| Tab 切换：无滑动胶囊、无页面淡入，点击后直接切；当前 tab 用普通高亮底 | PASS（CDP：`.aihot-tab-pill` 不存在，active 底恢复） |
| 返回：tab 顶层仍然双击退出，历史里保留的 tab 切换不回放 | PASS（/hot 返回停在 /hot） |
| 图标/启动页/版本号/签名 | PASS |
| 状态栏/导航栏跟随 app 主题（系统/ app 相反时） | 待 Redmi 实测；代码已改为显式设置栏色/图标，模拟器 DNS 不通无法加载页面验证 |

> 仍有一个**模拟器环境**现象：本机 API 35 模拟器在深色系统下状态栏底色偶尔保持浅色（SystemUI 进入过 ANR）；页面与底部卡片本身已正确变暗，主题代码与 v1.0.0 一致，建议真机复验状态栏。

## 关于图标与开屏（固定白底）

- 桌面图标：1.5.0 起只有一套白底 `#fefdff` + 透明 D（52dp），`mipmap-night-anydpi-v26` 已删除；系统深浅色/启动器都显示同一个图标。
- 开屏 splash：1.5.2 起固定白底——`Theme.AIHot.Splash` 启动主题 + `splash_bg_fixed`/`splash_circle_fixed`，`drawable-night-*` 已删除；`MainActivity.onCreate` 在 `super.onCreate` 前切回 `Theme.AIHot`，页面仍可正常用暗色主题。
- 系统深色模式下实测：启动页白底；进入 app 后页面正常；截图见 `docs/screens/splash-1.5.2.png`。

## 截图

| 手机竖屏 · 玻璃 Tab | 手机横屏 |
| --- | --- |
| ![手机竖屏](docs/screens/phone-portrait-home.png) | ![手机横屏](docs/screens/phone-landscape-home.png) |

| 下拉刷新 · 完整旋转 | 顶层 Tab 返回 · 先提示退出 |
| --- | --- |
| ![下拉刷新](docs/screens/phone-pull-to-refresh.png) | ![返回提示](docs/screens/phone-back-toast.png) |

按下 Tab 时的即时反馈（缩放 + 淡青底）：

![按下反馈](docs/screens/phone-tab-pressed.png)

| 平板竖屏 · 玻璃 Tab | 平板横屏 · 桌面壳 |
| --- | --- |
| ![平板竖屏](docs/screens/tablet-portrait-home.png) | ![平板横屏](docs/screens/tablet-landscape-home.png) |

> 平板竖屏截图取自 WebView DevTools 的 `Page.captureScreenshot`（不含系统栏）。模拟器软件渲染（swiftshader）下 `adb screencap` 偶尔会漏掉 WebView 的文本图层，属截图管线问题，真机不受影响。

## Logo / app 图标

当前是 **DuoAImon D 标**，固定白底（透明 D 前景 + 独立浅色背景层）：

![白底图标](design/preview/current-icon-day.png)

桌面实际效果（深色系统下仍是白底）：

![桌面图标](docs/screens/app-icon-launcher.png)

- 前景是透明 D，D 宽 52/108dp（画布 48%、可见圆 72%、安全区 79%）；白底只放在 background 层，不再烘进前景。
- 1.5.0 起桌面图标固定白底；1.5.2 起开屏也固定白底，night 图标与 night splash 均已移除。
- 无单色主题层：D 的渐变和内折压成剪影会失去识别度。

源文件与脚本：[`design/source/duoaimon/`](design/source/duoaimon/) · [`design/tools/apply_logo_duo_daynight.py`](design/tools/apply_logo_duo_daynight.py)。说明见 [`design/README.md`](design/README.md)。

## 构建

不需要 Gradle / Android Studio，但需要：

- JDK 17+（设置 `JAVA_HOME`）；
- Android SDK，包含 platform **35** 和 build-tools **35.0.0**（设置 `ANDROID_HOME` 或 `ANDROID_SDK_ROOT`）；
- `aapt2`、`javac`、`d8`、`zipalign`、`apksigner`（SDK/JDK 自带）。

仓库内的 `tools/android-env.sh` 会优先读取 `ANDROID_HOME` / `ANDROID_SDK_ROOT` 与 `JAVA_HOME`；原始开发机上的 `.tooling/android-sdk` 仅作为本地回退。普通 clone 请先安装 SDK 并设置环境变量。

```bash
cd aihot-android

bash tools/gen-keystore.sh     # 首次：生成自签名 release keystore（本地保存、务必备份，不要提交）
bash tools/build-apk.sh        # 构建 + 对齐 + 签名 + 校验 → dist/DuoAImon-<version>.apk

VERSION_CODE=23 VERSION_NAME=1.5.6 bash tools/build-apk.sh   # 改版本号
bash tools/build-apk.sh --debug                              # 可调试包（WebView DevTools 打开）
```

流水线：`aapt2 compile → aapt2 link (+R.java) → javac → d8 → zip → zipalign -p 4 → apksigner`。构建环境见 [`tools/android-env.sh`](tools/android-env.sh)。

## 目录

```
aihot-android/
├── app/
│   ├── AndroidManifest.xml
│   ├── res/                        # 主题/颜色/启动图/自适应图标/错误页/布局
│   └── src/main/java/news/aihot/app/
│       ├── MainActivity.java       # 装配、WebView、返回、外链、错误页、insets
│       ├── ThemeController.java    # 站点主题色 → 系统栏 / 刷新指示器
│       ├── ShellBridge.java        # AihotShell JS Bridge（theme / nav / share）
│       ├── Js.java                 # 注入脚本：主题监听、路由钩子、玻璃 Tab、分享、弹层探测
│       ├── PullToRefreshLayout.java# 原生下拉刷新（最短 1 秒完整旋转）
│       ├── WebDownloader.java      # DownloadManager 下载
│       └── FileChooser.java        # 文件上传
├── docs/
│   ├── app-spec.md                 # 实现规格
│   ├── qa/qa-report.md             # 测试报告 + 证据
│   └── screens/                    # 成品截图
├── design/                         # 图标源文件、渲染与资源生成脚本
│   ├── source/duoaimon/            # DuoAImon 原始 logo
│   └── tools/apply_logo_duo_daynight.py  # 当前图标/splash 资源生成
├── dist/                           # 签名 APK（当前 1.5.6 + 历史侧载包）
├── keystore/                       # 仅本地：release.jks + credentials.txt（已 .gitignore）
└── tools/                          # 构建 / 密钥脚本
```

## 已知限制

- **隐式 https 深链不归应用**：Android 12+ 对未验证的 App Link 不做自动打开；Chrome 持有 BROWSER 角色时会被优先选中。显式 intent（`-n news.aihot.app/.MainActivity -d …`）可正常进应用。
  若要接管，需要在 `aihot.news` 部署 `/.well-known/assetlinks.json`，包含：
  `package_name = news.aihot.app`，`sha256_cert_fingerprints = ["51:67:9F:61:CE:57:DA:76:90:32:1A:F9:B3:41:93:93:48:65:4F:66:03:75:AC:28:E3:55:42:82:56:BB:C4:47"]`，
  并把 manifest 的 `autoVerify` 改为 `true` 后重新打包。没有域名控制权时无法完成。
- **下载需真机复验**：构造与入队逻辑是标准 `DownloadManager`，模拟器镜像缺下载服务导致无法完成落盘验证。
- **离线不缓存文章**：离线只显示原生错误页，没有离线阅读。
- **Web Share 只支持文本/链接**：`navigator.share({files})` 未实现；站点检测 `navigator.canShare` 失败后不显示「分享海报」，但「保存图片」正常。
- **blob:/data: 下载**会提示无法直接下载（站点的海报、Markdown、JSON 导出都是普通 https 下载，不受影响）。
- **外链用系统浏览器**：不内置第二个浏览器；点「阅读原文」会暂时离开应用。
- **字体缩放固定 100%**：用双指缩放代替。
- **深色状态栏**：1.5.5 起跟随 app 内部主题；1.5.6 起开屏后的窗口颜色也按保存的内部主题，Redmi 的系统 splash 仍由 OEM 决定。
- **debug 包开启 WebView 调试端口**：仅 `--debug` 构建，release 不开启。


## 许可证

本仓库的**代码**采用 [MIT License](LICENSE)。

aihot.news 的站点内容、文章和数据，AIHOT 名称及相关商标，以及 DuoAImon 的品牌/logo 素材，**不在**该许可范围内；其权利归各自权利人。本项目与 aihot.news 无隶属关系，发布或再分发相关素材前请确认你有相应授权。
