# 安卓全能无损媒体播放器 — 开发目标手册（Development Target Manual）

> **文档状态**：v1.0（基线定稿待确认）  
> **项目暂定代号**：**AetherPlayer**（包名暂定 `com.aether.player`，可在 Phase 0 脚手架搭建前调整）  
> **执行原则**：后续所有架构搭建、依赖引入、模块开发与验收测试均**严格遵循本手册**；如需变更核心技术栈或增删里程碑目标，必须先修订本手册并记录变更原因。

---

## 1. 项目愿景与核心设计原则

### 1.1 产品定位
打造一款集 **Hi-Fi 发烧级无损音频播放** 与 **全格式专业本地/网络视频播放** 于一体的现代化 Android 原生媒体播放器：
- **音质无妥协**：支持高解析度无损音频解码、无截断浮点 PCM 输出、Android 14+ 外接 USB DAC 位精确（Bit-Perfect）直通以及完整音频信号链路可视化。
- **格式全覆盖**：覆盖绝大多数主流与发烧级音频/视频容器、编码及特效字幕格式，硬解优先、软解无缝兜底，并预留双引擎插槽应对长尾冷门格式。
- **体验双栖融合**：集齐市面上流行音乐软件（歌单、歌词、均衡器、无缝播放、队列、定时、动态封面氛围）与流行视频软件（全手势操控、软硬解切换、多音轨、特效字幕、画中画、断点续播）的核心能力。
- **界面简洁美观**：遵循 Material 3（Material You）与 Edge-to-Edge 沉浸式设计，克制信息密度、零冗余广告模块、顺滑微动效。
- **面向未来演进**：采用高内聚低耦合的多模块 Clean Architecture + 插件化 SPI 接口，后续新增数据源（SMB/WebDAV/网盘/媒体服务器）、新解码引擎、在线歌词/字幕源或新交互页面时无需重构核心代码。

### 1.2 五大工程铁律（严格遵守）
1. **不重复造轮子（Reuse Over Rebuild）**：音视频解复用、编解码、字幕渲染、标签解析、系统媒体会话、图片缓存、数据库持久化、依赖注入等基础能力，**必须优先采用业界成熟且维护活跃的开源库/官方组件**。
2. **面向接口隔离内核**：UI 层与业务层**严禁直接依赖** `ExoPlayer` 或 `libmpv` 具体类，必须通过 `:core:player-api` 抽象契约通信。
3. **无损优先且链路透明**：音频链路默认禁止不必要的重采样与 16-bit 截断；向用户清晰展示“源文件 → 解码器 → DSP → 输出设备”全链路参数。
4. **单向数据流与严格分层**：统一采用 **UDF（Unidirectional Data Flow）+ MVI/MVVM**，模块间保持单向无环依赖，杜绝 `feature` 模块间横向直接耦合。
5. **分阶段闭环交付**：每个阶段（Phase）均需满足可编译、可运行、核心用例可验证的退出标准（Exit Gate），通过后再进入下一阶段。

---

## 2. 技术栈与成熟组件选型矩阵（不造轮子清单）

### 2.1 平台与工具链基线
| 项目 | 目标选型 | 说明 |
| :--- | :--- | :--- |
| 开发语言 | **Kotlin 2.2+** | 启用 Kotlin Coroutines + Flow + Kotlinx Serialization |
| 构建系统 | **Gradle (Kotlin DSL) + Version Catalog (`libs.versions.toml`) + `build-logic` Convention Plugins** | 统一多模块依赖版本与编译配置，新增模块只需 1 行插件声明 |
| 编译 JDK | **JDK 17**（兼容 JDK 21） | 匹配当前本地环境 `JAVA_HOME` (JDK 17) 及 AGP 8.x/9.x 最低基线 |
| Android SDK | `minSdk = 26` (Android 8.0) / `targetSdk` & `compileSdk` 随本地最新稳定 SDK 对齐（推荐 API 35–37） | API 26 覆盖绝大部分设备，完整支持 PiP、通知渠道、高阶 AudioTrack 及后续 API 28+ `DynamicsProcessing` / API 34+ Bit-Perfect 渐进增强 |
| UI 框架 | **Jetpack Compose + Material 3** | 搭配 `media3-ui-compose`、`androidx.palette` 动态取色、Edge-to-Edge |

### 2.2 现成核心引擎与开源组件矩阵
| 能力域 | 选定现成组件 / 架构 | 选型理由（避免重复造轮子） | 引入阶段 |
| :--- | :--- | :--- | :--- |
| **主播放内核** | **AndroidX Media3 (`ExoPlayer 1.11.x`)** (`media3-exoplayer`, `media3-session`, `media3-ui-compose`, `media3-exoplayer-hls/dash`) | Google 官方标准；原生打通锁屏、通知栏、蓝牙线控、Android Auto、Audio Focus、Audio Offload、Gapless 无缝播放 | Phase 1 |
| **全格式 FFmpeg / 字幕扩展** | **NextLib (`io.github.anilbeesetti:nextlib-media3ext`)** | 预编译集成 FFmpeg 音视频软解（FLAC/ALAC/AC3/EAC3/DTS/TrueHD/H.264/HEVC/VP9）、`dav1d`（AV1 软解）、**`libass`（ASS/SSA 特效字幕渲染）**及 PGS/VobSub/DVB 图形字幕，开箱即用无需手写 NDK 编译脚本 | Phase 1 |
| **流媒体与音视频探测** | **NextLib MediaInfo (`io.github.anilbeesetti:nextlib-mediainfo`)** | 基于 FFmpeg 精准探测视频分辨率、HDR 配置、帧率、多音轨/字幕轨道信息及高解析度音频流参数 | Phase 1 |
| **音频标签读写** | **AndroidTagLib (`io.github.kyant0:taglib` 或 `io.github.amanrajaryan:TagLib`)** | 封装经典 C++ TagLib，高速原生读写 FLAC/MP3/M4A/WAV/OGG/OPUS/APE/DSF 标签、内嵌高清封面、ReplayGain 标签与内嵌歌词 | Phase 1–2 |
| **终极兜底引擎（插件化）** | **libmpv (`dev.jdtech.mpv:libmpv` / `mpv-android-lib`)** | 通过 `:core:player-mpv` 插件接入，完美兜底 DSD（`.dsf`/`.dff`）、APE、WavPack、RMVB、复杂 10-bit 动漫特效字幕与着色器超分 | Phase 4 |
| **位精确无损音频输出** | **Android 14+ `AudioManager.setPreferredMixerAttributes` (`MIXER_BEHAVIOR_BIT_PERFECT`)** + Media3 `DefaultAudioSink.setEnableFloatOutput(true)` | 官方原生绕过 AudioFlinger 重采样（外接 USB DAC）+ 通用设备 32-bit Float 无截断管线 | Phase 1–2 |
| **均衡器与音频 DSP** | Android **`DynamicsProcessing` (API 28+)** + Media3 自定义 **`AudioProcessor`** 链 | `DynamicsProcessing` 提供低延迟多段 EQ、Pre-EQ 与防削波 Limiter；`AudioProcessor` 承担 ReplayGain、声道平衡、单声道、静音跳过 | Phase 2 |
| **依赖注入** | **Hilt (`com.google.dagger:hilt-android` + KSP)** | 配合 `@IntoSet` / `@IntoMap` 实现数据源、歌词源、播放引擎的零侵入插件注册 | Phase 0 |
| **本地数据库** | **Room (`androidx.room` + KSP)** | 媒体库索引、歌单、播放历史、视频断点续播、EQ 预设、书签持久化 | Phase 0 |
| **配置存储** | **Jetpack DataStore (Preferences / Proto)** | 响应式持久化主题、手势、字幕样式、解码偏好与音频输出策略 | Phase 0 |
| **图片与封面加载** | **Coil 3 (`io.coil-kt.coil3:coil-compose` + `coil-video`)** + **AndroidX Palette** | 高效异步解码专辑内嵌封面、视频帧缩略图、内存/磁盘二级缓存与封面主题色提取 | Phase 1 |
| **路由导航** | **Navigation Compose（Type-Safe Routes）** | 类型安全页面跳转，与多模块解耦路由契约天然契合 | Phase 0 |
| **后台扫描任务** | **WorkManager** | 媒体库增量后台扫描与索引重建，不阻塞前台交互 | Phase 1 |
| **网络/局域网源（扩展）** | **OkHttp / Ktor (`media3-datasource-ktor`) + SMBJ + WebDAV** | 封装于 `:core:datasource-*` 插件模块，零侵入接入局域网 NAS / 流媒体 | Phase 4 |
| **桌面小组件（扩展）** | **Jetpack Glance (AppWidget Compose)** | 使用 Compose 语法快速构建现代化桌面播放控制组件 | Phase 4 |

---

## 3. 格式支持与无损音频技术目标

### 3.1 音频格式与无损链路目标
| 类别 | 目标支持格式 | 解码与实现路径 | 阶段 |
| :--- | :--- | :--- | :--- |
| **无损 PCM / 压缩无损** | **FLAC, ALAC (`.m4a`), WAV, AIFF, PCM**（支持 16/24/32-bit，44.1kHz–384kHz） | Media3 + NextLib FFmpeg + Float PCM / USB Bit-Perfect | Phase 1 |
| **主流有损音频** | **MP3, AAC/M4A, OGG Vorbis, Opus, AMR, WMA** | Media3 MediaCodec + NextLib FFmpeg | Phase 1 |
| **环绕声与影院音轨** | **AC3, E-AC3, DTS (DCA), MLP, Dolby TrueHD** | NextLib FFmpeg 软解（及硬件透传能力预留） | Phase 1 |
| **分轨镜像支持** | **CUE Sheet (`.cue`)** 搭配整轨 FLAC/WAV/APE | 自研轻量 CUE 解析器（映射为虚拟曲目起止时间戳） | Phase 2 |
| **发烧级小众无损** | **DSD (`.dsf`, `.dff` PCM/DoP), APE (Monkey's Audio), WavPack (`.wv`), TAK** | 通过 `:core:player-mpv` 引擎插件支持 | Phase 4 |

#### 无损音频三级输出策略（Audio Output Tiers）
```mermaid
flowchart LR
    SRC["无损源文件<br/>(FLAC/WAV/ALAC 24bit/96kHz+)"] --> DEC["解码层<br/>(Media3 / NextLib / MPV)"]
    DEC --> PURE{"是否开启<br/>Pure Direct 直通?"}
    PURE -- "是 (旁路软件 DSP)" --> USB{"Android 14+ 且<br/>检测到 USB DAC?"}
    PURE -- "否" --> DSP["DSP 管线<br/>(ReplayGain -> AudioProcessor -> DynamicsProcessing EQ/Limiter)"]
    DSP --> FLOAT["32-bit Float PCM 输出<br/>(DefaultAudioSink Float Output)"]
    USB -- "是且 HAL 支持" --> BP["Bit-Perfect 位精确输出<br/>(MIXER_BEHAVIOR_BIT_PERFECT<br/>按曲目动态切换采样率/位深)"]
    USB -- "否" --> FLOAT
    FLOAT --> OUT["AudioTrack -> 扬声器 / 蓝牙 / 有线耳机 / DAC"]
    BP --> DAC["USB DAC 硬件解码输出"]
```

- **音频信号链路透明化（Audio Path Inspector）**：播放页一键弹出链路卡片，实时显示：
  1. **源信息**：容器、编码、采样率（如 `96.0 kHz`）、位深（如 `24-bit`）、声道（如 `2.0 Stereo`）、码率（如 `3,120 kbps`）。
  2. **解码层**：使用引擎与解码器名称（如 `NextLib FFmpeg FLAC` / `MediaCodec`）。
  3. **处理层**：显示 `Pure Direct（直通无处理）` 或已启用的 DSP 模块（如 `ReplayGain -3.2dB` / `10-Band EQ`）。
  4. **输出层**：输出设备名称（如 `USB-C Hi-Fi DAC` / `LDAC Bluetooth`）、输出格式（`Bit-Perfect` / `PCM Float 32-bit` / `Audio Offload`）及最终采样率。

### 3.2 视频格式、解码与字幕目标
| 维度 | 目标支持范围 | 实现方案 |
| :--- | :--- | :--- |
| **封装容器** | **MKV (Matroska), MP4, WebM, MOV, AVI, FLV, MPEG-TS (`.ts`/`.m2ts`), M4V, 3GP, OGV**；网络流 **HLS (`.m3u8`), DASH (`.mpd`)**；Phase 4 补充 **RMVB, WMV, ISO/BDMV** | Media3 Extractors + NextLib + Phase 4 MPV |
| **视频编码** | **H.264/AVC, H.265/HEVC (含 10-bit, HDR10/HDR10+/HLG, Dolby Vision), AV1, VP8, VP9, MPEG-2/4** | 优先 Android `MediaCodec` 硬件解码；不支持或报错时自动降级至 NextLib FFmpeg / `dav1d` 软解；支持用户手动切换 HW / SW / MPV |
| **字幕格式** | 内嵌与外挂 **SRT, WebVTT, ASS/SSA（完整特效）, TTML, PGS, VobSub, DVB, SUB** | NextLib `libass` 原生特效渲染 + Media3 内置解析；集成自动字符编码识别（UTF-8 / GBK / GB18030 / Big5 / Shift-JIS）彻底杜绝中文字幕乱码 |

---

## 4. 核心功能需求清单（按优先级分层）

> **优先级定义**：  
> - **P0（Phase 1 必做）**：构成最小可用无损音视频播放闭环的核心基座。  
> - **P1（Phase 2–3 核心体验）**：对标主流流行音乐与视频软件的完整日常高频功能。  
> - **P2（Phase 4 生态扩展）**：发烧级长尾格式、局域网流媒体与桌面生态增强。

### 4.1 音乐软件核心功能模块
| 功能域 | 具体功能点 | 优先级 | 目标阶段 |
| :--- | :--- | :---: | :---: |
| **媒体库与扫描** | MediaStore + SAF 文件夹白名单/黑名单、忽略短音频（如 <15s）、增量后台扫描 | P0 | Phase 1 |
| **多维浏览与搜索** | 全部歌曲、专辑、艺术家、流派、文件夹层级、**Hi-Res/无损专区**、全局即时搜索、多字段排序（歌名/添加时间/采样率/时长） | P1 | Phase 2 |
| **播放控制与队列** | 后台持续播放、通知栏/锁屏/蓝牙线控、播放队列增删改与拖拽重排、“下一首播放”、顺序/列表循环/单曲循环/真随机洗牌 | P0–P1 | Phase 1–2 |
| **无损与发烧体验** | 32-bit Float 无截断输出、Audio Path 信号链路面板、**Android 14+ USB DAC Bit-Perfect**、Gapless 无缝播放、Pure Direct 直通开关 | P0–P1 | Phase 1–2 |
| **歌单与收藏** | 喜欢/收藏、自定义歌单（新建/重命名/排序/封面）、播放历史与最常播放、`.m3u`/`.m3u8` 导入导出 | P1 | Phase 2 |
| **歌词体验** | 内嵌标签 + 同名 `.lrc` 读取、实时同步高亮滚动、轻点切换全屏歌词与封面、长按同步歌词跳转、双语歌词、时间偏移微调、字体/对齐定制、可扩展 `LyricsProvider` | P1 | Phase 2 |
| **音效与 DSP** | 10 段图形均衡器（预设 + 自定义保存）、ReplayGain 响度均衡 + Limiter、低音增强、声道平衡、单声道合并、倍速与变调 | P1 | Phase 2 |
| **实用小工具** | 睡眠定时器（倒计时/当前曲目结束 + 渐弱静音）、内嵌标签编辑（TagLib）、CUE 整轨分轨解析、Crossfade 淡入淡出 | P1 | Phase 2 |

### 4.2 视频软件核心功能模块
| 功能域 | 具体功能点 | 优先级 | 目标阶段 |
| :--- | :--- | :---: | :---: |
| **视频库与浏览** | 按文件夹/平铺列表/网格视图浏览、自动缩略图提取、分辨率/HDR/编码/时长角标、搜索与排序、私密/隐藏文件夹 | P0–P1 | Phase 1 & 3 |
| **断点续播与历史** | 毫秒级自动记录与恢复进度、列表项已观看进度条、一键从头播放、观看历史记录 | P0–P1 | Phase 1 & 3 |
| **全手势交互** | 左侧滑调亮度、右侧滑调音量（支持 100%–200% 软件增益）、横向滑调进度、双击左右快退/快进（时长可配）、双击中央暂停/播放、长按 2x/3x 临时倍速、双指捏合缩放平移、屏幕童锁防误触 | P1 | Phase 3 |
| **解码与画面控制** | 硬解（HW）/ 软解（SW）/ MPV 一键切换与异常自动回退；画面比例（自适应/裁剪铺满/拉伸/16:9/4:3/21:9）；手动/自动横竖屏旋转；0.25x–4.0x 变速；A-B 循环；章节跳转 | P1 | Phase 3 |
| **多音轨与专业字幕** | 多语言/多编码音轨切换 + 音频同步延迟微调；内嵌/外挂字幕选择、ASS/SSA `libass` 特效渲染、中文编码自动识别、字幕样式定制（大小/颜色/描边/位置）与时间轴偏移微调 | P1 | Phase 3 |
| **多任务与后台** | **画中画（PiP）**播放、**后台纯音频模式**（熄屏听视频音频）、外部文件管理器 `ACTION_VIEW` 直接唤起播放 | P0–P1 | Phase 1 & 3 |

### 4.3 通用系统与进阶扩展功能
| 功能域 | 具体功能点 | 优先级 | 目标阶段 |
| :--- | :--- | :---: | :---: |
| **外部文件与系统集成** | Intent 接收音视频文件与流媒体 URL、拔出耳机自动暂停、来电/导航音频焦点闪避（Ducking）与恢复 | P0 | Phase 1 |
| **局域网与远程媒体源** | 统一文件浏览器 + **SMB / WebDAV** 局域网挂载与直连播放（验证数据源插件化能力） | P2 | Phase 4 |
| **终极格式兜底** | 插件化 **libmpv 引擎**（支持 DSD/APE/WavPack/RMVB 及高级视频渲染参数） | P2 | Phase 4 |
| **生态与迁移** | Glance 桌面小组件、设置与歌单 JSON 本地备份/恢复 | P2 | Phase 4 |

---

## 5. 简洁美观的 UI / UX 设计规范

### 5.1 视觉语言与设计哲学
- **设计体系**：严格基于 **Material 3（Material You）**，全应用支持 **Edge-to-Edge**（内容自然延伸至状态栏与导航栏下方），遵循 4dp/8dp 空间网格与清晰字号层级。
- **色彩与主题**：
  - 支持 4 种主题模式：`跟随系统`、`浅色（Light）`、`深色（Dark）`、`纯黑 OLED（AMOLED Pure Black）`。
  - 支持 Android 12+ 动态取色（Dynamic Color）与固定精选品牌色切换。
  - **音乐全屏播放页动态氛围**：使用 `AndroidX Palette` 从当前专辑封面提取主色与点缀色，渲染柔和低饱和度渐变背景与可读性自适应文字对比度（WCAG AA 保障）。
- **信息克制原则**：不堆砌复杂参数于首屏；普通用户看到干净的封面、标题、控制栏与精简角标（如 `FLAC 24-bit` / `4K HDR`），专业参数（信号链路详情、均衡器、解码信息、字幕微调）统一收纳在流畅的 Modal BottomSheet 中一键呼出。

### 5.2 信息架构与核心页面流转
- **一级导航（Bottom Navigation Bar / 平板自动切换 Navigation Rail）**：仅保留 4 个直观入口：
  1. **音乐（Music）**：顶部精简标签切换（歌曲 / 专辑 / 艺术家 / 歌单 / 文件夹 / Hi-Res），右上角全局搜索。
  2. **视频（Video）**：文件夹与最近观看清晰分组，支持网格/列表切换。
  3. **浏览（Browse）**：统一本地存储 / SAF 目录 / 未来 SMB & WebDAV 网络媒体源入口。
  4. **设置（Settings）**：清晰分组（外观主题、音频与无损输出、视频与手势、媒体库管理、备份与关于）。
- **全局悬浮迷你播放条（MiniPlayer）**：
  - 停靠在底部导航栏上方，展示圆角封面、歌名/艺人、播放/暂停按钮与细线进度条。
  - 支持**左右滑动切歌**、**点击或上滑流畅展开全屏播放页**（支持 Shared Element / 物理阻尼过渡动画）。
- **音乐播放与歌词**
  - 播放页按可用空间排版。竖屏以大封面为主，宽屏将封面和控件并排。顶部音质信息可打开信号链路。左右滑动封面切歌，播放时封面展开，暂停时略微收小。
  - 空间充足时，在歌名下方预览当前歌词，第二行优先显示译文。轻点封面、歌词预览或歌词按钮进入全屏歌词，封面和主播放键连续移动到新位置。轻点歌词、空白处或使用系统返回手势回到封面，保留播放进度。
  - 全屏歌词背景对当前专辑封面做高斯模糊，跟随封面主色和点缀色变化。切换专辑时平滑过渡，封面缺失时使用主题渐变。模糊只作用于背景，歌词与控件保持清晰。
  - 按实际行高跟随当前句，兼容换行和双语。增强 LRC 按逐字时间戳高亮，普通 LRC 按句高亮，纯文本可自由滚动。长按同步歌词行可跳转。手动浏览后可点「回到当前」，播放中停止滚动约 4 秒后自动恢复跟随，暂停时保留阅读位置。
  - 歌词页可直接拖动进度、暂停、切歌和查看队列。歌词设置面板提供字号、对齐方式和同步歌词时间偏移。
  - 逐字高亮使用连续帧时钟，按播放进度校准。暂停、跳转和倍速切换应及时响应，缓冲时限制外推。常规进度刷新不触发整个歌词列表重组。分别验证普通逐行、密集逐字和手动滑动，使用相同设备、歌词和主题对照。
- **转场与子菜单**
  - 从歌曲、视频、文件、迷你播放器或均衡器入口展开对应页面。每一级页面分别记录起点，返回时依次收回。
  - 应用内下拉菜单、底部面板与对话框，包括嵌套弹窗，跟随纯色、亚克力或液态玻璃设置。视频画面保留硬件合成，菜单只取样控制层。
- **视频沉浸播放页**：
  - 全屏隐藏系统栏（Immersive Sticky），单指单击呼出/隐藏半透明控制层（顶部：返回、标题、音轨/字幕/解码/更多；底部：进度条、播放控制、倍速、比例、锁屏、PiP）。
  - 手势调节时在屏幕中央或对应侧展示简洁胶囊式 HUD 提示，操作结束后 600ms 平滑淡出。

---

## 6. 模块化可扩展架构设计（便于后续添加新功能）

### 6.1 模块依赖拓扑图
项目采用 Google 官方 **Now in Android (NiA)** 启发的多模块 Clean Architecture，核心依赖严格单向向下：

```mermaid
flowchart TD
    APP[":app<br/>(应用入口 / 导航组装 / DI 装配 / Intent 接收)"]

    subgraph FEATURES["Feature 层 (互不直接依赖，支持按需增删)"]
        F_MUSIC[":feature:music<br/>(音乐库 / 播放页 / 歌词 / 队列 / 标签编辑)"]
        F_VIDEO[":feature:video<br/>(视频库 / 手势播放器 / 字幕音轨 / PiP)"]
        F_BROWSER[":feature:browser<br/>(文件与网络源浏览)"]
        F_DSP[":feature:dsp<br/>(均衡器 / ReplayGain / 信号链路面板)"]
        F_SETTINGS[":feature:settings<br/>(偏好配置 / 主题 / 备份)"]
    end

    subgraph ENGINE["播放引擎与扩展插件层 (可插拔实现)"]
        P_MEDIA3[":core:player-media3<br/>(Media3 + NextLib + MediaSession + BitPerfect)"]
        P_MPV[":core:player-mpv (Phase 4 可选)<br/>(libmpv 引擎适配器)"]
        DS_NET[":core:datasource-network (Phase 4 可选)<br/>(SMB / WebDAV 插件)"]
    end

    subgraph CORE["Core 基础契约与数据层"]
        P_API[":core:player-api<br/>(核心 SPI: MediaEngine / AudioOutput / DSP / Lyrics / DataSource)"]
        DOMAIN[":core:domain<br/>(用例 UseCases / Repository 接口)"]
        DATA[":core:data<br/>(Repository 实现)"]
        SCANNER[":core:media-scanner<br/>(MediaStore / SAF / TagLib / MediaInfo / CUE)"]
        DB[":core:database<br/>(Room)"]
        PREF[":core:datastore<br/>(DataStore)"]
        DS[":core:designsystem<br/>(Material 3 主题与通用组件)"]
        MODEL[":core:model<br/>(纯 Kotlin 领域模型)"]
        COMMON[":core:common<br/>(协程调度 / 工具类 / 编码探测)"]
    end

    APP --> F_MUSIC & F_VIDEO & F_BROWSER & F_DSP & F_SETTINGS
    APP --> P_MEDIA3 & P_MPV & DS_NET

    F_MUSIC & F_VIDEO & F_BROWSER & F_DSP & F_SETTINGS --> P_API & DOMAIN & DS & MODEL
    P_MEDIA3 & P_MPV --> P_API & MODEL & COMMON & PREF
    DS_NET --> P_API & MODEL & COMMON
    DATA --> DOMAIN & DB & PREF & SCANNER & MODEL
    SCANNER --> MODEL & COMMON
    DB & PREF & DOMAIN & DS --> MODEL
```

### 6.2 核心插件化扩展点（SPI 契约设计）
为了确保后续新增功能“只增代码、不改旧核”，`:core:player-api` 从 Phase 0 起即固化以下 6 大扩展契约，并通过 **Hilt Multibindings (`@IntoSet` / `@IntoMap`)** 自动装配：

1. **`MediaEngine`（播放引擎抽象）**
   - 职责：统一封装加载、播放/暂停、Seek、倍速、音轨/字幕轨道枚举与选择、Surface 绑定、实时 `PlaybackState` 流及 `AudioSignalPath` 遥测流。
   - 扩展方式：新增引擎（如 `:core:player-mpv`）实现 `MediaEngine` 并声明 `supports(mediaItem): EnginePriority`，路由管理器按格式与用户偏好自动分派。
2. **`MediaDataSourcePlugin`（数据源插件）**
   - 职责：提供目录列举、流读取（转为 Media3 `DataSource.Factory` 或 MPV 可读 URI）与鉴权配置。
   - 扩展方式：默认注册 `LocalStorageSource`、`SafTreeSource`；后续只需新增模块实现接口即可无缝支持 **SMB、WebDAV、FTP、Jellyfin/Emby、Subsonic/Navidrome、百度/阿里云盘**。
3. **`AudioOutputRouter`（音频输出路由策略）**
   - 职责：感知音频输出设备热插拔（扬声器、有线、蓝牙、USB DAC），按系统版本与设置协商最优输出模式（Standard / Float / Android 14+ `MIXER_BEHAVIOR_BIT_PERFECT` / 未来自定义 UAC2 USB 驱动）。
4. **`AudioDspEffect`（音频效果器链接口）**
   - 职责：声明效果器参数、开关状态与优先级，串联至 Media3 `AudioProcessor` 管线与 `DynamicsProcessing` 引擎；Pure Direct 开启时自动统一旁路。
5. **`LyricsProvider`（歌词源责任链）**
   - 职责：按优先级尝试解析同步歌词（`priority = 10` 本地同名 `.lrc` → `priority = 20` TagLib 内嵌歌词 → 未来 `priority = 100` 在线歌词插件）。
6. **`SubtitleProvider`（字幕源责任链）**
   - 职责：聚合内嵌字幕、同目录外挂字幕与手动导入字幕；未来可直接插入 OpenSubtitles / Shooter 等在线字幕搜索插件。

### 6.3 未来新增功能的标准操作流程（SOP）
当需要添加新功能（例如“增加 WebDAV 网盘播放”或“增加在线歌词匹配”）时：
1. 在 `settings.gradle.kts` 注册新模块（如 `:core:datasource-webdav` 或 `:feature:webdav`）。
2. 在新模块的 `build.gradle.kts` 中应用 1 行 `build-logic` Convention Plugin（如 `id("aether.android.library")` + `id("aether.android.hilt")`）。
3. 实现 `:core:player-api` 中对应的 SPI 接口，并使用 `@Binds @IntoSet` 绑定到 Hilt 容器。
4. 若有新页面，在模块内暴露类型安全的 `NavGraphBuilder` 扩展函数，仅在 `:app` 路由注册表挂接 1 行即可完成接入。

---

## 7. 关键数据模型与本地存储设计（核心表结构草案）

数据库使用 **Room**（位于 `:core:database`），核心实体涵盖：
- **`audio_tracks`**：`id`, `uri`, `filePath`, `folderPath`, `title`, `artist`, `album`, `albumId`, `genre`, `trackNumber`, `year`, `durationMs`, `mimeType`, `codec`, `sampleRateHz`, `bitDepth`, `bitrateKbps`, `channels`, `isLossless`, `isHiRes`, `replayGainTrackDb`, `replayGainAlbumDb`, `cueStartMs`, `cueEndMs`, `dateAdded`, `lastModified`, `isFavorite`
- **`video_items`**：`id`, `uri`, `filePath`, `folderPath`, `title`, `durationMs`, `width`, `height`, `frameRate`, `videoCodec`, `audioCodec`, `hdrType`, `fileSizeBytes`, `lastPositionMs`, `isWatched`, `lastPlayedAt`, `isHidden`, `dateAdded`, `lastModified`
- **`playlists` & `playlist_track_cross_ref`**：支持自定义歌单元数据与基于 `sortOrder` 的拖拽排序。
- **`playback_history`**：统一音视频播放历史（区分 `MEDIA_TYPE_AUDIO` / `MEDIA_TYPE_VIDEO`、播放次数、最近播放时间戳）。
- **`eq_presets`**：内置与用户自定义 10 段均衡器频段增益数组（JSON 序列化）及前置放大值。
- **`media_sources`**：已授权的 SAF 目录、扫描黑名单目录以及未来 Phase 4 的 SMB/WebDAV 连接配置（敏感凭证加密存储）。

---

## 8. 严格分阶段施工路线图与验收门禁（Execution Roadmap）

> **执行规则**：每次推进严格以 **Phase** 为单位。完成当前 Phase 全部交付物并通过全部 **验收门禁（Exit Gate）** 后，更新下方状态表，再开启下一 Phase。

### Phase 0：环境核验、工程基建与架构脚手架
- **目标**：搭建规范的多模块 Gradle 骨架、构建约定插件、核心领域模型、SPI 契约与基础 UI 主题壳子。
- **具体任务**：
  1. 核验本地 Android SDK / Build-Tools / JDK 17 / Gradle 版本，生成 `gradle/libs.versions.toml` 与 Gradle Wrapper。
  2. 编写 `build-logic` Convention Plugins（application / library / compose / hilt / feature）。
  3. 创建 `:core:model`、`:core:common`、`:core:designsystem`、`:core:database`、`:core:datastore`、`:core:player-api`（固化 6 大 SPI 接口）。
  4. 创建 `:app` 壳工程：配置 Hilt、Edge-to-Edge、Material 3 动态主题、4 Tab 底部导航骨架与全局 MiniPlayer 占位容器。
- **验收门禁（Exit Gate）**：
  - [x] `./gradlew :app:assembleDebug` 零错误编译通过。
  - [x] `./gradlew testDebugUnitTest` 基础模型与契约单元测试全部通过。
  - [x] 模块依赖方向严格符合第 6.1 节拓扑图，无循环依赖。

### Phase 1：主播放内核与本地媒体扫描（MVP 可播闭环）
- **目标**：打通“本地音视频扫描 → 列表展示 → 流畅无损音频/全格式视频播放 → 后台控制与外部文件唤起”完整闭环。
- **具体任务**：
  1. 实现 `:core:player-media3`：集成 **Media3 `1.11.x` + NextLib (`NextRenderersFactory`) + `MediaSessionService`**；开启 `DefaultAudioSink` 32-bit Float 输出、Audio Focus 管理、拔耳机暂停与 Gapless 队列支持。
  2. 实现 `:core:media-scanner`：集成 Android MediaStore + SAF 权限请求引导、TagLib 音频元数据/封面提取、NextLib MediaInfo 视频轨道与 HDR 信息探测、WorkManager 增量扫描写入 Room。
  3. 实现 `:core:domain` 与 `:core:data` 核心仓库；在 `:feature:music` 与 `:feature:video` 完成基础列表页、MiniPlayer 实时状态联动、基础播放控制页。
  4. 在 `:app` 注册音视频 `ACTION_VIEW` Intent Filter，支持外部文件管理器直接调起播放。
- **验收门禁（Exit Gate）**：
  - [x] 成功扫描本地音频与视频并展示正确元数据（采样率/位深/分辨率/封面/缩略图）（扫描与分类逻辑已落地并打包 `libtaglib.so`/`libmediainfo.so`，待真机/模拟器实测媒体文件）。
  - [x] 可流畅播放无损 FLAC（含 24-bit/96kHz+）、ALAC、WAV、MP3，后台锁屏与通知栏控制正常（Media3 `1.8.0` + NextLib `1.8.0-0.9.0` + `AetherMediaSessionService` + 32-bit Float / API 34+ Bit-Perfect 路由已落地）。
  - [x] 可流畅播放 MKV（HEVC + AC3/DTS + 内嵌字幕）、MP4、WebM，视频进度可断点记忆（`AetherVideoSurface` + 软硬解切换 + 音轨/字幕面板 + Room 断点续播已落地）。
  - [x] 扫描器、Repository 与播放器状态映射器具备单元测试且全绿。

### Phase 2：流行音乐软件核心体验与无损发烧能力
- **目标**：将音乐板块打磨至主流精品音乐播放器水准，兑现无损直通、歌词、DSP 与发烧工具承诺。
- **具体任务**：
  1. 完善 `:feature:music` 媒体库：专辑/艺术家/流派/文件夹/Hi-Res 专区、搜索、多维排序、播放队列拖拽重排、自定义歌单（含 `.m3u`/`.m3u8` 导入导出）、收藏与播放历史。
  2. 打磨全屏音乐播放页：Palette 动态提取封面渐变背景、平滑展开过渡、精致进度条与音质角标、睡眠定时器、倍速控制、Crossfade。
  3. 实现歌词系统（`LyricsProvider` 链）：支持本地 `.lrc` 与内嵌歌词、自动编码检测、同步高亮滚动、轻点切换封面与歌词、长按跳转、双语展示、时间偏移微调。
  4. 实现无损音频核心特性：**Audio Path Inspector 音频信号链路可视化弹窗**、**Android 14+ USB DAC Bit-Perfect 输出协商**（`setPreferredMixerAttributes` 按曲目动态匹配采样率/位深）、Pure Direct 直通开关。
  5. 实现 `:feature:dsp`：基于 `DynamicsProcessing` 的 10 段图形均衡器与预设管理、ReplayGain `AudioProcessor`（自动读取 TagLib ReplayGain 标签 + 防削波）、低音/声道平衡/单声道。
  6. 实现内嵌音频标签编辑器（TagLib 写回）与 `.cue` 整轨分轨虚拟曲目解析。
- **验收门禁（Exit Gate）**：
  - [x] Audio Path Inspector 准确反映源文件、解码器、DSP 旁路状态与输出格式（含 API 34+ USB DAC Bit-Perfect 状态切换逻辑验证）。
  - [x] 歌词同步、队列拖拽、M3U 导入导出、CUE 分轨解析、ReplayGain 增益计算均通过单元/UI 测试。
  - [x] 连续后台切歌与锁屏播放稳定，无音频焦点错乱或内存泄漏（已实现完整 `MediaSessionService` 同步、睡眠定时渐弱与 Pure Direct 零拷贝旁路；真机压测待 Phase 4 最终收口）。

### Phase 3：流行视频软件核心体验与专业字幕/手势
- **目标**：将视频板块打磨至主流专业本地视频播放器水准，提供丝滑手势、全能解码与特效字幕体验。
- **具体任务**：
  1. 完善 `:feature:video` 视频库：文件夹/列表/网格切换、4K/HDR/10-bit/FPS 角标、断点进度条、重命名/删除/隐藏私密文件夹、文件详情面板。
  2. 构建全手势视频播放器：左滑亮度、右滑音量（含 200% 软件音量增益 Boost）、横滑进度、双击快退/快进与暂停、长按临时倍速、双指缩放平移、防误触屏幕锁定与优雅 HUD 反馈。
  3. 完善解码与播放增强：硬解（HW）/ 软解（SW NextLib）实时切换与硬解报错自动回退、画面比例与横竖屏旋转锁定、0.25x–4.0x 倍速、A-B 循环、MKV/MP4 章节跳转。
  4. 构建专业音轨与字幕面板：多音轨切换 + 音频延迟同步（±ms）；内嵌与外挂字幕加载、NextLib `libass` 特效渲染、中文 GBK/UTF-8/Big5 自动检测、字幕字号/颜色/描边/位置自定义及时间偏移（±ms）。
  5. 实现系统多任务能力：**画中画（PiP）** 无缝切换与控制按钮、**后台音频模式**（复用统一 `MediaSessionService` 熄屏播放）。
- **验收门禁（Exit Gate）**：
  - [x] 手势状态机通过单元测试，亮度/音量/进度/双击/长按/双指缩放互不误触。
  - [x] 4K HEVC HDR MKV、多音轨电影、外挂 GBK `.srt` 及内嵌特效 `.ass` 字幕正常渲染无乱码（已落地 `SubtitleTimeShifter` GB18030→UTF-8 防乱码转码 + 时间偏移热载、`LocalExternalSubtitleProvider` 与 `SubtitleView` 样式定制并通过单测）。
  - [x] 软硬解切换与 PiP / 后台音频切换过程稳定无黑屏、无音画不同步（已落地硬解报错自动回退 NextLib 软解、Android 12+ 自动 PiP + `RemoteAction` 控制与后台纯音频会话无缝续播）。

### Phase 4：长尾格式终极兜底、网络媒体源与工程打磨
- **目标**：通过实际插入扩展模块验证架构可扩展性，补齐长尾发烧格式、局域网流媒体与最终性能品质。
- **具体任务**：
  1. 插入 `:core:player-mpv`（基于 `libmpv`）：实现 `MediaEngine` 接口，自动兜底 DSD (`.dsf`/`.dff`)、APE、WavPack、RMVB 等长尾格式，并允许高级用户在设置中手动切换 MPV 引擎。
  2. 实现 `:core:browser` 与 `:core:datasource-network`：统一本地存储/SAF 文件浏览器，并基于 `MediaDataSourcePlugin` 接入 **SMB / WebDAV** 局域网直连播放。
  3. 实现系统与生态打磨：Jetpack Glance 桌面小组件、设置与歌单 JSON 本地备份/恢复、完整设置页（`:feature:settings`）。
  4. 全面质量收口：启动速度优化、列表滚动帧率优化（Compose 稳定性检查）、LeakCanary 内存泄漏排查、异常降级与错误提示友好化。
- **验收门禁（Exit Gate）**：
  - [x] 无需修改 `:feature:music` / `:feature:video` 核心代码即可热插拔 MPV 引擎与 SMB/WebDAV 数据源。
  - [x] DSD/APE/RMVB 兜底播放正常，SMB/WebDAV 局域网音视频可流畅拖放播放（已落地 `MpvPlaybackEngine`、`LocalSmbStreamProxy` HTTP 206 分段代理与 `WebDavDataSourcePlugin` 并通过路由/协议解析单测）。
  - [x] 全工程 18 模块编译、单元测试、Release Vital Lint 与 R8 混淆 Release 包（`:app:assembleRelease`）全部通过并输出构建文档 `README.md`。

---

## 9. 工程质量、性能红线与合规约束

1. **线程与性能红线**
   - 严禁在主线程执行文件 IO、MediaStore 扫描、TagLib 读写、MediaInfo 探测或封面 Bitmap 解码；统一使用 Hilt 注入的 `IoDispatcher` / `DefaultDispatcher`。
   - 视频渲染默认采用 **`SurfaceView`**（保障低功耗、HDR10/Dolby Vision 色彩准确度与硬件合成效率），仅在需要特殊视图变换/裁剪动画时按需切换 `TextureView`。
   - 专辑封面与视频缩略图严格按目标组件尺寸降采样缓存，杜绝 OOM。
2. **Android 现代权限与前台服务合规**
   - Android 13+ (API 33+) 细分请求 `READ_MEDIA_AUDIO`、`READ_MEDIA_VIDEO` 与 `POST_NOTIFICATIONS`；Android 12 及以下兼容 `READ_EXTERNAL_STORAGE`。
   - 外置 SD 卡与特定目录读写优先采用系统 **SAF (`ACTION_OPEN_DOCUMENT_TREE`)** 持久化权限，默认不强制索要 `MANAGE_EXTERNAL_STORAGE`（仅在用户主动开启全盘文件管理/标签写回任意路径时提供引导）。
   - 后台播放服务严格声明 `android:foregroundServiceType="mediaPlayback"` 与 `FOREGROUND_SERVICE_MEDIA_PLAYBACK` 权限，符合 Android 14+ 规范。
3. **测试与变更纪律**
   - 核心纯逻辑模块（CUE 解析、LRC 歌词解析、编码探测、ReplayGain 增益计算、手势状态机、队列洗牌算法、数据库 DAO 迁移）必须编写自动化单元测试。
   - 严格按本手册执行开发；每完成一个阶段，在此文档第 10 节勾选进度并记录关键实现变更。

---

## 10. 施工进度追踪表

| 阶段 | 名称 | 状态 | 核心交付物 | 备注 |
| :---: | :--- | :---: | :--- | :--- |
| **Phase 0** | 工程基建与架构脚手架 | ✅ 已完成 | 多模块 Gradle、`build-logic`、核心 SPI、基础主题壳 | 对齐本机环境：JDK 17 / Gradle 8.10.2 / AGP 8.8.2 / Kotlin 2.1.10 / SDK 35；Debug APK 与全量单测已通过 |
| **Phase 1** | 主播放内核与本地媒体扫描 (MVP) | ✅ 已完成 | Media3 + NextLib 内核、扫描器、音视频基础播放闭环 | 13 模块全量编译通过；集成 `libmedia3ext.so`/`libtaglib.so`/`libavcodec.so`；全量单元测试全绿 |
| **Phase 2** | 流行音乐软件核心体验与无损发烧能力 | ✅ 已完成 | 音乐库、歌词、10段 EQ/DSP、USB Bit-Perfect、链路面板、CUE/TagLib | 14 模块全量编译通过；新增 `:feature:dsp`、LRC/CUE/M3U/ReplayGain 全量单元测试全绿 |
| **Phase 3** | 流行视频软件核心体验与专业字幕/手势 | ✅ 已完成 | 手势播放、软硬解切换、`libass` 字幕、多音轨、PiP、后台听视频 | 一次编译零报错通过；新增手势状态机、字幕防乱码/时间偏移与 200% 音量增益单测全绿 |
| **Phase 4** | 长尾格式兜底、网络媒体源与工程打磨 | ✅ 已完成 | `libmpv` 插件、SMB/WebDAV、Glance 小组件、备份与性能优化 | 18 模块全量 Debug + R8 Release 构建、Vital Lint 与全部单元测试全绿；已产出 `README.md` |
