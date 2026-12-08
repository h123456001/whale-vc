# Third-Party Notices

本文件列出 RVC Mobile 分发物中涉及的主要第三方组件与许可。完整许可证原文见 `model-builder/LICENSES/`。

> 本文档由项目维护者整理,不构成法律意见。

## App 代码

| 组件 | 来源 | 许可证 | 版权 |
|---|---|---|---|
| RVC 推理/训练代码 | RVC-Project/Retrieval-based-Voice-Conversion-WebUI | MIT | Copyright (c) 2023 liujing04, 源文雨, Ftps |
| RVC Mobile 自有代码 | 本项目 | GPL-3.0 | RVC Mobile 作者 |

## 共享件(shared.zip)

| 组件 | 来源 | 许可证 | 版权 |
|---|---|---|---|
| models/hubert_mix_def_t4800.bin | RVC-Project / fairseq HuBERT | MIT | Copyright (c) 2023 liujing04, 源文雨, Ftps; fairseq (c) 2019 Facebook |
| models/rmvpe_fp32_64.bin.bin | Dream-High/RMVPE | Apache-2.0 | 见 Apache-2.0.txt |
| models/fcpe_256.bin | CNChTu/FCPE | MIT | Copyright (c) 2023 CN_ChiTu |
| models/df3r_T18_emb.onnx | Rikorose/DeepFilterNet | MIT | Copyright (c) 2021 Hendrik Schröter |
| periphery/* | RVC-Project/Retrieval-based-Voice-Conversion-WebUI | MIT | Copyright (c) 2023 liujing04, 源文雨, Ftps |

## 不随本仓库分发的组件

以下组件**不包含在本仓库/APK/catalog 中**,仅供用户本地自行处理时知悉:

| 组件 | 说明 |
|---|---|
| RVC 预训练底模(G/D) | 来自 lj1995/VoiceConversionWebUI,其 LICENSE 含「仅供研究使用」条款。基于它全量微调的模型被视为衍生作品,不建议再分发/商用 |
| 游戏厂/未授权音源 | 米哈游、NEXON、库洛、鹰角、SHIFT UP 等一律不收录 |
| CC-BY-NC 模型 | 语雀作者那批(CC-BY-NC + 禁二次配布)只允许本地导入 |

## APK 运行依赖

| 组件 | 来源 | 许可证 | 说明 |
|---|---|---|---|
| Miuix(ui / preference / icons) | yukonga/Miuix | Apache-2.0 | HyperOS 风格 Compose 组件库(0.9.3,UI 全部基于它) |
| MicMask 注入链（Shizuku 免 Root 单向 TX_LIVE_PUSH 移植） | Taocrypt/MicMask | GPL-3.0 | `com.rvc.app.inject` 内 WhaleInjectorService / WhaleShellMain / WhaleShellBinderProvider / WhaleInjectorGuard / ShellRouteGate / ShizukuCompatGate / ShortRing；移植自 `705e5505a9edf8bf9796493b2a8a914689ae496d`，各文件头注明来源 |
| Shizuku API / Provider | RikkaApps/Shizuku | Apache-2.0 | `dev.rikka.shizuku:api:13.1.5` 与 `provider:13.1.5`；完整文本见 `model-builder/LICENSES/Apache-2.0.txt` |
| androidx.activity:activity-compose | AndroidX | Apache-2.0 | Compose Activity 集成 |
| androidx.lifecycle:lifecycle-viewmodel-compose | AndroidX | Apache-2.0 | ViewModel + Compose 集成 |
| androidx.navigationevent:navigationevent-compose | AndroidX | Apache-2.0 | Overlay 组件返回事件分发 |
| Compose Multiplatform(org.jetbrains.compose) | JetBrains | Apache-2.0 | Compose 运行时/基础组件(1.11.1) |
| numpy | NumPy 项目 | BSD-3-Clause | Python 运行时数组计算 |
| Chaquopy 运行时 | chaquo/chaquopy | MIT | Python 嵌入运行时 |
| ONNX Runtime | microsoft/onnxruntime | MIT | `libonnxruntime.so` |
| LLVM libc++ | LLVM 项目 | Apache-2.0 + LLVM 例外 | `libc++.so` |
| Android 平台库(AOSP) | Android Open Source Project | Apache-2.0 | libbase / cutils / hardware / hidl / log / utils 等 |
| Qualcomm QNN/HTP 运行时 | Qualcomm | 专有(QTI AI Stack License) | libQnnHtp* / libQnnSystem / assets/hexagon-v69/*(来自 QNN SDK) |
| Qualcomm vendor 依赖 | Qualcomm QNN SDK | 专有(QTI AI Stack License) | libcdsprpc / libqti_dsp / libvmmem(来自 QNN SDK lib/aarch64-android,非设备镜像提取) |
| Kotlin 标准库 | JetBrains | Apache-2.0 | 随 APK |
| libgsv_qnn.so | 本项目 | GPL-3.0 | 自有 QNN 推理封装 |

> **Qualcomm 分发说明**:
> - `libQnnHtp*`、`libQnnSystem`、`assets/hexagon-v69/*` 来自 **QNN SDK**,受 **QTI AI Stack License** 约束。该许可**允许以对象码形式、作为应用的一部分分发/再许可**,但**禁止单独分发**;同时不得反编译/移除版权声明,并需遵守出口管制等条款。
> - **Hexagon SDK(社区版)** 是另一份更严格的协议,明确禁止再分发;本项目分发物中的 hexagon-v69 文件来自 QNN SDK 而非 Hexagon SDK。
> - 本 APK 打包的 `libcdsprpc.so`、`libqti_dsp.so`、`libvmmem.so` 均来自 **QNN SDK**(与 SDK 哈希一致),受 **QTI AI Stack License** 覆盖,允许作为应用一部分分发/再许可。
> - **不打包**从其他设备镜像提取的 vendor 库(如 /vendor/lib64/libcdsprpc.so 等),此类文件再分发许可不明。
> - 完整清单以构建配置为准,若有遗漏以各依赖自带许可证为准。

## 端上原版 .pth + .index 直导（M2）

本功能基于以下开源项目（均为 GPL-3.0 或 MIT，见各文件头部的来源标注）：

- **MicMask**（https://github.com/Taocrypt/MicMask，commit
  `705e5505a9edf8bf9796493b2a8a914689ae496d`，GNU General Public License v3.0）：
  `.pth` 直导链移植自该仓库的 `core/src/main/kotlin/micmask/core/PthImport.kt`、
  `core/src/main/kotlin/micmask/core/MiniZip.kt`、`core/src/main/kotlin/micmask/core/FaissImport.kt`、
  `app/src/main/kotlin/com/taocrypt/micmask/PthConvert.kt`、`PthInstall.kt`、`ModelCheck.kt`，
  目录校验规则移植自 `ModelRepo.kt` 的 `checkText`，转换模板资产取自 `app/src/main/assets/pthkit.zip`。
  上述源码文件无逐文件版权头（仓库级 LICENSE 为 GPL-3.0）；本项目文件头为按仓库级 LICENSE 新写的合规声明。
  M2 的 deliberate 偏离：权重读取改为分块流式处理，最终 QDQ 产物增加 ORT Java 干跑校验。
- **mobile-rvc**（https://github.com/nasuiyile/mobile-rvc，MIT）：总体思路借鉴，未复制源码。
- **RVC**（https://github.com/RVC-Project/Retrieval-based-Voice-Conversion-WebUI，MIT）：模型格式定义方，未复制其源码。
- **ONNX Runtime**（https://github.com/microsoft/onnxruntime，MIT）：复用已内置 QNN Java 绑定及原生库，M2 未新增原生依赖。

第三方 `.pth` / `.index` 模型的著作权与授权归原作者所有；使用前请确认授权（默认提示：“第三方模型，使用前请确认授权”）。
