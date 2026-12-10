# 鲸变 · WhaleVC

[![Release: v0.7.0](https://img.shields.io/badge/Release-v0.7.0-brightgreen.svg)](https://github.com/weijievpl/whale-vc/releases/tag/v0.7.0)
[![APK: 18.60 MiB](https://img.shields.io/badge/APK-18.60%20MiB%20(%E2%88%9278.2%25)-orange.svg)](https://github.com/weijievpl/whale-vc/releases/tag/v0.7.0)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Platform: Android](https://img.shields.io/badge/Platform-Android%2010%2B-green.svg)](https://developer.android.com)
[![Engine: Native Kotlin + ORT](https://img.shields.io/badge/Engine-48kHz%20Kotlin%20%2B%20ORT-purple.svg)](https://onnxruntime.ai)

**安卓端本地实时 AI 变声器（GPL-3.0 开源免费）。**
说话的同时，手机在本地直接把你的声音实时转换成任意 RVC 音色——**不联网、不上传音频、不设账号**；通过 **免 Root（Shizuku）** 或 **Root** 虚拟麦克风注入，把变声后的声音实时送进微信 / QQ / 游戏 / 语音连麦 / 直播等任意录音应用：对方听到的就是变声后的你。

也能当离线工坊用：选一段音频或视频，整段转换成目标音色，A/B 对比后直接分享。

> **核心亮点（`v0.7.0` 正式签名版已发布）**：
> - **体积暴瘦 −78.22%**：移除 Chaquopy Python 运行时与 APK 内 14 个高通专有库，正式签名 APK 仅 **`18.60 MiB`**（`19,502,768 B`，相比 `v0.6.0` 的 `85.39 MiB`）；
> - **手机零电脑直导原版 RVC 模型**：直接选择原版 `.pth` + 可选 `.index`，端上自动完成双档量化（标准档 / 省电档），**无需 PC 转换工具**；
> - **免 Root 可用**：官方 Shizuku 免 Root 单向音频注入（`TX_LIVE_PUSH`）+ Root 深度兼容 + 普通试听兜底；
> - **全原生 48 kHz 流式引擎**：纯 Kotlin + ONNX Runtime 端到端 48 kHz 推理（开箱即用 CPU 推理，可选按需许可下载高通 QNN NPU 加速包）；
> - **官方云端签名 & 应用内一键 OTA**：GitHub Actions 正式签名发版，App 内「设置 → 检查更新」校验 SHA-256 后原地升级。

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

## 功能一览（`v0.7.0` 已实现）

### 1. 全原生 48 kHz 实时变声引擎（M3）
- **三档自适应推理**：标准档（300 ms）/ 省电档（500 ms）/ 高级档（250 ms），支持 `RMVPE` / `FCPE` 基频前端、`FIXED_FADE`（默认）/ `SOLA2` 拼接模式；
- **开箱即用 + 按需加速**：内置 ONNX Runtime CPU 推理与 RNNoise 48 kHz 实时降噪；高通 QNN 2.42.0 NPU 组件在用户阅读并同意许可后按需下载（SHA-256 校验，不随 APK 捆绑）；
- **实时保护机制**：三线程双 SPSC 环形缓冲管线、ADPF 性能提示（API 31+）、静音门限与停机安全收敛，无异常吞错。

### 2. 端上原版 `.pth` + `.index` 直导与模型广场（M2）
- **零 PC 工具直导**：直接导入标准 RVC v1 / v2（32k / 40k / 48k）原版 `.pth` 权重与 FAISS `.index` 检索文件，端上自动生成标准档 + 省电档 `stream-qdq` 模型并做干跑校验；
- **实时可视化进度**：导入过程实时展示 `5% → 100%` 阶段进度条（`(1/2 标准档)` / `(2/2 省电档)`），顶栏 `+ 导入` 自动识别 `.pth` 与 `.zip` 智能分流；
- **模型广场**：内置在线音色目录多镜像探测下载，支持本地音色管理与一键切换。

### 3. 免 Root（Shizuku）+ Root 双轨虚拟麦克风（M1）
- **免 Root Shizuku 单向注入**：基于官方 Shizuku 的 `TX_LIVE_PUSH` 单向音频注入（兼容 Android 16 建轨路径）、双记忆门与看门狗自动还麦；
- **Root 深度兼容**：保留 Root（AudioPolicy LOOP_BACK / TCP helper）单次覆盖 6 类录音源、自动避开语音唤醒（HOTWORD）、按需注入、舒适噪声、防漏音与孤儿 helper 2 秒自愈；
- **快捷控制**：下拉通知栏「鲸变」快捷磁贴一键启停，通知栏常驻「停止」按钮。

### 4. 离线工坊与本地体验
- 音频 / 视频文件整段变声（视频自动抽音轨），原声 / 变声 **A/B 试听**，一键分享 WAV；
- **霜玻璃 / 工程 / 哑光软质**三种界面材质 × 深色 / 浅色双主题；
- **应用内更新**：GitHub 多镜像回退下载 → SHA-256 强校验 → 拉起系统安装器。

---

## 版本演进与实测体积对比

| 版本 | 正式签名产物 | 实测精确大小 | 相对 `v0.6.0` | 核心变化 |
|---|---|---:|---:|---|
| `v0.6.0` | `app-release.apk` | `89,538,335 B`（`85.39 MiB`） | 基线 | M1 免 Root Shizuku 注入、三线程 SPSC 管线、269 单测 |
| **`v0.7.0`** | `app-release.apk` | **`19,502,768 B`（`18.60 MiB`）** | **−78.22%** | M2 端上 `.pth`/`.index` 直导 + M3 全原生 48 kHz 引擎 + 移除 Chaquopy 与 14 个高通专有 `.so` + 4 项入场权限门禁 + **371** 纯 JVM 单测 |

> 以上数据均为 GitHub Releases 正式签名资产实测字节数，同单位（MiB / Bytes）严格计算。已在小米 15 Pro（SM8750 / Android 16 / HyperOS）真机完成 `v0.7.0` 原生 48 kHz ORT 实时连续变声与端上 `.pth` + `.index` 全链路实测。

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

## 路线图（`v0.8.0` 开发中）

| 版本 | 状态 | 规划内容 |
|---|---|---|
| `v0.6.0` | ✅ 已发布 | 免 Root Shizuku 单向注入、三线程 SPSC 管线、官方正式签名与 OTA |
| `v0.7.0` | ✅ 已发布 | 端上 `.pth`+`.index` 直导、全原生 48 kHz ORT 引擎、APK 暴瘦至 `18.60 MiB`（−78.22%）、371 JVM 单测 |
| **`v0.8.0`** | 🔥 **开发中** | **视觉与交互**：真·液态玻璃可滑动胶囊底栏（AGSL + 阻尼弹簧）、灵动岛悬浮工作台（游戏/聊天免切屏切音色与保命）、悬浮窗权限引导、自定义照片背景主题与自动取色、可选音量键盲操<br>**音频进阶**：48 kHz 实时音效板/语音包压麦混音、黑胶本地流式伴奏与系统 `MediaSession` 控歌（零第三方登录）、RNNoise 残差环境音延时同步、`silero-vad` 门限、一键 3 选 1 声纹自标定、6 套广播级机架预设 |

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
# 运行完整 JVM 单测（当前棘轮 371 条）+ 双变体构建校验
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

## v0.8.0 Audio / Media preview (PR #72)

The in-development audio experience adds a four-slot, locally imported soundboard for short voice effects, with overlay and duck modes. A user-selected local music track is streamed through a fixed 1 MiB SPSC buffer; playback uses Android MediaCodec/MediaExtractor rather than FFmpeg. Optional system-player controls use Android MediaSession and require the user to grant notification-listener access; no third-party music account is embedded.

The PR also adds opt-in RNNoise residual ambience (off by default), optional SHA-256-verified Silero VAD model download/import with an instance-local energy fallback, six bounded Echidna rack presets, and a user-triggered three-second voice calibration flow. Mixing remains attached to the existing `rvc-playback` single-writer output path. These features are under PR #72 review and are not part of the published v0.7.0 release.


- **开源协议**：App 源码以 **GPL-3.0** 开源（见 [`LICENSE`](LICENSE)）；第三方组件许可详见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)。
- **项目红线**：
  - 不收录、不传播任何未经授权的音源训练或编译好的模型；
  - 不修改系统分区 / 内核 / Boot，不内置任何第三方音乐或社交平台账号登录；
  - 不为跑分篡改测试条件，不虚标未验证的延迟或性能数据；
  - 请勿用于冒充他人、诈骗等违法用途。
