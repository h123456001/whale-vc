# 工作日志（WORKLOG）

每轮自动化优化追加一条。格式固定，便于主人快速扫。

| 时间 | 任务 | 改动 | 测试 | PR | 结果 |
| --- | --- | --- | --- | --- | --- |
| 2026-12-05 | 消息桥打通 | 新增 tools/dsh-msg-bridge/*、docs/DSH_MSG_BRIDGE_* | 16/16 单测；双端事件闭环实测 | #4 | 验收通过，未合并 |
| 2026-12-05 | 可见性约定 | AUTOMATION_LOOP §9 + WORKLOG 骨架 | 审计经桥自动确认 | #4 | 生效 |

## 记录规则

- 每完成一轮（或每轮合并后）追加一行，不删旧行。
- 「测试」写真实结果；未跑写 `NOT RUN` 并注明原因。
- 「PR」写编号；「结果」写 merged / 待审计 / CHANGES / blocked。
- 关键事件（合并成功、失败回滚、待发布）另外发手机通知。
| 2026-12-05 | 实时同步验证 | sync-docs 3s 镜像到 DSH-Go | 手机副本 mtime 更新 | — | 生效 |
| 2026-12-05 | 修复 mode 字段被 f0_backend 污染 | EngineInfoFields.kt + RvcViewModel 委托 + 5→7 测试 | testProdDebugUnitTest 35 tests 0 fail | #5 | 审计 PASS（补边界用例后） |
| 2026-12-05 | 审计临时替代 | 外部审计 503，改用会话内 auditor 只读复核 | — | — | 已出 PASS + A–D 分级 |
| 2026-12-05 | 文档行号修正 | AutoProbe 引用 19-63→19-66 | — | #2 | 已修正 |
| 2026-12-05 | 符号链接测试假通过修复 | SafeZipInstallerTest 两处 return/runCatching → Assume | 17 tests 0 skipped/fail | #6 | 审计 PASS（含同文件第二处） |
| 2026-12-05 | 合并 PR #5/#6 | 自主合并（main d1502d1→6b0c1ef） | 35/17 tests 均过 | #5 #6 | merged |
| 2026-12-05 | 头像导入 32MiB 上限 | BoundedStreams + RoleManager + 7 测试 | 44 tests 0 fail；assembleProdDebug OK | #7 | merged ab6c538 |
| 2026-12-05 | MAX_ARCHIVE_BYTES 覆盖 | MaxArchiveBytesTest 3 用例（稀疏文件/边界/空包） | 3 tests 0 fail | #8 | merged d319d1c |
| 2026-12-05 | 性能口径说明 | README 注明端到端 vs 纯计算 | 文档改动 | #9 | merged 35c4220 |
| 2026-12-05 | MAX_ARCHIVE_ENTRIES 覆盖 | 8193 空条目 zip 拒绝测试 | 全量 48 tests 0 fail | #10 | merged 054a0fb |
| 2026-12-05 | Manifest 导出组件守卫 | 3 个只读 XML 测试 | 全量 51 tests 0 fail | #11 | merged 7dc7b61 |
| 2026-12-05 | Manifest 上限覆盖 | 256KiB 超限拒绝 + 4097 条拒绝（说明字节上限先触发） | 全量 53 tests 0 fail | #12 | merged ba6301c |
| 2026-12-05 | Updater 边界测试 | 当前版本号/asset 回退/大小/页面/资产名拒绝 | 全量 55 tests 0 fail | #13 | merged d2a14be |
| 2026-12-05 | 下载续传绑定 | 抽出 acceptsResume/acceptsFresh206 纯函数 + 2 测试 | 全量 57 tests 0 fail | #14 | merged 565a345 |
| 2026-12-05 | 指标口径/测试数一致性 | ROADMAP 口径说明 + SECURITY_REVIEW 测试数标注（22→57） | 文档改动 | #15 | merged 7030611 |
| 2026-12-05 | Archive 路径边界测试 | UTF-8 字节界/控制字符/空段/包含性 | 全量 62 tests 0 fail | #16 | merged a4331be |
| 2026-12-05 | 变调提示解析边界 | p/pitch/st、disk 前缀、±24、技术词拒绝 | 全量 68 tests 0 fail | #17 | merged c48fff6 |
| 2026-12-05 | 有界读取抽取 | BoundedStreams.readBounded + RoleManager 委托 + 4 测试 | 全量 72 tests 0 fail | #18 | merged 9a29492 |
| 2026-12-05 | 预设读取 64KiB 上限 | PresetFiles.read + PresetStore 委托 + 4 测试 | 全量 76 tests 0 fail | #19 | merged 21befd0 |
| 2026-12-05 | 坏 journal 保留备份 | 共享事务 corrupt journal 回归测试 | 全量 77 tests 0 fail | #20 | merged 44ac451 |
| 2026-12-05 | 重定向协议边界 | 相对解析 + file/js/ftp/无主机拒绝 + 大写 HTTPS | 全量 80 tests 0 fail | #21 | merged 920a4ef |
| 2026-12-05 | 更新 URL 白名单边界 | 主机/端口/路径/资产名/点段/编码点段 | 全量 84 tests 0 fail | #22 | merged a3d2167 |
| 2026-12-05 | Catalog 解析安全 | 空目录/大小SHA/明文镜像丢弃/镜像数上限 + 单测默认值配置 | 全量 89 tests 0 fail | #23 | merged af92225 |
| 2026-12-05 | Catalog 选择逻辑 | soc 大小写匹配 + authorized/v-socId 分组 | 全量 92 tests 0 fail | #24 | merged ba994ae |
| 2026-12-05 | 符号链接逃逸拒绝 | resolveContained 拒绝外部 symlink + 可见 skip | 全量 93 tests 0 fail | #25 | merged b67e97d |
| 2026-12-05 | 一键验证脚本 + 全量复核 | tools/verify.sh；93 单测 + prod/design 构建 | test 93/0、assembleProdDebug + assembleDesignDebug 均成功 | #26 | merged a4c0635 |
| 2026-12-05 | 缺 journal 不再误删备份 | 备份非空/不可读则保留；空备份清理 + 3 测试 | 全量 96 tests 0 fail；assembleProdDebug OK | #27 | merged cd650e8（审计 PASS） |
| 2026-12-05 | 安全硬化追溯索引 | docs/SECURITY_HARDENING_LOG.md（全部修复/测试+PR/commit） | 文档；基线 96 tests | #28 | merged 8a91d85 |
| 2026-12-05 | 保留事务诊断入口 | retainedSharedTransactions 只读列出待人工处理目录 + 测试 | 全量 97 tests 0 fail | #29 | merged 39f4ba4 |
| 2026-12-05 | 硬化索引可发现性 | README/ROADMAP/SECURITY_REVIEW 链接索引 | 文档改动 | #30 | merged 9a888ef |
| 2026-12-05 | 仓库密钥扫描 + 全量复核 | tools/check-no-secrets.sh；verify.sh 全跑 | 无密钥命中；97 tests；prod+design 构建成功 | #31 | merged 4ea5769 |
| 2026-12-05 | 角色目录助手测试 | isSharedReady 全文件要求 + rolesDir 创建 | 全量 99 tests 0 fail | #32 | merged |
| 2026-12-05 | benchmark active 有界读取 | BenchmarkActiveFile 64KiB + ViewModel 委托 + 2 测试 | 101 tests 0 fail；assembleProdDebug OK | #33 | merged |
| 2026-12-05 | 读取上限非法值 | zero/negative max 抛异常 2 测试 | 全量 103 tests 0 fail | #34 | merged |
| 2026-12-05 | verify 纳入密钥扫描 + 全量复核 | verify.sh 先跑 check-no-secrets | 扫描通过；103 tests；prod+design 构建成功 | #35 | merged |
| 2026-12-05 | 硬化索引更新 | 基线 103 tests + PR #29/#31-#35 条目 | 文档改动 | #36 | merged |
| 2026-12-05 | 批次终审 + 条件修复 | PR #37 补表头/5 条残留/WORKLOG 并入 main | 审计最终 PASS；main 110fb63 | #37 | merged 110fb63 |
| 2026-12-05 | 最终全量复核 | tools/verify.sh（密钥扫描+103 单测+prod/design 构建） | 扫描通过；103 tests 0 fail；双构建成功 | — | 验证完成 |
| 2026-12-05 | 预设读失败可观测 | PresetFiles.read 回调原因 + PresetStore Log.w + 2 测试 | 全量 105 tests 0 fail | #39 | 待合并 |
| 2026-12-05 | verify.sh 可移植 | 自动定位 JDK17/SDK，去掉硬编码用户路径 | verify.sh 全跑通过（105 tests + 双构建） | #40 | 待合并 |
| 2026-12-05 | 密钥扫描支持历史 + 降噪 | --history 可选扫描 git 历史；sk- 阈值 24 避免测试夹具误报 | 默认与历史扫描均通过 | #41 | 待合并 |
| 2026-12-05 | 诊断 trace 有界读取 | readUpTo 4096 替换 readText().take | 109 tests 0 fail（4 新） | #42 | 待合并 |
| 2026-12-05 | 进程输出有界读取 | su/getprop 输出 readUpTo 4KiB | 109 tests 0 fail；assembleProdDebug OK | #43 | 待合并 |
| 2026-12-05 | 索引更新到 109 | 基线 109 + PR #39–#43，移除已修残留 | 文档改动 | #44 | 待合并 |
| 2026-12-05 | readUpTo 边界 | 恰好 4096 全取；4097 截断不抛 | 111 tests 0 fail | #45 | 待合并 |
| 2026-12-05 | ZIP 限额一致性 | 常量关系 + DEFAULT_LIMITS 对齐 | 113 tests 0 fail | #46 | 待合并 |
| 2026-12-05 | copy 非法限额 | zero/negative 抛异常 2 测试 | 115 tests 0 fail | #47 | 待合并 |
| 2026-12-05 | 第二批自复核 | 抽查 #39/#40/#42/#43 commit 与 diff；#39 回调+Log.w 落实；#43 正常 su 输出远小于 4KiB | 未发现新增风险；会话内 auditor 两次运行失败，已如实记录 | — | 自复核完成 |
| 2026-12-05 | 第二批最终 verify | 密钥扫描 + 115 单测 + prod/design 构建 | 全部通过 | — | 验证完成 |
| 2026-12-05 | suExec 输出上限可配 | 默认 4KiB，dumpsys 录音事件用 1MiB | 115 tests 0 fail；prod 构建 OK | #49 | 待合并 |
| 2026-12-05 | dumpsys 上限源码护栏 | 断言 1MiB 调用与 suExec 默认 4KiB | 117 tests 0 fail | #50 | 待合并 |
| 2026-12-06 | 审计条件 (a)(b) 落实 | #49 放宽 dumpsys 上限 + #50 源码护栏 | 117 tests 0 fail | #49 #50 | merged 4edad9f / 5dd8d57 |
| 2026-12-06 | 索引更新到 117 | 补 #49/#50，更新残留（PresetFiles 已修、suExec 真机未验） | 文档改动 | #51 | 待合并 |
| 2026-12-06 | **P0：deleteRole 误删外部模型** | 删除路径与 `resolveRoleDir` 彻底解耦；五层防线（禁 `disk:`／校验单级 ID／`resolveContained`／父目录严格等于 rolesDir／manifest `model_id` 一致）；两处弹窗收起 `disk:` 删除入口 | 130 tests 0 fail（+13）；旧实现回灌实测 3 个用例失败；prod+design 构建成功 | #52 | 已合并 |
| 2026-12-06 | **路线 A1：续传遇 CDN 签名重定向失效** | 续传绑定键改为「规范源 URL + expectedSize + 归一化 SHA-256」（不再比对瞬态 `effectiveUrl`）；`.part-source` 有界读取 4096B；已下满待校验走本地短路（不再发必然 416 的 Range）；落盘抽 `finalizePart` | 126 tests 0 fail（+9）；密钥扫描 0 命中；prod+design 构建成功 | #53 | 已合并 |
| 2026-12-06 | **路线 A2：外部 ZIP 单次流导入** | `copyZipStreamBounded` 循环读满 4 字节校验 `PK\x03\x04` + 单次流 2 GiB 有界拷贝；`importUri` 的 SIZE 元查询加 `runCatching` 降级；`importExternalZip` 删除重复 `openInputStream` | 127 tests 0 fail（+10）；密钥扫描 0 命中；prod+design 构建成功 | #54 | 已合并 |
| 2026-12-06 | **GitHub Actions 自动 CI + 防造假护栏** | `.github/workflows/verify.yml`（密钥扫描 + 单测 + prod/design 构建，public repo 免分钟）+ `tools/ci-assert-tests.py`（严格 XML 解析、逐 testcase 核对、拒绝 skipped、≥149 棘轮下限）+ `tools/test-ci-assert-tests.py` 正反自测 | 本机自测全过；GitHub Actions 实跑全绿 | #55 | 已合并 |
| 2026-12-06 | **路线 A3：重命名收口 + IO 化 + 残留备份清理** | `renameRole` 与 `deleteRole` 共用 `resolveOwnedRoleDirLocked()` 并持锁、原子写回 manifest；`RvcViewModel` 角色删/改迁到 `Dispatchers.IO`；新增 `retainedSharedSummary` / `purgeRetainedSharedTransactions`（只删无 journal 孤立备份、不跟随软链）+ 设置页按需显隐入口与二次确认 | 160 tests 0 fail 0 skip（+11）；变异自证 2 例失败；密钥扫描 0 命中；prod+design 构建成功 | #56 | 已合并 |
| 2026-12-06 | **0.5.1 热修：Notice 全局提示 + 停机终态快照 + 世代/生命周期串行化（#58 共 11 轮审计返工）** | `GlassAppShell` 顶层渲染 `vm.notice` 胶囊（底栏上方、3 行上限、4s 自动消退、点击关闭、`navigationBarsPadding`、z-order 在底栏之后）；新增 `StatusSnapshot` 原子写停机终态，`writeLock` + 会话世代号 + `lifecycleLock` 串行化停机清理与快速重启；`importExternalZip` 失败补 `Log.w`/`RvcDiagnostics` 且 URI 截断脱敏 | 182 tests 0 fail 0 skip（+13 本轮新增用例）；变异自证 4 处；verify.sh 与 GitHub Actions 双绿 | #58 | 已合并 |
| 2026-12-06 | **构建配置可移植化：清 3 处本机硬编码**（含审计 B1：verify.sh 改 POSIX 安全传参 + 5 例 shell 回归） | `gradle-wrapper.properties` 改官方 https + `distributionSha256Sum` + `validateDistributionUrl=true`；`gradle.properties` 删 `org.gradle.java.home` / `android.aapt2FromMavenOverride`；`tools/verify.sh` 仅在非 x86_64 或设了 `AAPT2_OVERRIDE` 时自动追加 aapt2 覆盖；CI 删掉临时 `sed` 补丁；新增 `BuildConfigPortabilityTest` 防回退护栏；README 补构建可移植说明 | 本机离线 verify.sh 全绿（164 tests 0 fail）；CI 无 sed 原样跑 | #57 | 已合并 |
| 2026-12-07 | **v0.5.1 Step 1 发版准备** | 版本升至 0.5.1/253；归档 CHANGELOG；#52–#58 WORKLOG 清账；release.sh ARM64 aapt2 Bash 数组安全参数支持 | verify.sh 全绿（182 tests 0 fail 0 skip，双变体构建成功，密钥扫描 0 命中）；CI Run 47814429045 三 Job 全绿；签名核对：本机 debug 证书与 v0.5.0 Release 不同（需 Step 2 决策）；未打 tag/未建 Release/未装机 | #59 | 已合并 3637c90 |
| 2026-12-07 | **正式 Release 签名 + Updater 放行 app-release.apk + 云端自动发版流水线（PR #60）** | `build.gradle.kts` 新增 `signingConfigs`：仅 4 个 `WHALEVC_KEYSTORE_*` 环境变量注入，三态 fail-closed（4 个全齐才绑定 release 签名、1–3 个即 `error(...)` 中止、4 个全空保持未签名且**绝不**回退 debug 签名）；`Updater.requireGithubReleaseApkUrl` 改为 `ALLOWED_APK_ASSETS = setOf("app-release.apk", "app-debug.apk")` + 严格两段 `<tag>/<asset>` 解析（拒多级子路径、`..`、`%2F..`）；新增 `.github/workflows/release.yml`（`workflow_dispatch` 手填 tag + `vX.Y.Z` tag push；版本一致性与干净工作区闸门；同名 Release 防覆盖；质量闸门复用 verify 配方；Secrets 临时解码 `chmod 600` + `always()` 清理；apksigner/aapt2 自检；生成 `update.json` 并 `gh release create`）；CHANGELOG 补 0.5.1 升级提示；单测棘轮 182→185 | `verify.sh` 全绿（185 tests 0 fail 0 skip，prod/design 双变体构建成功，密钥扫描 0 命中）；变异自证：删掉 `app-release.apk` 白名单后 `accepts release apk url and asset fallback` 立即失败，恢复后 185/0/0；`test-ci-assert-tests.py` 15/15、`test-verify-args.sh` 5/5 | #60 | 已合并 98fef7d |
| 2026-12-07 | **正式发布 v0.5.1 + 根 update.json 同步收官** | PR #60 已合并 `98fef7d`；正式签名 Release `v0.5.1` 发布 app-release.apk + update.json；PR #61 同步根 update.json，raw 通道与 Release 元数据逐字节一致 | release Run 47842534186 两 Job success；APK 89,308,615 bytes，SHA-256 `1e409676ddd1999ef70a3898c083e737c5c41f6e314c9a55c810fc49bef86afd`；证书锚点匹配；PR #61 CI 47843967703 与 main CI 47847802444 均 3/3 success | #61 | 已合并 bb92062 |
| 2026-12-07 | **v0.6.0 阶段 1：离线 SOLA A/B 与端到端延迟探针（PR #62）** | 新增 `tools/sola_ab.py`（FFT SOLA、float64 能量前缀和、静音块清空尾状态、原生 `onnx_role` `_add_block/_emit_final` replay 与 full CPU/ORT 路径）；新增 `tools/latency_signals.py`（ESS + 200ms speech-burst、warm/cold、相位 manifest）和 `tools/latency_probe.py`（对数 RMS 包络互相关+亚帧插值、分相位 onset、ESS 互相关），两组 unittest 接入 verify guard-selftest；未改 Android 生产代码 | SOLA self-test/native OLA oracle PASS（onnx_cos固定臂限幅后 max_abs_diff=6e-8）；SOLA 9 tests（FFT闭区间、search=0、21600等hop、相位37/250接缝）与延迟探针8 tests（942ms warm含300ms混响、1350ms cold）PASS；SOLA尾几何变异和旧延迟窗变异均使相应用例失败（2/2）；verify.sh 185/0/0 + 双变体成功；secret scan 0、CI脚本15/15、verify参数5/5；官方 CI Run 47879076480 三Job全 success；生产代码未改 | #62 | 已合并 3585b24 |
| 2026-12-07 | **v0.6.0 阶段 2：三线程 + 双 SPSC RingBuffer 音频管线（PR #63）** | 新增纯 JVM `AudioRingBuffers.kt`（InputSpscRing 64×960 真无锁 SPSC + 消费侧 11 槽快进；OutputSpscRing 65536 + 400 采样余弦欠载淡出/恢复淡入；ThreadingMetricsSnapshot）；`AppAudioPreview` 新增 `useTripleThreading=false` 回滚开关，默认完整保留原单线程分支，三线程模式由 rvc-capture(-19)/推理线程(-16)/rvc-playback(-19) 分工，PlaybackThread 独占 track.write 与 writeRvcOutput，停机先 join 子线程再释放 rec/track/rnn/rack，熔断 release 异步化；本轮热修 capture/inference 缓冲隔离、输入超长分片和边界验证、wakeInput 唤醒推理者、activeThreading 按 session 条件清理、播放节拍抵御提前唤醒、reap holder 时中断/唤醒子线程；新增2条偏移切片单测，累计14条，棘轮197→199 | 本地 verify.sh BUILD SUCCESSFUL；JUnit XML 199 tests / 0 failures / 0 errors / 0 skipped（28 files）；ci-assert-tests 199/199；护栏自测15/15；verify 参数5/5；密钥扫描0命中；PR官方CI Run 47924618535（head 5c79583）三Job success；PR #63 按锁 SHA `5c79583…` 已合并，merge commit `a5573bc1089655a6051b380223132af0ccf713a0`；main CI Run 47928171383 三Job success；未改 Python 推理/release.yml/update.json/版本号 | #63 | 已合并 a5573bc |
| 2026-12-08 | **v0.6.0 M1：免 Root Shizuku 单向 TX_LIVE_PUSH 注入（PR #64）** | 新增 `com.rvc.app.inject` M1 注入模块；VirtualMicEngine 复用 HelperGen，支持 SHIZUKU / ROOT / NORMAL；TX_ARM 与 TX_LIVE_PUSH Parcel 边界、调用UID和Binder生命周期防护；UI 模式胶囊与GPL/Apache归属；三线程/SPSC与所有第19轮BLOCK/W1修复均已落地 | PR #64 锁SHA `14754c528ec3500ec296c9c4038c1e8fe78b0230` 合并 commit `81a836f3ff00a5ae3baaab18e81cb6fef97c3971`；main CI Run 48019655677 三Job completed/success | #64 | 已合并 81a836f3 |
| 2026-12-08 | **PR #64 第19轮审计返工：BLOCK-1..4 + W1 清零** | `WhaleShizukuLauncher` 增加 `currentBinderToken` / `stopIfSameBinder`，`binderLock`+`BinderIdentityGate` 保证旧代际只能停自己 token；`arm` 显式绑定 captured binder；`BinderStopPolicy` 仅在 `owner==0` 且 token 未换时停止。`WhaleInjectorGuard.acquire` 改为 fail-closed，抽出可注入 `ExclusiveProcessGate`，锁/扫描失败/peer 超时均拒绝启动。`AppAudioPreview` 三线程引入 `DelayedCloseHandoff`：join(1500) 超时后存活子线程保留 rec/rnn/rack 或 track 所有权，子线程 finally 恰好一次释放；新增 `liveAudioChildren` 防新会话与残留子线程并发使用全局 rack。capture/playback 异常经 `signalTripleFatal` 置 stopping、上报并唤醒全部线程；`CaptureReadPolicy` 负值立即失败、连续 20 次 0 读数 5ms 退避后失败。`TX_LIVE_PUSH` 增加 256 KiB/偶数帧/dataAvail 校验与 `TX_ARM`/push 调用 UID 门禁。测试 237→269，棘轮 269 | 本地 `verify.sh` BUILD SUCCESSFUL；269 tests/0 fail/0 skip，prod+design 双变体；护栏15/15、参数5/5、secret scan 0；变异自证2/2（fail-open 与提前释放均红灯）；官方 CI Run 47961795949 三 Job success | #64 | 已推送返工 82af490，待审计复审 |
| 2026-12-08 | **PR #64 深色模式注入模式胶囊UI微修** | `GlassVmicScreen` 三模式换成主题感知圆角分段胶囊，显式选中文字/描边/填充；Shizuku底噪禁用时给出shell内置微底噪说明；旧版`VirtualMicScreen`也换高对比主题胶囊；代码仅改两UI文件 | `verify.sh` BUILD SUCCESSFUL；269/0/0；prod/design双变体；secret scan 0；本地diff仅GlassVmicScreen/VirtualMicScreen；提交 `2adf4a54b8816d44fb38e4feb2345e04fca254e9` 官方CI Run 47976915497 三Job completed/success | #64 | 已推送；PR未合并 |
| 2026-12-08 | **v0.6.0 发版准备 PR #65** | 分支 `release/v0.6.0` 基于main merge SHA `81a836f3ff00a5ae3baaab18e81cb6fef97c3971`；versionCode 254/versionName 0.6.0；CHANGELOG新增M1 Shizuku、SOLA/延迟探针、默认关闭三线程及合规说明；未改业务逻辑和OTA清单 | main CI Run 48019655677三Job success；本地 verify.sh BUILD SUCCESSFUL，269/0/0，prod/design双变体、secret scan 0；PR #65 CI Run 48022393054 三Job success | #65 | 已开PR，待大脑复核 |
| 2026-12-08 | **v0.6.0 正式发版并同步根 update.json（PR #66）** | PR #65 合并 commit `442c55a02ee3d5b1caad1cc4ddb473c3d1795f0c`；打 tag `v0.6.0` 触发 release 流水线；根 `update.json` 逐字节同步 Release 产物 | release Run 48029743360 两 Job success；APK 89,538,335 bytes，SHA-256 `6b27aed7d5eee08433910db7bf9eb80d27288db92879c4d756b8b850e134fdfb`；证书 SHA-256 `68ec7dad3adf536f64bf7becb7180a627d6fe1f4467996dae6e56bee7273425e`；`cmp -s` 与 Release update.json 一致 | #66 | 待合并 |
