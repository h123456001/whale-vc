# WhaleVC v0.9.0 交付与预检报告

- 更新时间：2026-12-11（PR #79 创建后、补充只读审查）
- 仓库：`E:/WhaleVC/repo`；Gradle 根：`E:/WhaleVC/repo/android`
- 分支：`feat/v090-native-dsp-cpupin-oboe-dpdfnet`
- 基线 HEAD / `origin/main`：`c42604d287da4453b7f496c7ad11a2c73832f5f1`
- 实现提交：`7d18c16f36a9fab82b49bc9e47856948fcc3ab75`（`交付v0.9.0原生音频能力`）。
- PR：[#79](https://github.com/weijievpl/whale-vc/pull/79)，base `main`，head repo `h123456001/whale-vc`；当前保持 OPEN、未合并。
- GitHub Actions：[#48679072127](https://github.com/weijievpl/whale-vc/actions/runs/48679072127)，`action_required`、0 jobs；尚无 Linux CI 结果，需要上游有权限者批准后才能验证。

## 已核验结果

### 单测和门禁

- `python tools/ci-assert-tests.py`：JUnit XML `tests=818 failures=0 errors=0 skipped=0`（90 个文件）；源码 `@Test=818`；下限 818；通过。
- `python tools/test-ci-assert-tests.py`：15/15；`sh tools/test-verify-args.sh`：5/5。
- E 盘 venv：`tools/sola_ab.py --self-test` 通过；`tools/test_sola_ab.py` 10 项通过；`tools/test_latency_probe.py` 8 项通过。
- 覆盖 DPDF FFT/窗口、stream framer、资产校验、CPU topology/tuner、ADPF 策略、Oboe fallback policy、DSP JSON 等纯 JVM 场景；不代表 Android 真机音频和 Kotlin ORT 模型验收。`git diff --check` 与 `git diff --cached --check` 通过。

### Debug/Release 构建

`:app:testProdDebugUnitTest :app:assembleProdDebug :app:assembleProdRelease :app:assembleDesignDebug` 均成功（5m14s，141 tasks：80 executed、61 up-to-date）。`sh tools/verify.sh` 成功（19s，86 tasks：2 executed、84 up-to-date）。Release APK 是未签名产物；构建仍有 AGP/compileSdk 37、manifest `extractNativeLibs` 与 Kotlin/R8 metadata warnings，未阻止构建。

APK 已在最新成功构建后重新校验；以下尺寸和 SHA-256 对应当前候选产物。

- ProdDebug APK：`E:/WhaleVC/repo/android/app/build/outputs/apk/prod/debug/app-prod-debug.apk`
  - 57,818,144 bytes
  - SHA-256 `0d2ed1dd5439aba6fe3b4b8176c827bde872bb25528cfc6e0a3dea9e886a0d57`
- Unsigned ProdRelease APK：`E:/WhaleVC/repo/android/app/build/outputs/apk/prod/release/app-prod-release-unsigned.apk`
  - 19,815,687 bytes（18.8977 MiB，约 18.90 MiB）
  - SHA-256 `0d3b58cdac59e75129525118f19752cb0b06de829d7bcee89965a0034059a516`
- DesignDebug APK：57,909,552 bytes；SHA-256 `99f29ff6c24cdb880f620cde919d429e824b9bad348d2a7125ccb3174e405723`

ProdRelease 已逐项解包核验：共 23 个 native `.so`，全部位于 `lib/arm64-v8a/`；无 `libech_dsp.so`，无 `.onnx` 模型（DPDFNet 不打进 APK）。以下为 ProdRelease 的完整 arm64 `.so` 清单及解压字节数：

```text
lib/arm64-v8a/libandroidx.graphics.path.so 10096
lib/arm64-v8a/libbase.so 251280
lib/arm64-v8a/libc++.so 712784
lib/arm64-v8a/libc++_shared.so 1423696
lib/arm64-v8a/libcgrouprc.so 15608
lib/arm64-v8a/libcutils.so 69880
lib/arm64-v8a/libdl_android.so 10024
lib/arm64-v8a/libdmabufheap.so 87504
lib/arm64-v8a/libhardware.so 10848
lib/arm64-v8a/libhidlbase.so 711216
lib/arm64-v8a/libhidltransport.so 10512
lib/arm64-v8a/libhwbinder.so 10512
lib/arm64-v8a/liblog.so 62280
lib/arm64-v8a/liboboe.so 296080
lib/arm64-v8a/liboboe_audio_engine.so 17024
lib/arm64-v8a/libonnxruntime.so 18120344
lib/arm64-v8a/libonnxruntime4j_jni.so 75648
lib/arm64-v8a/libprocessgroup.so 343200
lib/arm64-v8a/librnnoise.so 5592472
lib/arm64-v8a/libutils.so 116872
lib/arm64-v8a/libvndksupport.so 10872
lib/arm64-v8a/libwhale_dsp.so 42136
lib/arm64-v8a/log_bridge.so 5000
```

### 代码与范围

- 更新 `.github/workflows/{verify,release}.yml`、第三方声明与测试门槛至 818；移除非商用 `libech_dsp.so` 和 Echidna JNI/native 源文件。Whale DSP 是自实现链路，不宣称复制 Galactic 完整拓扑。
- 修正 Windows 路径符号链接逃逸与小模型 mmap 文件占用问题；818 项测试/断言门禁通过。
- 受保护的 12 个 UI 文件本次改动为零；实现提交为 `7d18c16f36a9fab82b49bc9e47856948fcc3ab75`。

## 仍未完成 / 不可夸大的边界

1. **Oboe 已接入实验播放路径，但尚无真机验证。** `E:/WhaleVC/repo/android/app/src/main/java/com/rvc/app/AppAudioPreview.kt:665-700,1017-1045` 在默认关闭偏好下启动 output-only Oboe，继续保留 `AudioRecord` 输入；常规启动失败或运行中写入不完整时尝试回退到 `AudioTrack`。首次播放检查前 Oboe 已停止的缺口见后文预检。本地 Debug/Release 构建和 APK 已验证 native link/库存在；路由、AEC、设备兼容性及长期运行仍待真机验收。
2. **DPDFNet 已完成官方 Python 流式参考 smoke，Kotlin/ORT parity 和设备验收未完成。** 模型 `E:/WhaleVC/repo/.tmp/dpdfnet2_48khz_hr.onnx` 为 10,596,848 bytes，SHA-256 `0b399f8a58dc4d70d8cd97541f5c39869406145193b957d00a03b66070944928`。本地 `dpdfnet/stream.py` 使用 `dpdfnet2_48khz_hr` profile，12×480 输入得到输出长度 `[0,480,…,480]`，flush 480，总输入/输出均 5760，输出 finite/nonzero；load 234.744 ms，单帧 p50 3.574 ms、p95 24.800 ms、max 50.076 ms。此项是 Python 官方 stream 参考，不是 Kotlin ORT parity 或手机运行。官方 stream 说明采用 causal `center=False`，与 offline `audio.py` 的 `center=True,pad_mode=reflect` 不 bit-identical；仅用 offline metadata 推断实时 framing 错误并无依据。`DpdfDenoiser.kt` 当前 latency 为 2 hops / 960 samples（20 ms），原始需求指定 4 hops / 1920 samples（40 ms）；差异留给技术大脑预检，不宣称满足 40 ms 数值要求。
3. **自动档位策略已首启接线，但没有设备侧采样验证。** 首次初始化根据性能核数、总 RAM 和静默算术基线映射到既有 `advanced/standard/power_save`；已有有效档位优先保留，手动更改写回偏好。推荐性能/静音阈值仍需目标设备数据校准。
4. **PR 已创建但 Linux CI 尚未运行。** PR #79 保持 OPEN；对应 Actions run 标记 `action_required` 且 `jobs=0`。当前认证账号对上游仓库只有 READ 权限；不能把该 run 记为通过。上游获授权者批准/启用后，才可完成 Linux CI 验证。
5. 本地 APK 是本机构建工件，不代表已安装到手机或通过真实设备回归；当前无设备运行时证据。

## 提交后只读预检发现（未据此改代码）

- **P1 待修/待技术大脑确认：ORT CPU affinity 编号基准。** `E:/WhaleVC/repo/android/app/src/main/java/com/rvc/app/nativeengine/CpuPin.kt:19-24` 将 sysfs 零基 CPU ID 原样序列化；`E:/WhaleVC/repo/android/app/src/main/java/com/rvc/app/nativeengine/NativeRvcEngine.kt:371-373` 把结果传给 ORT。当前随包的 `E:/WhaleVC/repo/android/app/src/main/jniLibs/arm64-v8a/libonnxruntime.so` 含字符串 `Processor id must start from 1: `。若运行时选择了 CPU0，ORT session 有初始化失败风险。审查建议只在 ORT 字符串边界转换编号，Linux `sched_setaffinity` 仍保持零基；未在 Android 设备复现。
- **P1（Oboe 实验路径）首次状态已停止时回退未启动 AudioTrack。** `E:/WhaleVC/repo/android/app/src/main/java/com/rvc/app/AppAudioPreview.kt:700,1017,1044-1045`：仅 `oboeBridge == null` 时启动 `track.play()`；若 bridge 在播放线程首次检查前已停止，线程直接写未播放的 AudioTrack。Oboe 默认关闭，未做真机复现。
- **Oboe 实验路径的自激降音量未覆盖 Oboe 输出。** 采集检测在 `E:/WhaleVC/repo/android/app/src/main/java/com/rvc/app/AppAudioPreview.kt:943-947` 只调用 `track.setVolume(0.25f)`，而 Oboe 写入走 `:1025-1027`。该风险仅在启用实验输出时适用。
- **DPDF 只读审查：**官方实时参考 `E:/WhaleVC/repo/.tmp/dpdf-pkg/dpdfnet/stream.py:19-27` 明确 causal `center=False`，并说明与 offline `center=True` 不 bit-identical；本轮审查未确认阻塞级窗口/hop/FFT问题。`E:/WhaleVC/repo/android/app/src/main/java/com/rvc/app/AudioMixBus.kt:67` 暴露 `flushDpdf`，源码检索未找到调用点；采集关闭路径 reset，不代表已验证 Kotlin/ORT parity。先保留为实验边界，不据 metadata 单独改 framing。
- 以上为静态审查结果，不是 GitHub Actions 或设备运行结果；报告列出的风险未在本次更新中修复。

## 本次变更范围

- 原生/CI：`.github/workflows/{release,verify}.yml`、`THIRD_PARTY_NOTICES.md`、`android/app/build.gradle.kts`、`android/app/src/main/cpp/{CMakeLists.txt,cpu_pin.cpp,oboe_audio_engine.cpp,whale_dsp_jni.cpp,whale_dsp_rack.hpp}`、`tools/ci-assert-tests.py`、`tools/test-verify-args.sh`；移除 Echidna JNI/头文件及 `jniLibs/arm64-v8a/libech_dsp.so`。
- Kotlin：`AppAudioPreview.kt`、`ArchivePathSafety.kt`、`AudioMixBus.kt`、`DebugScreen.kt`、`EchidnaRack.kt`、`RvcViewModel.kt`、`nativeengine/NativeModelStore.kt`、`NativeRvcEngine.kt`、`pthimport/ModelCheck.kt`；新增 Oboe、CPU/ADPF、DPDFNet streaming/assets/policy 实现。
- 新增 JVM 测试覆盖 Oboe policy、CPU topology/tuner、ADPF、DPDF assets/FFT/framer/latency、DSP JSON 等；总测试门槛升到 818。

## 下一阶段验收清单

1. 由上游有权限者批准 PR #79 的 workflow，取得真实 Linux CI 结果；当前 `action_required` 不是通过。
2. 技术大脑逐行裁决上述 ORT affinity 与 Oboe 首次断流回退风险；仅在结论确认并获准后再以 TDD 修复。
3. Kotlin DPDF ORT parity、真机 Oboe/音频路由、模型实时表现与性能核数阈值仍待可用设备验证。

## 结论

本地候选已通过 818/818 测试门禁及 ProdDebug、ProdRelease、DesignDebug 构建；ProdRelease 为 19,815,687 bytes，含 23 个 arm64 `.so`，无 `libech_dsp.so`/`.onnx`。Oboe bare `-loboe` 链接问题已通过 Prefab 导入目标修正并经本地 native build 证实。PR #79 已 OPEN；GitHub Actions 尚因 `action_required` 未执行。技术大脑裁决、真机验证和 Kotlin DPDF parity 仍待完成。
