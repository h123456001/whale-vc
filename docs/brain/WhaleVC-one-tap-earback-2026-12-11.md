# WhaleVC v0.9 一键变声与耳返验收报告

- 日期：2026-12-11（Asia/Taipei）
- 仓库：`E:/WhaleVC/repo`；Gradle 根：`E:/WhaleVC/repo/android`
- 功能分支（PR #82）：`feat/v090-one-tap-voice-earback`；停止竞态后续修复分支：`fix/v090-helper-start-release-race`。
- 原功能基线：`e0a8f4a3781249fcfe9e3071abe6e61abe56ceaa`；后续修复基于已包含 PR #82 的最新 `main`：`c85807b4b8860c7a457cb3a66dd55320f8eb4a71`。
- 本地提交：`fd383fa`（功能：一键变声与耳返监听）；`e549164`（合规：收紧音色许可并补来源署名）。
- PR：[#82](https://github.com/weijievpl/whale-vc/pull/82)，base `main`，head repo `h123456001/whale-vc`，分支 `feat/v090-one-tap-voice-earback`；已于 2026-12-11 合并，merge commit `53fdb4e2853e35b511af5426e47cef6b38adcefd`。

## 改动与验收口径

- 主开关先启动本机音频；引擎就绪后按 Shizuku/Root 授权和模式自动尝试注入。Shizuku 不可用但检测到 Root 时切换到 Root；注入失败保留本机试听。
- 启动/停止操作跟踪在途协程。停止会取消并等待待启动及自动注入/Root 切换任务；Root/Shizuku worker 在共享生命周期锁下取得 owner 前检查启动令牌，`release()` 同锁失效待启动令牌，再释放注入和本机音频。重复开通请求不会重复创建注入。
- 总线首页和灵动岛显示“🎧 耳返监听：开/关”。设置持久化到 `rvc_prefs/earback_enabled`；关闭耳返只静音本机播放。
- 新配置默认启用六类录音源（含 MIC）。已保存的 `vm_inject_targets` 优先于新默认值读取。
- Shizuku Binder UID 按事务局部传递；App 注册 UID 保持稳定。AudioPolicy 自动排除只排除注册 App UID，保留 shell UID 自检读取路径。
- 通用音色目录仅放行 11 个精确 SPDX ID：Apache-2.0、MIT、BSD-2-Clause、BSD-3-Clause、CC0-1.0、CC-BY-4.0、ISC、Unlicense、GPL-3.0、GPL-3.0-only、LGPL-3.0。未知、自由文本、research/non-commercial/noncommercial/仅供/非商业全部拒绝。
- `THIRD_PARTY_NOTICES.md` 澄清 `libech_dsp.so` 与 Echidna C++ 源码/头文件已移除，兼容 Kotlin 类名及 JNI 符号保留，DSP 实现为 WhaleVC C++17 `libwhale_dsp.so`；新增 Nekochu Apache-2.0 模型与 CSTR VCTK CC-BY-4.0 正式署名、来源链接及变更说明。

## 本地实测（当前 follow-up 快照）

- Root 启动/停止竞态收口：每代 `RootHelperLaunch` 使用独立 permit、PID 文件和 token；Root 的资格检查、`suExec` 拉起及 PID 握手在 `runIfCurrent(..., lifecycleCleanupLock)` 内与 `release()` 线性化；shell 使用 `exec /system/bin/app_process`，延迟阶段仍检查 permit；清理按代际和对象身份撤销 permit、再执行 stop/回收。Root 的取消出口统一由 `finally` 调用一次 `finishStart(...)`。资源落盘位于生命周期锁外，并由独立资源锁串行化。
- 首次 focused 编译暴露了 source guard 的字符串插值错误（`InjectP0SourceGuardTest.kt:89`，`Unresolved reference 'helperDir'`）；已修正为字面量 `${'$'}helperDir`，未改变生产逻辑。随后 `:app:testProdDebugUnitTest --tests 'com.rvc.app.InjectP0SourceGuardTest' --tests 'com.rvc.app.V090OneTapFeaturePolicyTest'`：`BUILD SUCCESSFUL`，41s，26 actionable tasks（2 executed、24 up-to-date）。
- 当前 follow-up 提交 `dbebede84b270d8af896a78877fa09ba9cd1a5b3` 上的完整命令 `:app:testProdDebugUnitTest :app:assembleProdDebug :app:assembleProdRelease`：`BUILD SUCCESSFUL`，2m59s，102 actionable tasks（27 executed、75 up-to-date）。Release 仍有 R8/Kotlin metadata 兼容警告，未阻断构建。
- 提交后的 `python tools/ci-assert-tests.py`：JUnit `872` tests，0 failures、0 errors、0 skipped（94 个 XML 文件）；源码 `@Test=872`，下限 872，通过。
- 提交后的 `python tools/test-ci-assert-tests.py`：15/15 通过，覆盖正例与 XML 损坏、跳过、失败、错误、数量差异等负控。
- 在提交 `dbebede84b270d8af896a78877fa09ba9cd1a5b3` 上构建的 ProdDebug APK：`58,103,664` bytes，SHA-256 `d63861d28b006510564f8dc352c323bb358bed65cd082c885da31078438dfede`。
- 同一提交上构建的 unsigned ProdRelease APK：`19,788,843` bytes，SHA-256 `72bf2dab6c32ca0632a140afbad90e3c134e4445f808c59ffa8cce98f963f108`。
- 两包各含 23 个 `.so`，包含 `lib/arm64-v8a/libwhale_dsp.so`；未发现 `libech_dsp.so` 或 `.onnx`。构建前工作树干净；`git diff --check` 通过。
- 本 follow-up 仍仅为本地分支 `fix/v090-helper-start-release-race`，没有新增 PR/远端 CI；PR #82 的 Actions run `48759160856` 仍只证明旧 head `c81bb8a`，且 PR 已合并。真机双界面/注入验证未完成。

## 未验证边界

- 未在 Android 真机检查主开关、耳返 UI 同步、实际注入音频、六种录音源和 Shizuku shell 自检读音；当前结果是 JVM/source checks 和 APK 构建证据。
- PR 初始 Actions run `48756770862`：密钥扫描、护栏脚本正反自测、单测及双变体构建均通过；报告更新后以 PR checks 页面上的最新 run 为准。
- Nekochu 模型卡标注 Apache-2.0，并说明训练语料为 CSTR VCTK；VCTK DOI 记录确认 CC-BY-4.0。该声明不构成权利链的法律意见。
