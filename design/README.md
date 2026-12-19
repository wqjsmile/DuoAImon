# AIHOT app 图标 — 设计说明

## 当前使用：DuoAImon D 标（固定白底）

![白底图标](preview/current-icon-day.png)

最终打进 APK：**透明 D 前景 + 独立背景层**，D 宽 52/108dp（画布 48%、可见圆 72%、安全区 79%）；108dp 画布、72dp 可见圆、66dp 安全区。splash D 为画布的 50%，避免 Android 12 圆形遮罩裁切；splash 源图基准为 288dp，避免系统放大到 240dp 时发糊。

### 处理过程

| 步骤 | 做了什么 | 原因 |
| --- | --- | --- |
| 1 | 图标用 `D_light_1254.png` 抠成透明 D；固定白底，不再生成 night 图标 | 前景不能烘底色；固定白底可避开启动器日夜缓存/不刷新的问题 |
| 2 | 透明 D 宽 52/108dp 居中；背景 `#fefdff` | 52dp 最远点约 32.7dp，落在 66dp 安全区/72dp 可见圆内 |
| 3 | 1.5.0 删除 `mipmap-night-anydpi-v26` 与 `ic_launcher_foreground_night.png`；1.5.2 删除 `drawable-night-*` 并新增 `Theme.AIHot.Splash` + `splash_bg_fixed` | 桌面图标与开屏都固定白底 |
| 4 | 启动页固定白盘；MainActivity 切回正常主题 | 开屏固定白底，进入 app 后仍可暗色 |

> **说明**：Android 没有 iOS 那种“全彩图标按日/夜自动切换”的官方保证。1.4.x 曾提供 day/night 图标资源，但 Pixel Launcher 实测会缓存首次加载的图标；因此 1.5.0 固定白底图标，1.5.2 把开屏也固定白底。

### 为什么没有单色主题图标

D 标靠**紫蓝渐变和内折的深浅**成立，压成单色剪影会变成一个实心 D，识别度明显下降；所以 Android 13 主题图标回退到彩色图标。若你更看重系统着色，可以单独做一个极简的 D 剪影。

### 重新生成

```bash
PY=python3
$PY design/tools/apply_logo_duo_daynight.py   # 固定白底图标前景 + 白底 splash + 预览
bash tools/build-apk.sh

# 调大小：D_DP（当前 52；建议不超过 60）
```

源文件：[`source/duoaimon/D_1024.png`](source/duoaimon/D_1024.png)、[`source/duoaimon/D_light_1254.png`](source/duoaimon/D_light_1254.png)；横版字标：[`source/duoaimon/wordmark_1024x262.png`](source/duoaimon/wordmark_1024x262.png)。

## 历史方案

### 气泡 + AIHot 字标（1.2.x）

- 源文件：`source/logo-aihot-playful.png` / `logo-aihot-playful-mark.png`
- 脚本：`tools/apply_logo_playful.py`
- 奶油底、62dp、无单色层；预览见 `preview/playful-*.png`

### AI + 火焰标（1.1.x）

- 源文件：`source/logo-ai-flame.jpg` / `logo-ai-flame-mark.png`
- 脚本：`tools/apply_logo_ai.py`
- 深墨底、60dp、带单色层；预览见 `preview/new-logo-*.png`

### 火焰读报 mascot（1.0.x）

- 源文件：`source/user-logo-flame-newspaper.png`
- 脚本：`tools/apply_user_logo.py`
- 奶油底、3D 插画，无单色剪影

### 四个几何方向（最早的探索）

![四个方向](preview/contact-sheet.png)

| | 方向 | 语义 |
| --- | --- | --- |
| A | 热环 Heat Ring | 断口环 + 上升热度条 |
| B | 星火 Spark | 轨道环里的四角星 |
| C | A 字标 Monogram | 缎带折出的 A |
| D | 汇聚 Converge | 三股信源流进一个高亮点 |

脚本：`tools/make_logo.py` → `tools/render.sh` → `tools/apply_icon.py`。

## 文件

```
design/
├── source/                        # 你提供的原图（DuoAImon / playful / AI 火焰 / 旧 mascot）
├── concepts/ render/              # 四个几何方向的 SVG / PNG
├── preview/                       # 当前图标、尺寸梯度、底色对比、旧方案
├── templates/                     # 自定义设计稿的 108dp 安全区模板
└── tools/
    ├── apply_logo_duo_daynight.py # 当前 DuoAImon 白天/暗色 → Android 资源（主脚本）
    ├── apply_logo_duo.py          # 1.3.x 单套深墨 D
    ├── apply_logo_playful.py      # 1.2.x 气泡 AIHot
    ├── apply_logo_ai.py           # 1.1.x AI + 火焰
    ├── apply_user_logo.py         # 1.0.x mascot
    ├── apply_icon.py              # 几何方向
    ├── make_logo.py               # 生成几何方向 SVG
    └── render.sh                  # headless Chrome 渲染
```

## 设计 token

| 名称 | 值 |
| --- | --- |
| 品牌深墨 | `#000214` |
| 白天底色 | `#fefdff` |
| D 主蓝 | `#3151f5` ~ `#6a5cff` |
| D 亮紫 | `#a78bfa` |
| D 粉 | `#ffb8c8` |
| 字标 AI 紫 | `#8b7cf6` |
| 站点纸白 | `#faf9f6` |
| 站点深墨 | `#13191c` |
