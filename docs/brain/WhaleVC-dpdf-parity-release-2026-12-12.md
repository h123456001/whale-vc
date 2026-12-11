# WhaleVC DPDF 48 kHz 流式一致性与 ProdRelease 基线验收（2026-12-12）

## 基线与范围
- 分支：`chore/v100-dpdf-parity-and-release-check`
- 基于最新上游 `main`：`1cfe0360b67f0cde85749155764d2a660b8a011d`；最终复核时 `origin/main` 未前进，仍为该提交。
- 该 main 已含 Capsule 2.1.3、Haze 1.5.3、MaterialKolor 2.1.1、Material3 WindowSizeClass 1.4.0。
- 源码改动限于 `android/app/src/main/java/com/rvc/app/nativeengine/DpdfDenoiser.kt` 与新增的 `android/app/src/test/java/com/rvc/app/nativeengine/DpdfStreamingParityTest.kt`；本验收报告位于 `docs/brain/`。未改其他生产/构建/门禁文件。

## 任务一：最新 main 的干净 Release 体积
在 DPDF 源码改动前，以最新 main 执行 `:app:clean :app:assembleProdRelease`，成功（3 分 18 秒）。产物：
- 路径：`android/app/build/outputs/apk/prod/release/app-prod-release-unsigned.apk`
- 字节数：20,125,835
- SHA-256：`1094d226a5ce75aab76eb08484c9e1648760fb540f078d26837576993bd368d6`
- v0.9.0 正式版基准：19,795,483 bytes；净增 **330,352 bytes**。
- ZIP 核验：23 个 `.so`，全部位于 `lib/arm64-v8a/`；包含 `libwhale_dsp.so`；无 `libech_dsp.so`、无 `.onnx`。

最终 DPDF 分支构建产物也已复核：
- ProdRelease：20,127,139 bytes；SHA-256 `dec9376547471f715a0842bc8610e55b00b64f42704012ff1e608a5ef60242b7`；相对 v0.9.0 **+331,656 bytes**。
- ProdDebug：61,002,881 bytes；SHA-256 `3427a06c1686385a8cc3dd1bb2e7d63989761bc5efa1444e072335267cb285ab`。
- 两个最终 APK 均为 23 个 arm64 `.so`，含 `libwhale_dsp.so`，无 `.onnx` / `libech_dsp.so`。

## 任务二：DPDF 分段流式与 flush 测试
- `DpdfDenoiser.kt` 增加内部 `DpdfFrameInference` 注入 seam，生产构造仍使用原 ORT Session；以确定性 inference 实现验证实际 Kotlin 分帧、FFT、窗函数、OLA、延迟线和状态传递。
- 修复 `flush()` 的尾部处理：任意非空流固定排出 960 样本（48 kHz 下 20 ms）延迟尾；末尾不满 480 样本 hop 时先补零完成因果 look-ahead，并在 flush 后清除零填充以外的残留状态。
- 新增 4 项 JVM 测试：
  1. 静音/脉冲/正弦混合信号采用不同 chunk 切分，输出严格一致，重复 flush 计数 `[960, 0, 0]`，总长度为输入 + 960。
  2. 输入长度 1、479、480、481、959、960、961、8173 分别验证精确 flush 长度、总长度、有限且绝对值不超 1。
  3. 固定增益谱域 oracle 的 steady-state round-trip 与延迟输入逐样本比较，容差 `2e-4`。
  4. 多帧状态按固定步长传播；reset 后相同输入逐样本严格相同（容差 0），验证模型状态、OLA、延迟线及 partial-hop 状态已复位。
- **模型测试边界：**`E:/WhaleVC/` 内未找到固定 DPDF ONNX 模型文件，因此这些可重复 JVM 测试使用注入的确定性 oracle；它们验证 Kotlin 流式适配器及数值路径，但不代表已实测真实 ONNX 模型的 ORT 输出。

## 验收读数
- 全量命令：`:app:testProdDebugUnitTest :app:assembleProdDebug :app:assembleProdRelease`，最终一次 `BUILD SUCCESSFUL in 49s`（102 actionable；8 executed、94 up-to-date）。改动后的 DPDF 生产代码已在先前完整轮次编译并完成双变体构建。
- JUnit XML：**889 tests**，97 个 XML；failures=0、errors=0、skipped=0。
- 源码 `@Test`：889；上游 main 为 885，本分支净增 4；护栏下限 872。
- `tools/test-ci-assert-tests.py`：**15/15** 正反例通过。
- APK ZIP 核验值见上文；`git diff --check`（CRLF-aware）通过，改动路径符合限定边界。
- 构建有非阻断工具链告警：AGP 8.13.0 对 compile SDK 37.0 的支持提示、R8 Kotlin metadata 提示及 Kotlin `lateinit` 冗余提示；各构建任务仍成功。未触碰禁改 Gradle 文件。

## 交付
- 代码提交：`47081ce4947752fef03776f36bc071509952af5f`（`测试：补齐 DPDF 流式一致性边界`）。
- DPDF PR：[#91](https://github.com/weijievpl/whale-vc/pull/91)，目标 `main`，状态 `OPEN`；远端初始 head 与该代码提交一致。验收报告通过后续分支提交补入。

## 文件系统边界说明
Gradle、Python、APK、测试结果及显式临时日志均使用 `E:/WhaleVC/...`。一次 CRLF 检查命令输出过长，终端工具自动把截断输出缓存到 `C:\Users\Administrator\AppData\Local\hermes\cache\terminal-output\out-1797027651-58008-2520.log`；这是工具自动行为，未读取或删除该文件。因此不能宣称本轮绝对没有任何 C 盘写入。后续输出已控制为短结果。
