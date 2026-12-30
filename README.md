# AetherPlayer v1.2.9 — 安卓全能无损音视频媒体播放器

AetherPlayer 是一款原生 Android 媒体播放器，支持无损音乐、本地与局域网视频，以及可插拔的播放引擎。

## 核心特性总览
- **三种界面风格**。在「设置 → 界面设计风格与布局」中预览和切换纯色极简、亚克力与液态玻璃。风格偏好可随 JSON 备份恢复。
  - 亚克力柔化背景，液态玻璃在 Android 13 及以上使用 AGSL 实现边缘折射和触控高光。低版本或着色器不可用时回退到毛玻璃效果。
  - 左右拖动底栏选中框可切换音乐、视频、浏览和设置。页面从点击位置展开，子菜单和弹窗跟随所选风格。
- **音乐播放页**。竖屏突出专辑封面，横屏将封面与控制区并排显示。轻点顶部音质可查看信号链路，左右滑动封面可操作上一首和下一首。
  - 轻点封面或歌词预览进入全屏歌词，再点一次返回。切换时封面和播放键连续移动，播放进度保持不变。
- **全屏歌词**。支持普通 LRC 逐行跟随、增强 LRC 逐字高亮和双语显示。长按同步歌词可跳转，歌词页可直接调整播放进度、切歌、打开队列或调整字号、对齐和时间偏移。
  - 滑动时暂停自动跟随。播放中停止浏览约 4 秒后自动跟上当前句，也可点「回到当前」。暂停播放时保留阅读位置。
  - 歌词背景使用高斯模糊的专辑封面，切歌时平滑过渡到新配色。没有封面时使用主题渐变。
- **双引擎可插拔架构**：
  - **主引擎 (`:core:player-media3`)**：AndroidX Media3 `1.8.0` + NextLib `1.8.0-0.9.0`（FFmpeg / `dav1d` AV1 / `libass` ASS 特效字幕）+ `MediaSessionService` 锁屏/通知栏/蓝牙控制。
  - **专业兜底引擎 (`:core:player-mpv`)**：内置 `libmpv`，在自动模式下零侵入接管 **DSD (`.dsf`/`.dff`)、APE、WavPack、RMVB、WMV** 等长尾格式，也支持在设置中一键切换为全局 MPV 引擎。
- **无损音频与发烧体验**：
  - 32-bit Float 无截断 PCM 管线 + Android 14+ 外接 USB DAC **Bit-Perfect (`MIXER_BEHAVIOR_BIT_PERFECT`)** 动态采样率协商 + **Pure Direct** 零拷贝旁路开关。
  - 实时 **Audio Signal Path** 四段信号链路面板、10 段 ISO 图形均衡器（`DynamicsProcessing`）、ReplayGain 软限幅防削波、低音增强、声道平衡、单声道、静音跳过与 Crossfade。
  - 多维音乐库（歌曲/无损 Hi-Res/专辑/艺术家/文件夹/歌单/我喜欢）、`.m3u`/`.m3u8` 导入导出、`.cue` 整轨分轨解析、Palette 动态专辑封面渐变、双语同步歌词链（本地 `.lrc` + 内嵌标签）、睡眠定时渐弱与 TagLib 标签编辑。
- **专业视频播放与系统融合**：
  - 全手势控制（左滑亮度、右滑音量 0–200% 软件增益、横滑进度、双击快退/暂停/快进、长按 2.0x 倍速、双指捏合缩放平移、童锁防误触）。
  - 硬解失败自动回退 FFmpeg 软解、6 种画面比例、横竖屏锁定、A-B 循环、章节跳转、多音轨同步、外挂字幕 UTF-8/GB18030 防乱码转码与毫秒偏移、样式定制。
  - 画中画（PiP + `RemoteAction` 控制 + Android 12+ 自动入 PiP）、后台纯音频播放、Glance 桌面小组件、外部文件管理器 `ACTION_VIEW` 唤起。
- **统一媒体源与数据迁移**：
  - 插件化支持 **本地存储 / SAF 外置目录 / SMB2·SMB3 局域网 NAS（内置本地 HTTP 206 Range 代理）/ WebDAV / HTTP·HLS·DASH 流媒体**。
  - 一键 JSON 备份与恢复（主题、无损音频设置、自定义 EQ 预设与歌单）。

## 18 模块工程结构
- `build-logic/` — 7 个 Gradle Convention Plugins 与统一 Version Catalog (`gradle/libs.versions.toml`)
- `:app` — 应用装配、导航路由、双引擎视频表面分发、PiP、Glance 小组件与 R8 规则
- `:core:model` / `:core:common` / `:core:player-api` / `:core:domain` / `:core:data` / `:core:database` / `:core:datastore` / `:core:designsystem`
- `:core:player-media3` / `:core:player-mpv` / `:core:media-scanner` / `:core:datasource-network`
- `:feature:music` / `:feature:video` / `:feature:dsp` / `:feature:browser` / `:feature:settings`

## 本地构建、签名与测试命令

> 环境要求：JDK 17+、Android SDK 35（在 `local.properties` 中配置 `sdk.dir`）。
> Release 正式签名：复制 `keystore.properties.example` 为 `keystore.properties`（已加入 `.gitignore`）并指向本地 `.jks` 密钥库；亦支持通过环境变量 `AETHER_KEYSTORE_PATH` / `AETHER_STORE_PASSWORD` / `AETHER_KEY_ALIAS` / `AETHER_KEY_PASSWORD` 注入 CI 签名。

```powershell
# 编译 Debug 安装包（自动带调试签名）
.\gradlew.bat :app:assembleDebug

# 编译 R8 混淆压缩且已 V2+V3 正式签名的 Release 安装包（输出 app/build/outputs/apk/release/app-release.apk）
.\gradlew.bat :app:assembleRelease

# 运行全工程 18 模块单元测试
.\gradlew.bat test

# 检查音乐界面和正式版的 Android Lint
.\gradlew.bat :feature:music:lintDebug :app:lintVitalRelease
```

## 后续扩展新功能指南
1. 在 `settings.gradle.kts` 注册新模块并应用 `aether.android.library` / `aether.android.feature` 约定插件。
2. 按需实现 `:core:player-api` 的 6 大 SPI 接口（`MediaEngine` / `MediaDataSourcePlugin` / `AudioOutputRouter` / `AudioDspEffect` / `LyricsProvider` / `SubtitleProvider`），通过 Hilt `@Binds @IntoSet` 自动注入，**无需修改现有音乐/视频业务模块**。

## 致谢与开源协议
- 核心开源依赖：[AndroidX Media3](https://github.com/androidx/media)、[NextLib](https://github.com/anilbeesetti/nextlib)、[libmpv-android](https://github.com/jarnedemeulemeester/findroid) / [mpv](https://mpv.io/)、[TagLib](https://github.com/Kyant0/TagLib)、[Haze](https://github.com/chrisbanes/haze)、[Coil](https://github.com/coil-kt/coil)、[SMBJ](https://github.com/hierynomus/smbj)。
- 本项目基于 [GNU General Public License v3.0 (GPL-3.0)](LICENSE) 开源。
