# WhaleVC v0.9.0 交付与预检报告

- 更新时间：2026-12-11（修复 PR #79 预检反馈并完成本地 clean build）
- 仓库：`E:/WhaleVC/repo`；Gradle 根：`E:/WhaleVC/repo/android`
- 分支：`feat/v090-native-dsp-cpupin-oboe-dpdfnet`
- 最新 upstream/main 基线：`0d24b738f7b1fd14ea5979d75ddfa9854d5e1b98`，已是 HEAD 祖先；合并同步提交 `0e529e604afdafc50fe6399d4019161bf4a0dedf`。
- 本地修复提交：`d8c970e44fde218180675d1b3677f5f6679e4d06`（`修复v090音频回退与DPDF尾部`）。
- PR：[#79](https://github.com/weijievpl/whale-vc/pull/79)，base `main`，head repo `h123456001/whale-vc`；最后核验为 OPEN、未合并。修复提交 `d8c970e44fde218180675d1b3677f5f6679e4d06` 与进度报告后续提交已推送至该 PR 分支。
- Actions run [#48713000128](https://github.com/weijievpl/whale-vc/actions/runs/48713000128) 对应推送 head `259334228f392796be3fafa34cb134676933d6a4`，状态 `action_required`、`jobs=[]`；需要上游批准后才会真实执行。旧 run [#48684298143](https://github.com/weijievpl/whale-vc/actions/runs/48684298143) 的 Linux 构建曾因两个 `lib/arm64-v8a/libc++_shared.so` 输入冲突失败；不是修复后的 CI 结果。

## 已核验结果

### 单测和门禁

- `python tools/ci-assert-tests.py`：JUnit XML `tests=848 failures=0 errors=0 skipped=0`（92 个文件）；源码 `@Test=848`；下限 848；通过。
- `python tools/test-ci-assert-tests.py`：15/15；`sh tools/test-verify-args.sh`：5/5；`sh tools/check-no-secrets.sh` 退出码 0，输出“未发现明显密钥形态”。
- E 盘 venv：`tools/sola_ab.py --self-test` 通过；`tools/test_sola_ab.py` 10 项通过；`tools/test_latency_probe.py` 8 项通过。
- 覆盖 DPDF FFT/窗口、stream framer、资产校验、CPU topology/tuner、ADPF 策略、Oboe fallback policy、DSP JSON 等纯 JVM 场景；不代表 Android 真机音频和 Kotlin ORT 模型验收。`git diff --check` 与 `git diff --cached --check` 通过。

### Debug/Release 构建

- `./gradlew clean :app:testProdDebugUnitTest :app:assembleProdDebug :app:assembleProdRelease --no-daemon --max-workers=2 --stacktrace` 成功（3m29s，107 actionable tasks：105 executed、2 up-to-date）。Release APK 是未签名产物；构建仍有 AGP/compileSdk 37、manifest `extractNativeLibs` 与 Kotlin/R8 metadata warnings，未阻止构建。

APK 已在最新成功构建后重新校验；以下尺寸和 SHA-256 对应当前候选产物。

- ProdDebug APK：`E:/WhaleVC/repo/android/app/build/outputs/apk/prod/debug/app-prod-debug.apk`
  - 54,300,540 bytes
  - SHA-256 `df9a72f5c4368dc347f3c07151e84e08bf25cf8a5b8973ad9aadbbf9c4ed78c1`
- Unsigned ProdRelease APK：`E:/WhaleVC/repo/android/app/build/outputs/apk/prod/release/app-prod-release-unsigned.apk`
  - 19,775,651 bytes（约 18.86 MiB）
  - SHA-256 `a8c0d2849c5d0b8ee309fa898511061d17f205559ed29315f0bd60f557c31e64`

ProdRelease 已逐项解包核验：共 23 个 native `.so`，全部位于 `lib/arm64-v8a/`；无 `libech_dsp.so`，无 `.onnx` 模型（DPDFNet 不打进 APK）。以下为 ProdRelease 的完整 arm64 `.so` 清单及解压字节数：

```text
lib/arm64-v8a/libandroidx.graphics.path.so 10096
lib/arm64-v8a/libbase.so 251280
lib/arm64-v8a/libc++.so 712784
lib/arm64-v8a/libc++_shared.so 1330832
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

- 更新 `.github/workflows/{verify,release}.yml`、第三方声明与测试门槛至 848；移除非商用 `libech_dsp.so`、Echidna JNI/native 源文件及手工重复的 `libc++_shared.so`。Whale DSP 是自实现链路，不宣称复制 Galactic 完整拓扑。
- 修复 ORT affinity 一基编号、Oboe 首启回退和本地监听降音量隔离、DPDF flush 分段排空；删除手工 libc++ 副本解决 AGP native merge 重复输入。
- 受保护的 12 个 UI 文件未在本地修复提交中改动；最新本地提交为 `d8c970e44fde218180675d1b3677f5f6679e4d06`。

## 仍未完成 / 不可夸大的边界

1. **Oboe 仍待真机验证。** `E:/WhaleVC/repo/android/app/src/main/java/com/rvc/app/AppAudioPreview.kt` 已处理播放线程首检时 bridge 停止的 fallback：stop/close 并启动 `AudioTrack.play()`；自激时 0.25 增益应用于本地监听副本，不改虚拟麦输入。路由、AEC、设备兼容性及长期运行仍待真机验收。
2. **DPDFNet 已完成官方 Python 流式参考 smoke，Kotlin/ORT parity 和设备验收未完成。** 模型 `E:/WhaleVC/repo/.tmp/dpdfnet2_48khz_hr.onnx` 为 10,596,848 bytes，SHA-256 `0b399f8a58dc4d70d8cd97541f5c39869406145193b957d00a03b66070944928`。本地 `dpdfnet/stream.py` 使用 `dpdfnet2_48khz_hr` profile，12×480 输入得到输出长度 `[0,480,…,480]`，flush 480，总输入/输出均 5760，输出 finite/nonzero；load 234.744 ms，单帧 p50 3.574 ms、p95 24.800 ms、max 50.076 ms。此项是 Python 官方 stream 参考，不是 Kotlin ORT parity 或手机运行。官方 stream 说明采用 causal `center=False`，与 offline `audio.py` 的 `center=True,pad_mode=reflect` 不 bit-identical；仅用 offline metadata 推断实时 framing 错误并无依据。`DpdfDenoiser.kt` 当前 latency 为 2 hops / 960 samples（20 ms），原始需求指定 4 hops / 1920 samples（40 ms）；差异留给技术大脑预检，不宣称满足 40 ms 数值要求。
3. **自动档位策略已首启接线，但没有设备侧采样验证。** 首次初始化根据性能核数、总 RAM 和静默算术基线映射到既有 `advanced/standard/power_save`；已有有效档位优先保留，手动更改写回偏好。推荐性能/静音阈值仍需目标设备数据校准。
4. **PR 更新已核验，Linux CI 尚未执行。** PR #79 已收到本地修复及报告更新，远端仍 OPEN、未合并；Actions run #48713000128 为 `action_required` 且没有 jobs。旧 libc++ 重复打包问题已修正并 clean build 成功，但仍须新的实际 Linux CI run 验证。
5. 本地 APK 是本机构建工件，不代表已安装到手机或通过真实设备回归；当前无设备运行时证据。

## 预检问题的处理状态

- **ORT affinity 已修复并经单测覆盖。** `E:/WhaleVC/repo/android/app/src/main/java/com/rvc/app/nativeengine/CpuPin.kt` 将 CPU id 在 ORT 配置字符串边界转换为 1-based；native `CPU_SET`/`sched_setaffinity` 仍使用 0-based。尚无目标 Android 设备建 session 运行证据。
- **Oboe 首启 fallback 与自激音量路径已修复并经 policy 单测覆盖。** 本地监听音量只作用于 Oboe 副本，虚拟麦输出保持原样；尚无真机音频验证。
- **Linux CI libc++ 重复输入已修复为单一所有权来源。** 删除 `jniLibs` 中手工 runtime，保留 NDK/CMake 运行库；本机 `clean` 后 ProdDebug/ProdRelease package 成功，仍须新的 GitHub Linux CI run 验证。
- **DPDF 只读审查：**官方实时参考 `E:/WhaleVC/repo/.tmp/dpdf-pkg/dpdfnet/stream.py:19-27` 明确 causal `center=False`，并说明与 offline `center=True` 不 bit-identical；本轮审查未确认阻塞级窗口/hop/FFT问题。`E:/WhaleVC/repo/android/app/src/main/java/com/rvc/app/AudioMixBus.kt:67` 暴露 `flushDpdf`，源码检索未找到调用点；采集关闭路径 reset，不代表已验证 Kotlin/ORT parity。先保留为实验边界，不据 metadata 单独改 framing。
- DPDF streaming 与设备推理的限制仍然存在；以上本地单测和构建不等同于 GitHub Actions 或设备运行结果。

## 本次变更范围

- 原生/CI：`.github/workflows/{release,verify}.yml`、`THIRD_PARTY_NOTICES.md`、`android/app/build.gradle.kts`、`android/app/src/main/cpp/{CMakeLists.txt,cpu_pin.cpp,oboe_audio_engine.cpp,whale_dsp_jni.cpp,whale_dsp_rack.hpp}`、`tools/ci-assert-tests.py`、`tools/test-verify-args.sh`；移除 Echidna JNI/头文件及 `jniLibs/arm64-v8a/libech_dsp.so`。
- Kotlin：`AppAudioPreview.kt`、`ArchivePathSafety.kt`、`AudioMixBus.kt`、`DebugScreen.kt`、`EchidnaRack.kt`、`RvcViewModel.kt`、`nativeengine/NativeModelStore.kt`、`NativeRvcEngine.kt`、`pthimport/ModelCheck.kt`；新增 Oboe、CPU/ADPF、DPDFNet streaming/assets/policy 实现。
- 新增 JVM 测试覆盖 Oboe policy、CPU topology/tuner、ADPF、DPDF assets/FFT/framer/latency、DSP JSON 等；当前总测试门槛 848。

## 下一阶段验收清单

1. 请上游有权限者批准 PR #79 的 workflow，获取真实 Linux Actions 结果；PR 必须保持 OPEN、不合并。
2. Kotlin DPDF ORT parity、真机 Oboe/音频路由、模型实时表现与性能核数阈值仍待可用设备验证。

## 结论

本地修复候选已通过 848/848 测试门禁及 ProdDebug、ProdRelease clean 构建；ProdRelease 为 19,775,651 bytes，含 23 个 arm64 `.so`，无 `libech_dsp.so`/`.onnx`。删除手工 `libc++_shared.so` 后本地 native merge 成功。PR #79 已核验仍 OPEN；当前 Actions 因 `action_required` 未运行，真实 Linux CI、真机验证和 Kotlin DPDF parity 仍待完成。
