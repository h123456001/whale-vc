# WhaleVC v0.9.0 交付与预检报告

- 更新时间：2026-12-11（本地交付候选；PR 创建前快照）
- 仓库：`E:/WhaleVC/repo`；Gradle 根：`E:/WhaleVC/repo/android`
- 分支：`feat/v090-native-dsp-cpupin-oboe-dpdfnet`
- 基线 HEAD / `origin/main`：`c42604d287da4453b7f496c7ad11a2c73832f5f1`
- 状态：本地验证通过，尚未提交/推送；PR #76 已合并，需为当前分支创建新 PR。GitHub API 确认 `main` 当前仍是上述 SHA、远端尚无此 feature 分支。Actions 尚未运行。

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
lib/arm64-v8a/libwhale_dsp.so 57344 (Release 42136)
lib/arm64-v8a/log_bridge.so 5000
```

### 代码与范围

- 更新 `.github/workflows/{verify,release}.yml`、第三方声明与测试门槛至 818；移除非商用 `libech_dsp.so` 和 Echidna JNI/native 源文件。Whale DSP 是自实现链路，不宣称复制 Galactic 完整拓扑。
- 修正 Windows 路径符号链接逃逸与小模型 mmap 文件占用问题；818 项测试/断言门禁通过。
- 受保护的 12 个 UI 文件未改；本地工作树变更仍待提交。

## 仍未完成 / 不可夸大的边界

1. **Oboe 已接入实验播放路径，但尚无真机验证。** `E:/WhaleVC/repo/android/app/src/main/java/com/rvc/app/AppAudioPreview.kt:665-700,1017-1045` 在默认关闭偏好下启动 output-only Oboe，继续保留 `AudioRecord` 输入；启动失败或写入不完整时回退到 `AudioTrack`。本地 Debug/Release 构建和 APK 已验证 native link/库存在；路由、AEC、设备兼容性及长期运行仍待真机验收。
2. **DPDFNet 已完成官方 Python 流式参考 smoke，Kotlin/ORT parity 和设备验收未完成。** 模型 `E:/WhaleVC/repo/.tmp/dpdfnet2_48khz_hr.onnx` 为 10,596,848 bytes，SHA-256 `0b399f8a58dc4d70d8cd97541f5c39869406145193b957d00a03b66070944928`。本地 `dpdfnet/stream.py` 使用 `dpdfnet2_48khz_hr` profile，12×480 输入得到输出长度 `[0,480,…,480]`，flush 480，总输入/输出均 5760，输出 finite/nonzero；load 234.744 ms，单帧 p50 3.574 ms、p95 24.800 ms、max 50.076 ms。此项是 Python 官方 stream 参考，不是 Kotlin ORT parity 或手机运行。官方 stream 说明采用 causal `center=False`，与 offline `audio.py` 的 `center=True,pad_mode=reflect` 不 bit-identical；仅用 offline metadata 推断实时 framing 错误并无依据。`DpdfDenoiser.kt` 当前 latency 为 2 hops / 960 samples（20 ms），原始需求指定 4 hops / 1920 samples（40 ms）；差异留给技术大脑预检，不宣称满足 40 ms 数值要求。
3. **自动档位策略已首启接线，但没有设备侧采样验证。** 首次初始化根据性能核数、总 RAM 和静默算术基线映射到既有 `advanced/standard/power_save`；已有有效档位优先保留，手动更改写回偏好。推荐性能/静音阈值仍需目标设备数据校准。
4. **PR/Actions 尚未创建。** GitHub API 已确认当前 `main` 为 `c42604d287da4453b7f496c7ad11a2c73832f5f1`，且远端尚无本 feature ref；本地 SHA 与 main 相同，现准备提交/推送后新建 OPEN PR。PR workflow 尚无 run，Linux CI 是下一个验证点。
5. 本地 APK 是本机构建工件，不代表已安装到手机或通过真实设备回归；当前无设备运行时证据。

## 本次变更范围

- 原生/CI：`.github/workflows/{release,verify}.yml`、`THIRD_PARTY_NOTICES.md`、`android/app/build.gradle.kts`、`android/app/src/main/cpp/{CMakeLists.txt,cpu_pin.cpp,oboe_audio_engine.cpp,whale_dsp_jni.cpp,whale_dsp_rack.hpp}`、`tools/ci-assert-tests.py`、`tools/test-verify-args.sh`；移除 Echidna JNI/头文件及 `jniLibs/arm64-v8a/libech_dsp.so`。
- Kotlin：`AppAudioPreview.kt`、`ArchivePathSafety.kt`、`AudioMixBus.kt`、`DebugScreen.kt`、`EchidnaRack.kt`、`RvcViewModel.kt`、`nativeengine/NativeModelStore.kt`、`NativeRvcEngine.kt`、`pthimport/ModelCheck.kt`；新增 Oboe、CPU/ADPF、DPDFNet streaming/assets/policy 实现。
- 新增 JVM 测试覆盖 Oboe policy、CPU topology/tuner、ADPF、DPDF assets/FFT/framer/latency、DSP JSON 等；总测试门槛升到 818。

## 下一阶段验收清单

1. 在检查最终 diff、敏感信息与受保护路径后，以简短中文提交并通过 scoped HTTPS transport 推送当前分支。
2. 创建一个新的 OPEN PR（不合并），读回 PR URL/state/head SHA，确认 head 与本地提交一致。
3. 跟踪 GitHub Linux `verify` workflow；三项 job 全绿前，不宣称 CI 已通过。当前 CMake/Prefab 本地配置已修正 `-loboe` 根因，CI 是最终跨平台验证。
4. Kotlin DPDF ORT parity、真机 Oboe/音频路由、模型实时表现与性能核数阈值仍待可用设备验证。

## 结论

本地候选已通过 818/818 测试门禁及 ProdDebug、ProdRelease、DesignDebug 构建；ProdRelease 为 19,815,687 bytes，含 23 个 arm64 `.so`，无 `libech_dsp.so`/`.onnx`。Oboe bare `-loboe` 链接问题已通过 Prefab 导入目标修正并经本地 native build 证实；GitHub CI、PR 和真机/Kotlin DPDF parity 尚待验证。
