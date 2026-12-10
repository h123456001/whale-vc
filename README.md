# 鲸变 · WhaleVC

[![Release: v0.8.0](https://img.shields.io/badge/Release-v0.8.0-brightgreen.svg)](https://github.com/weijievpl/whale-vc/releases/tag/v0.8.0)
[![APK: cloud signed](https://img.shields.io/badge/APK-cloud%20signed-orange.svg)](https://github.com/weijievpl/whale-vc/releases/tag/v0.8.0)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Platform: Android](https://img.shields.io/badge/Platform-Android%2010%2B-green.svg)](https://developer.android.com)
[![Engine: Native Kotlin + ORT](https://img.shields.io/badge/Engine-48kHz%20Kotlin%20%2B%20ORT-purple.svg)](https://onnxruntime.ai)

**安卓端本地实时 AI 变声器（GPL-3.0 开源免费）。**
说话的同时，手机在本地直接把你的声音实时转换成任意 RVC 音色——**不联网、不上传音频、不设账号**；通过 **免 Root（Shizuku）** 或 **Root** 虚拟麦克风注入，把变声后的声音实时送进微信 / QQ / 游戏 / 语音连麦 / 直播等任意录音应用：对方听到的就是变声后的你。

也能当离线工坊用：选一段音频或视频，整段转换成目标音色，A/B 对比后直接分享。

> **核心亮点（`v0.8.0` 正式签名版已发布）**：
> - **真·液态玻璃底栏与灵动岛**：Backdrop 2.0.0 实时背景折射、可跟手滑动导航；挖孔居中黑曜石工作台，支持触摸/音量键三档触发、横竖屏重排及大屏420dp卡片布局；Root音量键默认关闭且与零读屏无障碍互斥。
> - **实时音频进阶**：共享48 kHz音效板（叠加/压麦）、本地黑胶流式伴奏与系统MediaSession控制、环境残差延时对齐；可选Silero VAD与GTCRN按需验签下载。
> - **声纹与角色工作流**：一键语音自标定、参考视频/音频提取角色档案、六套音频机架预设；照片背景与主题色联动。
> - **性能与透明工程**：端上`.pth`快编/权重复用，下载Range并发与断点续传，实时双口径延迟HUD；632项纯JVM测试，0 fail / 0 error / 0 skip。
> - **官方云端签名与OTA**：Release资产由GitHub Actions正式签名；应用内更新校验SHA-256后再安装。正式包名`com.whalevc.app`，UI测试包`com.whalevc.design`。

| 包名 | 用途 |
|---|---|
| `com.whalevc.app` | 正式版「鲸变」（官方正式签名，支持应用内 OTA 原地升级） |
| `com.whalevc.design` | UI 测试版「鲸变 UI」，可与正式版共存 |

---

## 快速上手（3 步）

1. **安装并完成入场权限准备**：从 [Releases](https://github.com/weijievpl/whale-vc/releases/latest) 下载正式签名 `app-release.apk`（或在旧版 App 内「设置 → 检查更新」一键 OTA 升级）。首次进入按引导一键授予麦克风、全部文件访问、后台电池无限制与常驻通知权限。
2. **获取基础模型并导入任意音色**：
   - 在「设置 → 原生引擎」点击下载或本地导入 `HuBERT` 与 `RMVPE` 基础模型（仅在你主动点击时联网）；
   - 在「模型」页点右上角 **`+ 导入`**，直接选原版 RVC `.pth`（可附 `.index`）或 `.zip` 音色包，手机端自动完成双档量化注册，也可以直接从模型广场一键下载。
3. **开启实时变声与虚拟麦**：在「总线」页点「启动变声」先试听确认效果；随后在「声卡 / 虚拟麦」页选择 **免 Root（Shizuku）** 或 **Root** 注入模式，再去微信 / QQ / 游戏开麦即可。

---

## 功能一览（`v0.8.0` 正式版）

### 1. 液态玻璃导航与灵动岛悬浮工作台（PR #71）
- `backdrop-android:2.0.0` 提供实时背景模糊与水滴折射底栏；手指拖动时图标同步高亮，松手才切页。
- 黑曜石灵动岛按顶部挖孔定位，横竖屏重新居中；手机小屏展开铺满，平板/横屏展开为居中最多420dp卡片；点外部收起，静止4秒后胶囊淡化。
- 提供仅触摸、仅音量键、混合三档模式，8dp非触摸微点隐身提示；Root音量键（默认关闭）与零读屏Accessibility互斥。
- 四格音效板连接真实48 kHz混音总线，支持叠加/压麦；照片背景主题与主色联动。

### 2. 实时音频、黑胶与语音增强（PR #72/#73）
- 48 kHz音效板与共享软限幅；本地黑胶流式伴奏及Android `MediaSession` 播放器控制，不需第三方账号。
- RNNoise环境残差延时对齐融合；Silero VAD和GTCRN按需下载/导入并验SHA-256，不增大基础APK。
- 一键语音自标定、参考视频/音频角色档案提取、六套广播机架预设及实时双口径延迟HUD。

### 3. 全原生引擎、导入与更新（PR #67/#68及既有功能）
- 48 kHz Kotlin + ONNX Runtime，标准/省电/高级三档；支持RMVPE/FCPE，QNN组件经用户许可后按需获取。
- 手机上的RVC `.pth` + `.index` 导入和快编；基础模型按需下载/导入并验签。
- 正式Release由GitHub Actions签名；App内OTA在安装前核验SHA-256。官方包`com.whalevc.app`，体验包`com.whalevc.design`。

### 4. CI与开源合规
- **632项纯JVM单测**（0 fail / 0 error / 0 skip）；prod/design双变体CI构建与R8入口检查。
- `THIRD_PARTY_NOTICES.md`列出组件许可；Echidna非商用约束与替换计划已披露。

---

## 版本演进与实测体积对比

| 版本 | 正式签名产物 | 实测精确大小 | 相对 `v0.6.0` | 核心变化 |
|---|---|---:|---:|---|
| `v0.6.0` | ✅ 已发布 | `app-release.apk` | `89,538,335 B`（`85.39 MiB`） | 基线 | M1 免Root Shizuku注入、SPSC管线、269单测 |
| `v0.7.0` | ✅ 已发布 | `app-release.apk` | `19,502,768 B`（`18.60 MiB`） | −78.22% vs 0.6.0 | M2端上`.pth`/`.index`导入、M3原生48kHz引擎、371单测 |
| **`v0.8.0`** | ✅ 正式发布 | `app-release.apk` | 正式Release签名资产实测数值待发布工作流核验 | 以发布资产为准 | PR #71/#72/#73完整收官、Backdrop灵动岛/Root热键/音频进阶/632单测 |

> 版本APK字节数仅记录GitHub Release中的正式签名`app-release.apk`实测值；Debug或unsigned产物不用于正式体积声明。

---

## 架构一览

```mermaid
flowchart LR
    subgraph Capture["采集层 (48 kHz)"]
        MIC["AudioRecord 采集"]
        RN["RNNoise 48 kHz 降噪"]
        RACK["EchidnaRack 音频机架"]
    end
    subgraph Engine["原生流式推理引擎 (Kotlin + ORT)"]
        CV["HuBERT / ContentVec<br/>特征提取"]
        F0["RMVPE / FCPE<br/>基频提取"]
        IDX["FAISS .index 检索"]
        GEN["stream-qdq 生成器<br/>(标准 300ms / 省电 500ms / 高级 250ms)"]
        SOLA["FIXED_FADE / SOLA2 拼接"]
    end
    subgraph Output["单写者播放与注入 (rvc-playback)"]
        AT["AudioTrack 本地监听"]
        INJ["虚拟麦注入<br/>免 Root (Shizuku) / Root"]
    end
    MIC --> RN --> RACK --> CV
    RACK --> F0
    CV --> IDX --> GEN
    F0 --> GEN
    GEN --> SOLA --> AT
    SOLA --> INJ
```

- 全部推理与模型转换在手机本地完成；**零云端音频上传，零账号登录**；
- `rvc-playback` 为 `AudioTrack.write` 与虚拟麦注入的唯一单写者线程，严格防多线程写竞态。

---

## 版本路线图

| 版本 | 状态 | 重点方向 |
|---|---|---|
| `v0.6.0` | ✅ 已发布 | 免Root Shizuku注入、SPSC管线、正式签名与OTA |
| `v0.7.0` | ✅ 已发布 | 端上`.pth`导入、全原生48kHz ORT引擎 |
| `v0.8.0` | ✅ 已发布 | 液态玻璃底栏/灵动岛、Root音量键、音效板/黑胶/降噪/声纹档案、性能HUD |
| `v0.9.0` | 🧭 规划中 | 聚焦全芯片性能优化、替换非商用机架依赖、旗舰UI精雕；具体范围以开发与审计结果为准 |

---

## 已知限制

- 目前深度真机验证以 **小米 15 Pro（骁龙 8 Elite / SM8750 / Android 16）** 为主，其他机型/ROM 欢迎在 Issues 反馈兼容性。
- 免 Root 虚拟麦依赖系统已运行官方 [Shizuku](https://github.com/RikkaApps/Shizuku)；无 Shizuku 且无 Root 时，仍可完整使用本地实时监听试听与离线音视频工坊。
- `v0.7.0` 启用全新 `stream-qdq` 原生角色格式；早期旧版角色会保留并提示使用原版 `.pth` 重新导入（几秒即可在端上自动转换）。
- 高通 QNN NPU 加速组件默认关闭且仅在用户同意高通许可后按需下载，除 V75 外其余芯片档位仍处于实验验证阶段，日常推荐直接使用内置 ORT CPU 引擎。

---

## 仓库结构

```text
android/                    Android App 工程
  app/src/main/java/...      Kotlin：Compose 界面、48 kHz 原生流式引擎、.pth 直导、Shizuku/Root 注入仲裁
  app/src/main/assets/       APK 内置资源（PTH 转换模板 pthkit.zip、注入 helper DEX）
  app/src/debug/assets/      仅 Debug 使用的测试素材（不进入 Release APK）
  app/src/main/jniLibs/      ORT / RNNoise / EchidnaRack 及系统支撑库（零高通 QNN 专有库）
model-builder/              RVC 模型转换 / 打包辅助工具
tools/                      开发验证与 CI 护栏脚本（verify.sh、ci-assert-tests.py、R8 keep 断言）
docs/                       审计记录、实验报告与路线图
```

## 构建与本地校验

| 依赖 | 版本 |
|---|---|
| JDK | 17+ |
| Android SDK | compileSdk 37 |
| Gradle / AGP | 8.14.4（带 `distributionSha256Sum` 校验） / 8.13 |
| ONNX Runtime Java | 1.22.0 |
| Qualcomm QNN | 可选：用户同意许可后通过 `QnnPack` 按需下载，不随 APK/Gradle 捆绑 |

```bash
# 运行完整 JVM 单测（当前棘轮 632 条）+ 双变体构建校验
bash tools/verify.sh

# 单独构建 Debug / Release
cd android
./gradlew :app:assembleProdDebug     # 正式包名 com.whalevc.app
./gradlew :app:assembleDesignDebug   # 隔离测试包名 com.whalevc.design
```

> 仓库跟踪配置零本机路径硬编码，标准 Linux / macOS / Windows 环境克隆后可直接构建；详见 `CHANGELOG.md` 与 `docs/SECURITY_HARDENING_LOG.md`。

---

## 致谢

- 感谢 **蓝色大肥鱼（DeepSeek）** 的辛勤付出——本项目早期大量代码、调试与验证工作由其协助完成。
- RVC 推理/训练架构源自 [RVC-Project](https://github.com/RVC-Project/Retrieval-based-Voice-Conversion-WebUI)（MIT），完整第三方许可与权重归属见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) 与 [`NOTICE`](NOTICE)。
- M1 Shizuku 免 Root 单向 `TX_LIVE_PUSH` 注入子集与 M2 端上 `.pth` 直导链移植自 [MicMask](https://github.com/Taocrypt/MicMask)（GPL-3.0，commit `705e5505a9edf8bf9796493b2a8a914689ae496d`），免 Root shell 身份由 [Shizuku](https://github.com/RikkaApps/Shizuku)（Apache-2.0）提供；直导思路借鉴 [mobile-rvc](https://github.com/nasuiyile/mobile-rvc)（MIT）。
- 其他参考与借鉴：
  - [Sonic-Keyframe](https://github.com/uninitd/Sonic-Keyframe)：离线音视频转换、快捷磁贴等交互思路
  - [rvc-ui-](https://github.com/Mavic-png/rvc-ui-)：模型管理与界面组织
  - `v0.8.0` 液态玻璃交互参考：[SukiSU-Nova](https://github.com/SukiSU-Nova/SukiSU-Nova)（GPL-3.0）、[AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（Apache-2.0）

## v0.8.0 音频与媒体功能（PR #72/#73）

正式版已包含四槽本地音效板（叠加/压麦）、1 MiB SPSC本地黑胶流式伴奏、用户授权的Android MediaSession播放器控制、可选RNNoise环境残差对齐与Silero VAD/GTCRN按需验签下载，以及声纹标定和角色参考档案。完整版本范围与工程验证见 [`CHANGELOG.md`](CHANGELOG.md)；混音仍挂接现有`rvc-playback`单写者输出路径。


- **开源协议**：App 源码以 **GPL-3.0** 开源（见 [`LICENSE`](LICENSE)）；第三方组件许可详见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)。
- **项目红线**：
  - 不收录、不传播任何未经授权的音源训练或编译好的模型；
  - 不修改系统分区 / 内核 / Boot，不内置任何第三方音乐或社交平台账号登录；
  - 不为跑分篡改测试条件，不虚标未验证的延迟或性能数据；
  - 请勿用于冒充他人、诈骗等违法用途。
