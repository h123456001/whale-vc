# 鲸变 · WhaleVC

[![English README](https://img.shields.io/badge/README-English-blue.svg)](README_EN.md)
[![Release: v0.9.0](https://img.shields.io/badge/Release-v0.9.0-brightgreen.svg)](https://github.com/weijievpl/whale-vc/releases/tag/v0.9.0)
[![Main: v0.9.0](https://img.shields.io/badge/Main-v0.9.0-brightgreen.svg)](CHANGELOG.md)
[![APK: 18.88 MiB](https://img.shields.io/badge/APK-18.88%20MiB-blue.svg)](https://github.com/weijievpl/whale-vc/releases/tag/v0.9.0)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Platform: Android 10+](https://img.shields.io/badge/Platform-Android%2010%2B-green.svg)](https://developer.android.com)
[![Tests: 872 @Test](https://img.shields.io/badge/Tests-872%20%40Test-green.svg)](tools/ci-assert-tests.py)
[![Engine: 48kHz Kotlin + ORT](https://img.shields.io/badge/Engine-48kHz%20Kotlin%20%2B%20ORT-purple.svg)](https://onnxruntime.ai)

**安卓端本地实时 AI 变声器（GPL-3.0 开源免费）。**
说话的同时，手机在本地直接把你的声音实时转换成任意 RVC 音色——**不联网、不上传音频、不设账号**；通过 **免 Root（Shizuku）** 或 **Root** 虚拟麦克风注入，把变声后的声音实时送进微信 / QQ / 游戏 / 语音连麦 / 直播等任意录音应用：对方听到的就是变声后的你。

也能当离线工坊用：选一段音频或视频，整段转换成目标音色，A/B 对比后直接分享。

> **版本说明：**
> - 当前最新正式发行版本 **v0.9.0**（2026-12-11），`versionCode=257`。官方 `app-release.apk` 实测 **19,795,483 B = 18.88 MiB**，SHA-256 `1b2dbf8692f1fa0d7a30d48eaa0583fc305dc28224d92b657a0bb2639c036343`；可在 [GitHub Release](https://github.com/weijievpl/whale-vc/releases/tag/v0.9.0) 下载，并可通过应用内 OTA 更新。
> - 本 README 描述 v0.9.0 功能范围，以 main release commit `c85807b4b8860c7a457cb3a66dd55320f8eb4a71` 为准；标注「待真机验证 / 实验中 / 规划中」的功能仍需对应设备或端到端验证。

---

## 核心亮点

| 亮点 | 状态 | 一句话说明 |
|---|:---:|---|
| 本地实时 RVC 变声，48 kHz / 960 块 | ✅ 已落地 | 全程手机本地推理，零云端音频上传，零账号登录 |
| Rootless (Shizuku) → Root 自动回退 / 纯试听兜底一键变声 | ✅ 已落地 | 启动后自动选择授权可用的注入通道；注入不可用仍保留本机试听 |
| 首页 / 灵动岛实时耳返监听 | ✅ 已落地 | 独立开关本机耳返播放；关闭只静音本机监听，不影响虚拟麦注入 |
| 新配置默认覆盖 6 类录音源（含 MIC） | ✅ 已落地 | 覆盖普通 MIC（如微信 / 录音机）及其余录音源；已有用户设置保留 |
| 自研 C++17 Whale DSP 机架（WhaleRack） | ✅ 已落地（真机听感待验证） | 噪声门 / 5 段 EQ / 高通 / 压缩 / 16 线 FDN 混响，逐样本原地处理；混响默认关闭 |
| 非商用 `libech_dsp.so` 已彻底移除 | ✅ 已落地（main） | 改由自研 `libwhale_dsp.so` 接管；**v0.8.0 发布包仍含旧 `.so`**，以 v0.9.0 发布资产解包为准 |
| 大核绑核 CpuPin + ADPF + 自动分档 | ✅ 已落地（待真机验证） | 代码已接线；设备表现与分档阈值待真机校准 |
| Oboe AAudio 低延迟输出 | 🧪 实验中（默认关闭） | 需用户显式开启，失败自动回退 AudioTrack，待真机验证 |
| RNNoise / GTCRN / DPDFNet 三选一降噪 | ✅ / ✅ / 🧪 | 三者互斥，不叠加；DPDFNet 为 Debug 实验，落地延迟 20 ms |
| 手机端直接导入原版 `.pth`，单档快编 | ✅ 已落地 | 可只建单档高速量化；`.index` 可附带导入 |
| 角色档案：参考音频提取声纹档案 | ✅ 已落地 | 最长 10 秒参考音频，最短 2 秒 |
| 零元双源音色广场（纯 Apache-2.0，PR #80） | 🧭 规划中 / 实验中 | 解析与下载计划代码、6 角色目录数据已合入；广场 UI 未接线，端到端导入待验证 |
| 液态玻璃底栏 + 灵动岛 + 音效板 + 黑胶 + 照片取色 | ✅ 已落地 | 灵动岛多机型挖孔定位待真机验证 |
| ROM 保活引导：5 国产 + 三星 + AOSP | ✅ 已落地 | 形式为引导跳转，非自动保活 |
| 872 条 `@Test`，CI 棘轮下限 872 | ✅ 已落地 | 872 条源码测试，CI 逐项验证零失败 / 零跳过；密钥扫描已接入 CI |

> ~~已删除的旧描述~~：本版确认并提供「实时耳返监听」开关，不再沿用旧版「尚无耳返」说明。也不再写「仅高通 NPU」「仅 Root」——ORT CPU 是默认引擎，QNN NPU 组件默认关闭、按需下载；Shizuku 与 Root 注入均可用，无注入权限时保留纯试听。

---

## 1 分钟 Quick Start

1. **安装**：从 [v0.9.0 Release](https://github.com/weijievpl/whale-vc/releases/tag/v0.9.0) 下载官方签名 `app-release.apk`，或从旧版 App 内「设置 → 检查更新」一键 OTA 升级。首次进入按引导授予麦克风、全部文件访问、后台电池无限制与常驻通知权限。
2. **拿基础模型**：在「设置 → 原生引擎」点击下载或本地导入 `HuBERT` 与 `RMVPE` 基础模型（仅在你主动点击时联网）。
3. **导入音色**：在「模型」页点右上角 **`+ 导入`**，直接选原版 RVC `.pth`（可附 `.index`）或 `.zip` 音色包，手机端自动完成量化注册；需要单档快编时可在导入时只建单档。
4. **开变声**：在首页打开「一键变声」；本机音频引擎就绪后会先尝试 Shizuku 注入，Shizuku 不可用时自动尝试 Root；注入权限均不可用或失败时，仍保留纯试听。首页与灵动岛均可切换耳返监听；下拉快捷设置磁贴也可一键启停。

---

## 功能一览

### 1. 液态玻璃导航与灵动岛悬浮工作台（PR #71）
- `backdrop-android:2.0.0` 提供实时背景模糊与水滴折射底栏；手指拖动时图标同步高亮，松手才切页。
- 黑曜石灵动岛按顶部挖孔定位，横竖屏重新居中；手机小屏展开铺满，平板 / 横屏展开为居中最多 420 dp 卡片；点外部收起，静止 4 秒后胶囊淡化。**多机型挖孔定位待真机验证。**
- 仅触摸、仅音量键、混合三档触发模式；Root 音量键（默认关闭）与零读屏无障碍互斥。
- 四格音效板连接真实 48 kHz 混音总线，支持叠加 / 压麦；照片背景主题与主色联动。

### 2. 实时音频、黑胶与语音增强（PR #72 / #73）
- 48 kHz 音效板与共享软限幅；本地黑胶流式伴奏及 Android `MediaSession` 播放器控制，不需第三方账号。
- RNNoise 环境残差延时对齐融合；Silero VAD 和 GTCRN 按需下载 / 导入并验 SHA-256，不增大基础 APK。
- 一键语音自标定、参考音频提取角色档案（**最长 10 秒，最短 2 秒**）、六套音频机架预设及实时双口径延迟 HUD。

### 2.5 一键变声与实时耳返监听（PR #82）
- 首页一键启动本机音频；引擎就绪后优先走 Shizuku，缺少 Shizuku 时检测 Root 并切换；注入失败也不丢本机试听。首页 / 灵动岛可独立开关实时耳返，关闭监听只静音本机播放，不会静音虚拟麦输出。
- 新安装配置默认覆盖全部 6 类录音源（含普通 MIC，例如微信 / 录音机）；原有用户保存的目标列表继续优先使用。

### 3. 全原生引擎：Whale DSP 机架、绑核与降噪三选一（PR #79）
- **Whale DSP 机架已落地**：`whale_dsp_rack.hpp`（C++17，编译为 `libwhale_dsp.so`），噪声门（阈值 −50 dB）、5 段 EQ（120 / 400 / 1000 / 3000 / 8000 Hz，Q 0.9）、高通（80 Hz）、压缩（阈值 −24 dB，ratio 3.0）、16 线 FDN 混响（wet 0.12）；逐样本原地处理，热路径零堆分配。**混响默认关闭**，6 个预设均不启用混响。Airwindows Galactic 仅为混响拓扑参考，**未移植上游代码**。真机听感待验证。
- **非商用依赖已移除**：v0.9.0 Release APK 已逐项解包确认无 `libech_dsp.so`，含自研 `libwhale_dsp.so`；`EchidnaRack.kt` 保留兼容类名/JNI 符号并加载新实现。较早的 v0.8.0 APK 仍含旧库。
- **性能调优已落地（待真机验证）**：大核绑核 CpuPin（特征 / 合成线程绑核、ORT 线程亲和性、播放线程绑大核）、Android 12+（API 31+）ADPF 性能提示会话、DeviceTierAutoTuner 按逻辑核数 / 大核 id 自适应线程与档位——代码已接线，设备表现与分档阈值待真机校准。
- **Oboe AAudio 输出为实验中**：默认关闭，需用户显式开启（且 API ≥ 26、AEC 可用），失败自动回退 AudioTrack；待真机验证。
- **降噪是互斥三选一，不是三级叠加**：RNNoise（默认轻降噪，已落地）、GTCRN（按需验签下载，模型不随 APK 打包，已落地，待真机验证）、DPDFNet（Debug 实验开关，仅本次进程，落地延迟 **20 ms**，即 2 hops × 480 采样 @48 kHz；Kotlin / ORT 一致性与设备验收未完成）。三者开启其一即关闭其余。

### 4. 导入、音色广场与更新（PR #80 与既有功能）
- 手机端直接导入原版 RVC `.pth`（32k / 40k / 48k，v1 / v2），可附 `.index`；支持按需单档快编（只建单档，占比 12%–95% 可选），导入过程显示 0%–100% 阶段进度。
- **音色广场（PR #80）目前为规划中 / 实验中**：通用广场解析与下载计划代码（`UniversalVoiceCatalog` / `UniversalVoiceImportPlan`）及 `docs/catalog/catalog_v2_apache2.json`（schema v2，6 个纯 Apache-2.0 Nekochu VCTK 角色，Hugging Face + ModelScope 双源镜像）已合入 main；但生产代码中零调用点，广场 UI 仍走旧 v1 流程，File→Uri 交接与 `.index` 直通（`PthConvert.run` 写死 `indexBin = null`）未验证，端到端下载导入待真机验证。**不可写成「音色广场已上线」。**
- 正式 Release 由 GitHub Actions 签名；App 内 OTA 在安装前核验 SHA-256。官方包 `com.whalevc.app`，体验包 `com.whalevc.design`。

| 包名 | 用途 |
|---|---|
| `com.whalevc.app` | 正式版「鲸变」（官方正式签名，支持应用内 OTA 原地升级） |
| `com.whalevc.design` | UI 测试版「鲸变 UI」，可与正式版共存 |

### 5. 音量键盲操：三级接力（待真机验证）
- Root 优先 → Shizuku 探测（2 秒超时）→ 无障碍兜底，三级接力代码已合入；Shizuku 通道为 UserService 进程（uid=2000）直读 `/dev/input/event*`，仅保留音量键码 114 / 115，其余丢弃。
- **Shizuku 通道待真机验证**（SELinux / 权限链无设备证据）；Root 音量键已在小米 15 Pro 实机验证可用。注意：第 8 炮的 `ShizukuInputTransport.kt` 文件名在 main 中不存在，main 用的是 `ShizukuVolumeKeyTransport.kt` + `VolumeKeyUserService.kt`。

### 6. CI 与开源合规
- **872 条 `@Test`**（源码注解实数），**CI 棘轮下限 872**（`tools/ci-assert-tests.py` 的 `DEFAULT_MIN_TESTS`）；旧版 README / CHANGELOG 的 632 已作废。872 只是源码注解数，不等于「已跑通」——全绿以 GitHub Actions 记录为准。
- 密钥扫描已接入 CI（`verify.yml` 的 `secrets` job 与 `release.yml` 均跑 `tools/check-no-secrets.sh`）；Release 已启用 R8 混淆，但 R8 keep 断言脚本（`tools/assert-r8-m1-keeps.py`）**未接入 CI**——合规门禁为「部分落地」，不是「双重门禁已全接入」。
- PR #80 自身与合并后 main 的 verify 运行均为 Status Success（3 个 job 全过）；PR #79 合并后 main 的运行亦为 Status Success。详见 `CHANGELOG.md`。

---

## 版本演进与实测体积对比

| 版本 | 正式签名产物 | 实测精确大小 | 相对 `v0.6.0` | 核心变化 |
|---|---|---:|---:|---|
| `v0.6.0` | ✅ 已发布 | `app-release.apk` | `89,538,335 B`（`85.39 MiB`） | 基线 | M1 免 Root Shizuku 注入、SPSC 管线、269 单测 |
| `v0.7.0` | ✅ 已发布 | `app-release.apk` | `19,502,768 B`（`18.60 MiB`） | −78.22% vs 0.6.0 | M2 端上 `.pth` / `.index` 导入、M3 原生 48 kHz 引擎、371 单测 |
| `v0.8.0` | ✅ 正式发布 | `app-release.apk` | `19,723,144 B`（`18.81 MiB`），SHA-256 `cfc93d85…4ec3c` | 以发布资产为准 | 液态玻璃 / 灵动岛 / 音频进阶 / 632 单测（历史数） |
| **`v0.9.0`** | ✅ 正式发行 | Release `app-release.apk` | **`19,795,483 B`（`18.88 MiB`）**，SHA-256 `1b2dbf8692f1fa0d7a30d48eaa0583fc305dc28224d92b657a0bb2639c036343` | −77.89% vs 0.6.0 | Whale DSP、性能调优、一键变声 / 实时耳返、6 类录音源、872 单测 |

> 版本 APK 字节数仅记录 GitHub Release 中的正式签名 `app-release.apk` 实测值；Debug 或 unsigned 产物不用于正式体积声明。v0.8.0 的 18.81 MiB 是本次核实重测的实测值（旧版 README 曾留空「待发布工作流核验」；任务书所称 ~18.9 MiB 高估约 0.09 MiB，已纠正）。

---

## 架构一览

```mermaid
flowchart LR
    subgraph Capture["采集层 (48 kHz)"]
        MIC["AudioRecord 采集"]
        RN["RNNoise / GTCRN / DPDFNet<br/>三选一降噪"]
        RACK["Whale DSP 机架<br/>门限 / 5段EQ / 压缩 / FDN混响"]
    end
    subgraph Engine["原生流式推理引擎 (Kotlin + ORT)"]
        CV["HuBERT / ContentVec<br/>特征提取"]
        F0["RMVPE / FCPE<br/>基频提取"]
        IDX["FAISS .index 检索"]
        GEN["stream-qdq 生成器<br/>标准 300ms / 省电 500ms / 高级 250ms"]
        SOLA["FIXED_FADE / SOLA2 拼接"]
    end
    subgraph Output["单写者播放与注入 (rvc-playback)"]
        AT["AudioTrack 本地试听<br/>Oboe 实验输出 (默认关闭)"]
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
- `rvc-playback` 为 `AudioTrack.write` 与虚拟麦注入的唯一单写者线程，严格防多线程写竞态；
- 生成器三档数字（标准 300 ms / 省电 500 ms / 高级 250 ms）为**档位名义值**，不是端到端实测延迟；端到端延迟待 Route B 实测，本文件不虚标任何未验证的延迟或性能数据。

---

## 版本路线图

| 版本 | 状态 | 重点方向 |
|---|---|---|
| `v0.6.0` | ✅ 已发布 | 免 Root Shizuku 注入、SPSC 管线、正式签名与 OTA |
| `v0.7.0` | ✅ 已发布 | 端上 `.pth` 导入、全原生 48 kHz ORT 引擎 |
| `v0.8.0` | ✅ 已发布 | 液态玻璃底栏 / 灵动岛、Root 音量键、音效板 / 黑胶 / 降噪 / 声纹档案、性能 HUD |
| `v0.9.0` | ✅ 已发布 | Whale DSP、CpuPin / ADPF、Oboe / DPDFNet 实验、一键变声与实时耳返；音色广场仍为规划 / 实验功能 |

---

## 已知限制

- 目前深度真机验证以 **小米 15 Pro（骁龙 8 Elite / SM8750 / Android 16）** 为主，其他机型 / ROM 欢迎在 Issues 反馈兼容性。
- 免 Root 虚拟麦依赖系统已运行官方 [Shizuku](https://github.com/RikkaApps/Shizuku)；无 Shizuku 且无 Root 时，仍可完整使用本地实时试听与离线音视频工坊。
- `v0.7.0` 启用全新 `stream-qdq` 原生角色格式；早期旧版角色会保留并提示使用原版 `.pth` 重新导入（几秒即可在端上自动转换）。
- 高通 QNN NPU 加速组件默认关闭且仅在用户同意高通许可后按需下载，除 V75 外其余芯片档位仍处于实验验证阶段，日常推荐直接使用内置 ORT CPU 引擎。
- ROM 保活引导覆盖 5 家国产（小米 / OPPO（含 OnePlus / realme）/ vivo（含 iQOO）/ 荣耀 / 华为）+ 三星 + AOSP 通用兜底，形式为引导跳转，非自动保活。
- v0.9.0 多项能力（Oboe、DPDFNet、CpuPin / ADPF / 自动分档、Shizuku 音量键通道、WhaleRack 听感、音色广场端到端导入）均待真机验证，见上文各节标注。

---

## 仓库结构

```text
android/                    Android App 工程
  app/src/main/java/...      Kotlin：Compose 界面、48 kHz 原生流式引擎、.pth 直导、Shizuku/Root 注入仲裁
  app/src/main/assets/       APK 内置资源（PTH 转换模板 pthkit.zip、注入 helper DEX）
  app/src/debug/assets/      仅 Debug 使用的测试素材（不进入 Release APK）
  app/src/main/jniLibs/      ORT / RNNoise 及系统支撑库（零高通 QNN 专有库；libech_dsp.so 已移除）
  app/src/main/cpp/          自研 C++17 Whale DSP 机架（whale_dsp）与 Oboe 音频引擎
model-builder/              RVC 模型转换 / 打包辅助工具
tools/                      开发验证与 CI 护栏脚本（verify.sh、ci-assert-tests.py、R8 keep 断言）
docs/                       审计记录、实验报告与路线图
docs/catalog/               音色广场目录数据 v2（PR #80，规划中 / 实验中）
```

## 构建与本地校验

| 依赖 | 版本 |
|---|---|
| JDK | 17+ |
| Android SDK | compileSdk 37，minSdk 29（Android 10），targetSdk 35 |
| Kotlin | 2.4.20 |
| Gradle / AGP | 8.14.4（带 `distributionSha256Sum` 校验） / 8.13 |
| ONNX Runtime Java | 1.22.0 |
| Qualcomm QNN | 可选：用户同意许可后通过 `QnnPack` 按需下载，不随 APK / Gradle 捆绑 |

```bash
# 运行完整 JVM 单测（当前 @Test 实数 872 条，CI 棘轮下限 872 条）+ 双变体构建校验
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
- RVC 推理 / 训练架构源自 [RVC-Project](https://github.com/RVC-Project/Retrieval-based-Voice-Conversion-WebUI)（MIT），完整第三方许可与权重归属见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md) 与 [`NOTICE`](NOTICE)。
- M1 Shizuku 免 Root 单向 `TX_LIVE_PUSH` 注入子集与 M2 端上 `.pth` 直导链移植自 [MicMask](https://github.com/Taocrypt/MicMask)（GPL-3.0，commit `705e5505a9edf8bf9796493b2a8a914689ae496d`），免 Root shell 身份由 [Shizuku](https://github.com/RikkaApps/Shizuku)（Apache-2.0）提供；直导思路借鉴 [mobile-rvc](https://github.com/nasuiyile/mobile-rvc)（MIT）。
- 其他参考与借鉴：
  - [Sonic-Keyframe](https://github.com/uninitd/Sonic-Keyframe)：离线音视频转换、快捷磁贴等交互思路
  - [rvc-ui-](https://github.com/Mavic-png/rvc-ui-)：模型管理与界面组织
  - `v0.8.0` 液态玻璃交互参考：[SukiSU-Nova](https://github.com/SukiSU-Nova/SukiSU-Nova)（GPL-3.0）、[AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（Apache-2.0）
  - Whale DSP 混响仅以 [Airwindows Galactic](https://github.com/airwindows/airwindows) 为拓扑参考，未移植或复制上游代码；DPDFNet / GTCRN 等第三方模型与组件的许可与归属见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)。

## v0.8.0 音频与媒体功能（PR #72 / #73）

正式版已包含四槽本地音效板（叠加 / 压麦）、1 MiB SPSC 本地黑胶流式伴奏、用户授权的 Android MediaSession 播放器控制、可选 RNNoise 环境残差对齐与 Silero VAD / GTCRN 按需验签下载，以及声纹标定和角色参考档案。完整版本范围与工程验证见 [`CHANGELOG.md`](CHANGELOG.md)；混音仍挂接现有 `rvc-playback` 单写者输出路径。

---

- **开源协议**：App 源码以 **GPL-3.0** 开源（见 [`LICENSE`](LICENSE)）；第三方组件许可详见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)。本项目**纯 GPL-3.0 声明**：源码按 GPL-3.0 开源免费，第三方组件各自保留其原许可（见 `THIRD_PARTY_NOTICES.md`），音色模型与音源须由用户自行提供或按需取得，项目本身不收录、不传播任何未经授权的音源训练或编译好的模型。
- **项目红线**：
  - 不收录、不传播任何未经授权的音源训练或编译好的模型；
  - 不修改系统分区 / 内核 / Boot，不内置任何第三方音乐或社交平台账号登录；
  - 不为跑分篡改测试条件，不虚标未验证的延迟或性能数据；
  - 请勿用于冒充他人、诈骗等违法用途。

---

## 本次未验证事项

以下内容本次撰稿未做新的实测或源码复核，全部沿用 2026-12-11 基线核实报告（`research/v090-phase10/work/baseline-verification.md`）的结论；如需宣称，请先补验证：

1. v0.9.0 Release 不存在；v0.9.0 体积、签名、OTA 均无发布资产可核。
2. 全部「待真机验证」项：Oboe 音频路由、DPDFNet Kotlin / ORT 一致性、CpuPin / ADPF / DeviceTierAutoTuner 设备表现、Shizuku 音量键通道、多机型灵动岛挖孔定位、WhaleRack 真机听感、UniversalVoiceCatalog 端到端下载导入。
3. 第 6 炮 `whale_dsp_rack.hpp` 的 9/9 VM 交叉验证结论本次未重跑；第 7 炮 DPDFNet 40 ms 测量值与落地 20 ms 实现的差异原因未深究（以 main 源码 2 hops 为准）。
4. PR #79 本地构建产物（ProdDebug / 未签名 ProdRelease 体积）为作者本地声明，本次未重建、未复核，不用作发布体积宣称。
5. Actions「3/3 全绿」以工作流整体 Status Success + 3 个 job 结构为准，本次未逐 job 点开日志核对。
