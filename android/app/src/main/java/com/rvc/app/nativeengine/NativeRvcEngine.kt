package com.rvc.app.nativeengine

/*
 * Copyright (C) 2026 Taocrypt (MicMask) — 原始实现见 MicMask。
 * 本文件结构移植自 https://github.com/Taocrypt/MicMask
 * （commit 705e5505a9edf8bf9796493b2a8a914689ae496d，
 *  原文件 app/src/main/kotlin/com/taocrypt/micmask/LiveRvc.kt，2,463 行，
 *  与 app/src/main/kotlin/com/taocrypt/micmask/RvcSpeechGate.kt，87 行，
 *  与 app/src/main/kotlin/com/taocrypt/micmask/RvcRealtimePolicy.kt 的 RvcBlockOrder（:46-71），
 *  与 core/src/main/kotlin/micmask/core/Protect.kt，45 行），
 * 改动清单（有意为之，逐条说明）：
 *  1. 只移植 submit/emit/record/双执行器/serial/门限/档位/相位累进/ph0 的结构；
 *     MicMask 的 CpuPin/PerfHint 不直接移植，WhaleVC 采用本地 CpuTopology/CpuPin 与 AppAudioPreview 的 ADPF 接线；
 *     仍不移植声纹门（spk/SpeakerGate）、RvcTuning 测速、TierBoundary 换档试用、共振峰 PSOLA（post()）、
 *     响度跟随、输入/输出 TorchGate 降噪、RvcBacklog 积压压缩、Rvc27Admit 调度、targetWindow 统计；
 *  2. 输入泵不在本文件内：AppAudioPreview 的推理线程每 hop 调一次 submitHop()（见 §3.2 接线），
 *     本文件只负责“收到一 hop → 特征 → 合成 → 交 onOutput”；
 *  3. 输出不在本文件内写 AudioTrack：合成出的 PCM 经 onOutput 交给 AppAudioPreview 的 OutputSpscRing，
 *     由播放线程取走（单写者契约，见报告 §0.1 第 1 条）；
 *  4. 后端只有 ORT 整图与 QNN EP 整图（NativeQnn，§1.14）；NEON/QNN 分离声码器（VocoderSplit）不移植；
 *  5. L.* 日志全部改为 android.util.Log；MicMask 的 RvcReplayClock.percentile 改为本文件内的 pct()。
 * 本项目以 GNU General Public License v3.0 发布；本文件同样遵循 GPL-3.0。
 * 完整许可证见仓库根目录 LICENSE。
 */

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.os.Process
import android.util.Log
import com.rvc.app.NativeFailurePolicy
import java.io.File
import java.util.ArrayDeque
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10

/** Runs on the feature worker. The gate examines fresh, pre-denoise PCM at the user's dBFS threshold. */
internal class NativeSpeechGate(private val fiveMs: Int, private val tailBlocks: Int) {
    init { require(fiveMs > 0 && tailBlocks >= 0) }
    enum class Decision { ACTIVE, SHORT, TAIL, QUIET }
    var peakDb = -120f
        private set
    private var remaining = 0

    fun reset() { remaining = 0 }

    fun inspect(pcm: FloatArray, samples: Int, thresholdDb: Float): Decision {
        require(samples in 1..pcm.size)
        val start = pcm.size - samples
        var pos = start
        // The model's history also contains the 5 ms before this block. A short sound can straddle the boundary.
        var previousSize = minOf(fiveMs, start)
        var previous = 0.0
        for (i in start - previousSize until start) previous += pcm[i] * pcm[i]
        var group = 0.0
        var groupSize = 0
        var peak20 = 0.0
        var peak10 = 0.0
        while (pos < pcm.size) {
            val n = minOf(fiveMs, pcm.size - pos)
            var energy = 0.0
            for (i in pos until pos + n) energy += pcm[i] * pcm[i]
            // Slide 10 ms by 5 ms so an onset split across a 20 ms boundary still registers.
            if (previousSize > 0) peak10 = maxOf(peak10, (previous + energy) / (previousSize + n))
            previous = energy
            previousSize = n
            group += energy
            groupSize += n
            pos += n
            if (groupSize == 4 * fiveMs || pos == pcm.size) {
                peak20 = maxOf(peak20, group / groupSize)
                group = 0.0
                groupSize = 0
            }
        }
        peakDb = (10 * log10(maxOf(peak10, peak20) + 1e-12)).toFloat()
        if (peakDb >= thresholdDb) {
            remaining = tailBlocks
            val standardDb = (10 * log10(peak20 + 1e-12)).toFloat()
            return if (standardDb >= thresholdDb) Decision.ACTIVE else Decision.SHORT
        }
        if (remaining == 0) return Decision.QUIET
        remaining--
        return Decision.TAIL
    }
}

/** The decoder's output covers the preceding overlap and this block. Even one PCM step can be a quiet consonant. */
internal fun hasZeroTail(input: FloatArray, samples: Int, overlap: Int): Boolean {
    val start = input.size - samples - overlap
    require(samples > 0 && overlap >= 0 && start >= 0)
    for (i in start until input.size) if (input[i] != 0f) return false
    return true
}

/** 在途块排序：容量 3 的信号量（MicMask RvcBlockOrder 全文移植，只改包名与类名）。 */
internal class NativeBlockOrder {
    class Block(val samples: Int, val waitNs: Long)
    private val capacity = 3
    private val slots = java.util.concurrent.Semaphore(capacity)
    val pending get() = capacity - slots.availablePermits()

    fun acquire(samples: Int): Block {
        require(samples > 0)
        if (slots.tryAcquire()) return Block(samples, 0L)
        val start = System.nanoTime()
        slots.acquire()
        return Block(samples, System.nanoTime() - start)
    }

    /** 在途不足 [cap] 块才放行，满了返回 null（调用方丢块补静音，不等名额）。 */
    fun tryAcquire(samples: Int, cap: Int): Block? {
        require(samples > 0)
        if (pending >= cap.coerceIn(1, capacity)) return null
        return if (slots.tryAcquire()) Block(samples, 0L) else null
    }

    fun finish() {
        check(pending > 0)
        slots.release()
    }
}

/**
 * 无声段保护（RVC 的 protect），实时变声用；与 RvcPipeline 第 6 步同一口径：
 *   w = (f0 > 0) ? 1 : protect；feat = 检索后特征 · w + 原特征 · (1 - w)
 * 只在检索开启（index_rate > 0）且 protect < 0.5 时有意义：清音 / 辅音 / 气声帧少用检索特征，
 * 减少咬字被检索「抹糊」、呼吸声被唱成音高。protect = 0.5 等于关闭（RVC 原版约定）。
 */
internal object NativeProtect {
    /** 同 MicMask Protect.applyFlat：原特征 [raw] 与 [phone] 同为 [t] 帧 × [ed] 维的平铺数组。返回被保护（混合）的帧数。 */
    fun applyFlat(phone: FloatArray, raw: FloatArray, ed: Int, t: Int, f0: FloatArray, protect: Float): Int {
        val w = protect.coerceIn(0f, 0.5f)
        var n = 0
        for (i in 0 until minOf(t, f0.size)) {
            if (f0[i] > 0f) continue
            val o = i * ed
            if (o + ed > phone.size || o + ed > raw.size) break
            for (j in 0 until ed) phone[o + j] = phone[o + j] * w + raw[o + j] * (1f - w)
            n++
        }
        return n
    }
}

/**
 * float → float 线性重采样（绝对时间轴，与 RvcResampler.process 同算法、只差最后一步）。
 *
 * 为什么不用 RvcResampler.process：它返回 ShortArray（PCM16 @48k，含软削波），是为 writeRvcOutput
 * 的注入口设计的；引擎内部管线是 float（OutputSpscRing 是 FloatArray，见 AudioRingBuffers.kt），
 * 在 SOLA 拼接前量化成 PCM16 再转回 float 会丢精度、还会破坏淡化窗的连续性。
 * 故此处复刻 RvcResampler.kt:48-82 的绝对时间轴算法（ext[0]=上一块末样本、base=blockStart-1、
 * p=nextAbs 按 ratio 步进、线性插值），只省略 float→PCM16 的 clampToShort 一步。
 * 48k 角色不走本类（直通）；状态随引擎 start()/stop() 重置。
 */
internal class FloatResampler {
    private var nextAbs = 0.0
    private var blockStart = 0L
    private var prev = 0f
    private var hasPrev = false

    fun reset() { nextAbs = 0.0; blockStart = 0L; prev = 0f; hasPrev = false }

    fun process(src: FloatArray, srcRate: Int): FloatArray {
        if (src.isEmpty()) return FloatArray(0)
        if (srcRate == 48000) {
            blockStart += src.size
            prev = src[src.size - 1]
            hasPrev = true
            return src.copyOf()
        }
        val ratio = srcRate.toDouble() / 48000
        val n = src.size
        val ext = FloatArray(n + 1)
        ext[0] = if (hasPrev) prev else src[0]
        System.arraycopy(src, 0, ext, 1, n)
        val base = blockStart - 1
        val tmp = FloatArray((n / ratio).toInt().coerceAtLeast(0) + 2)
        var count = 0
        var p = nextAbs
        while (true) {
            val rel = p - base
            if (rel < 0) { p += ratio; continue }
            val i = rel.toInt()
            if (i + 1 >= ext.size) break
            val frac = (rel - i).toFloat()
            tmp[count++] = ext[i] + (ext[i + 1] - ext[i]) * frac
            p += ratio
        }
        nextAbs = p
        blockStart += n
        prev = src[n - 1]
        hasPrev = true
        return if (count == tmp.size) tmp else tmp.copyOf(count)
    }
}

/**
 * 原生流式 RVC 推理引擎（MicMask LiveRvc 的 WhaleVC 形态）。
 *
 * 数据流（48k 端到端）：
 *   AppAudioPreview 推理线程 --(每 hop 一次 BLOCK_S 采样 @48k)--> submitHop()
 *     → history（NativeCaptureWindow，WIN48=48,960）→ featExec：门限 → 下变频 → HuBERT → F0
 *     → synExec：runNetG（ORT 整图 / QNN EP 整图）→ 相位累进 → SOLA/固定淡化 emit
 *     → onOutput(ShortArray @48k) → AppAudioPreview OutputSpscRing → 播放线程 → AudioTrack + writeRvcOutput
 *
 * 线程模型：featExec 与 synExec 各一条单线程执行器（MicMask LiveRvc.kt:532-535 同构）；
 * serial=true 时特征线程等合成线程做完才接下一块（CountDownLatch，MicMask submit 同款）。
 * 引擎内部不碰 AudioRecord/AudioTrack/注入，不开写线程。
 */
internal fun resolveHubertDim(
    netGEmb: Int,
    availableOutputs: Map<String, Int>,
    hasV1HeadFile: Boolean,
): Int = when {
    netGEmb == 256 && hasV1HeadFile -> 256
    netGEmb == 256 && availableOutputs["feat9"] == 256 -> 256
    netGEmb == 768 && availableOutputs["feat"] == 768 -> 768
    else -> throw NativeEngineException(
        if (netGEmb == 256) "v1 角色需要 HuBERT feat9 256维输出或 hubert-feat9-v1.onnx 特征头"
        else "生成器 phone 维 $netGEmb 与 HuBERT 可用输出 $availableOutputs 不匹配"
    )
}

class NativeRvcEngine(
    private val config: NativeEngineConfig,
    private val filesDir: File,
    /** 合成出的 PCM（@48k，float）交给调用方（AppAudioPreview 的 OutputSpscRing）。只在 synExec 线程内调用。 */
    private val onOutput: (FloatArray) -> Unit,
    /** 状态/错误文案（UI 可直接展示；不得把原始堆栈直接展示给用户）。 */
    private val onStatus: (String) -> Unit,
) {
    companion object {
        const val TAG = "WhaleNativeRvc"
        const val SR = 48000
        const val T = 100                 // 流式窗口帧数（10 ms/帧）
        const val UPP = SR / 100          // 480
        const val XF_FR = 5               // 交叉淡化帧数（50 ms）
        const val WIN48 = (T * UPP) + 960 // 1.02 s @48k（让 HuBERT 正好出 50 帧）
        const val GATE_DB = -60f
        const val GATE_MAX = -40f
        const val GATE_HOLD = 2
        const val FEAT_THREADS = 3
        const val SYN_THREADS = 4
        /** 重叠区采样数 XF = XF_FR × UPP = 2400（50 ms）。 */
        const val XF = XF_FR * UPP
        /** HuBERT 输入采样数 WIN48/3 = 16320。 */
        const val HUBERT_IN = WIN48 / 3
    }

    @Volatile var running = false
        private set
    @Volatile var lastFeatMs = 0L; private set
    @Volatile var lastSynMs = 0L; private set
    @Volatile var lastLagMs = 0L; private set
    @Volatile var lagP50Ms = 0L; private set
    @Volatile var inferenceBlockMs = 0L; private set
    private val lagMedianScratch = LongArray(30)
    @Volatile var dropped = 0L; private set
    @Volatile var gated = 0L; private set
    @Volatile var backendInUse: String = "ORT"; private set

    private lateinit var role: StreamQdqRole
    private lateinit var env: OrtEnvironment
    private var hubert: OrtSession? = null
    private var f0Session: OrtSession? = null
    private var netGOrt: OrtSession? = null
    private var netGQnn: OrtSession? = null
    private var hubertEmb = 768
    private var netGEmb = 768
    private var index: FaissIvfIndex? = null
    private var f0KindInUse = 0

    private val history = NativeCaptureWindow(WIN48)
    private val decimator = LiveDecimator()
    private val floatResampler = FloatResampler()
    private val streamMel = NativeMel.Sliding()
    private val speechGate = NativeSpeechGate(SR / 200, GATE_HOLD)
    private val blockOrder = NativeBlockOrder()
    private val sola = NativeSola()
    private val fadeIn = FloatArray(XF) { i -> (0.5 - 0.5 * cos(PI * (i + 0.5) / XF)).toFloat() }
    private var prevTail: FloatArray? = null
    @Volatile private var phAcc = 0f
    @Volatile private var ph0Now = 0f

    @Volatile private var workerCpuIds: List<Int> = emptyList()
    private val featExec = Executors.newSingleThreadExecutor { r ->
        Thread({ boost(); AndroidCpuPin.pinCurrentThread(workerCpuIds); r.run() }, "whale-feat")
    }
    private val synExec = Executors.newSingleThreadExecutor { r ->
        Thread({ boost(); AndroidCpuPin.pinCurrentThread(workerCpuIds); r.run() }, "whale-syn")
    }
    private fun boost() {
        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }
            .onFailure { runCatching { Process.setThreadPriority(-10) } }
    }

    private var effF = FEAT_THREADS
    private var effS = SYN_THREADS
    private var serial = false
    private var blkSeq = 0L
    private var lastOverWarn = 0L
    private var qnnBroken = false
    private var qnnCtx: NativeQnn.QnnContext? = null

    // ---- 滚动统计（最近 30 块）与 20 块汇总（MicMask LiveRvc.kt:609-660 record/perf 的结构移植） ----
    private val wWork = ArrayDeque<Long>()
    private val wFeat = ArrayDeque<Long>()
    private val wSyn = ArrayDeque<Long>()
    private val wLag = ArrayDeque<Long>()
    private var nBlocks = 0L
    private var nOver = 0L
    private val stFeat = ArrayList<Long>()
    private val stSyn = ArrayList<Long>()
    private val stLag = ArrayList<Long>()

    private fun pct(a: List<Long>, p: Double): Long {
        if (a.isEmpty()) return 0
        val s = a.sorted()
        val idx = ((p * (s.size - 1)).toInt()).coerceIn(0, s.size - 1)
        return s[idx]
    }

    /** 给 UI 状态行：blk 块长 / feat syn lag 中位 / fp95 sp95 lp95 / over 超预算块 / n 推理块 / drop 丢块 / gated 静音块。 */
    @Synchronized
    fun perf(): String {
        val blockMs = config.tier.blockMs
        if (wLag.isEmpty()) return "blk:$blockMs;n:0;gated:$gated;drop:$dropped;backend:$backendInUse"
        return "blk:$blockMs;feat:${pct(wFeat.toList(), .5)};syn:${pct(wSyn.toList(), .5)};lag:${pct(wLag.toList(), .5)};" +
            "fp95:${pct(wFeat.toList(), .95)};sp95:${pct(wSyn.toList(), .95)};lp95:${pct(wLag.toList(), .95)};" +
            "work:${pct(wWork.toList(), .5)};over:$nOver;n:$nBlocks;drop:$dropped;gated:$gated;backend:$backendInUse"
    }

    @Synchronized
    private fun record(feat: Long, syn: Long, lag: Long, blockMs: Int, work: Long) {
        inferenceBlockMs = work.coerceAtLeast(0L)
        wWork.addLast(work); wFeat.addLast(feat); wSyn.addLast(syn); wLag.addLast(lag)
        while (wLag.size > 30) { wWork.removeFirst(); wFeat.removeFirst(); wSyn.removeFirst(); wLag.removeFirst() }
        var medianCount = 0
        for (v in wLag) lagMedianScratch[medianCount++] = v
        for (i in 1 until medianCount) {
            val key = lagMedianScratch[i]; var j = i - 1
            while (j >= 0 && lagMedianScratch[j] > key) { lagMedianScratch[j + 1] = lagMedianScratch[j]; j-- }
            lagMedianScratch[j + 1] = key
        }
        if (medianCount > 0) lagP50Ms = lagMedianScratch[medianCount / 2]
        nBlocks++; if (work > blockMs) nOver++
        stFeat.add(feat); stSyn.add(syn); stLag.add(lag)
        if (stLag.size >= 20) {
            Log.i(TAG, "native 汇总(20块) 特征 p50=${pct(stFeat, .5)} p95=${pct(stFeat, .95)} max=${stFeat.max()}ms | " +
                "合成 p50=${pct(stSyn, .5)} p95=${pct(stSyn, .95)} max=${stSyn.max()}ms | " +
                "就绪到推送 p50=${pct(stLag, .5)} p95=${pct(stLag, .95)}ms | 预算 ${blockMs}ms | " +
                "丢块累计 $dropped 静音块累计 $gated | 后端 $backendInUse")
            stFeat.clear(); stSyn.clear(); stLag.clear()
        }
    }

    private fun sessionOptions(threads: Int, feature: Boolean = false) = OrtSession.SessionOptions().apply {
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        setIntraOpNumThreads(threads)
        setInterOpNumThreads(1)
        // Let intra-op workers sleep between Run calls to avoid idle CPU use.
        // Eligible CPUs also constrain ORT worker pools when the runtime supports this option.
        addConfigEntry("session.intra_op.allow_spinning", "0")
        CpuPin.ortThreadAffinities(threads, workerCpuIds, startOffset = if (feature) 0 else 1)?.let {
            addConfigEntry("session.intra_op_thread_affinities", it)
        }
    }

    /**
     * 特征/合成线程数自适应（MicMask LiveRvc.kt:416-466 effThreads 的预算表移植，去掉 CpuPin/绑核部分）：
     * 显式配置（featThreads/synThreads 非 0）照用，合计超可用核数时只记警告；
     * 0=自适应时按可用核数查表：≥7→3/4，6→3/3，5→2/3，4→2/2，3→1/2，否则 1/1。
     */
    private fun effThreads() {
        val logicalCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val bigCores = CpuTopology.bigCoreIds(CpuTopology.readOnlineCores())
        val plan = DeviceTierAutoTuner.recommend(
            logicalCores = logicalCores,
            bigCoreIds = bigCores,
            requestedFeatureThreads = config.featThreads,
            requestedSynthThreads = config.synThreads,
            requestedSerial = config.serial,
        )
        workerCpuIds = plan.bigCoreIds
        effF = plan.featureThreads
        effS = plan.synthThreads
        serial = plan.serial
        val topologyCount = if (plan.bigCoreIds.isEmpty()) logicalCores else plan.bigCoreIds.size
        Log.i(TAG, "线程自适应：logical=$logicalCores big=${plan.bigCoreIds} → 特征/合成 $effF/$effS serial=$serial")
        if ((config.featThreads != 0 || config.synThreads != 0) && plan.totalThreads > topologyCount) {
            Log.w(TAG, "手动并行线程 $effF/$effS 合计超过可用性能核 $topologyCount，照用手动设置")
        }
    }

    /**
     * 启动引擎（同步建会话，须在后台线程调用，不得在主线程调）。
     * 失败抛 NativeEngineException / StreamQdqRoleException，调用方据此停 AudioRecord 并报状态；
     * 已建好的会话在失败路径里全部关闭，不留半启动的引擎。
     */
    @Throws(NativeEngineException::class, StreamQdqRoleException::class)
    fun start() {
        check(!running) { "引擎已在运行" }
        effThreads()
        role = StreamQdqRole.open(config.roleDir)
        val store = config.modelStore
        val hubertFile = store.resolveHubert(filesDir)
            ?: throw NativeEngineException("缺少 HuBERT 特征模型（hubert.onnx），请前往「设置 → 原生引擎基础模型」下载或本地导入")
        val rmvpeFile = store.resolveRmvpe(filesDir)
            ?: throw NativeEngineException("缺少 RMVPE 音高模型（rmvpe.onnx），请前往「设置 → 原生引擎基础模型」下载或本地导入")
        val genFile = role.generatorFor(config.tier)
        try {
            env = OrtEnvironment.getEnvironment()
            // Load the generator first: its phone input dimension determines RVC v1/v2 feature selection.
            val genForUse = if (config.phaseLock) PhaseLock.prepare(genFile) ?: genFile else genFile
            netGOrt = NativeOrtLoad.create(env, genForUse) { sessionOptions(effS) }
            netGEmb = HubertFeature.embOf(netGOrt!!)

            val hubertSession = NativeOrtLoad.create(env, hubertFile) { sessionOptions(effF, true) }
            hubert = hubertSession
            val availableOutputs = hubertSession.outputInfo.mapNotNull { (name, node) ->
                val dims = (node.info as? TensorInfo)?.shape
                val dimension = dims?.getOrNull(2)?.toInt()
                if (dimension != null && dimension > 0) name to dimension else null
            }.toMap()
            val v1Head = if (netGEmb == 256) store.resolveHubertV1Head(filesDir) else null
            hubertEmb = resolveHubertDim(netGEmb, availableOutputs, v1Head != null)
            hubert = hubertSession
            if (netGEmb == 256 && v1Head != null) {
                val headSession = NativeOrtLoad.create(env, v1Head) { sessionOptions(effF, true) }
                val headDim = HubertFeature.embOf(headSession)
                if (headDim != 256) {
                    runCatching { headSession.closeOwned() }
                    runCatching { hubertSession.closeOwned() }
                    throw NativeEngineException("hubert-feat9-v1.onnx 输出维 $headDim 不等于 v1 要求的 256")
                }
                hubert = headSession
                hubertSession.closeOwned()
            } else {
                // v1 can reuse hubert_dyn8's native feat9[1,T,256] output when no separate head exists.
                hubert = hubertSession
            }
            // 音高会话：要 FCPE 但文件缺失或加载失败时退回 RMVPE 并记警告（MicMask LiveRvc.kt:2201-2228 openF0 同款）。
            f0KindInUse = config.f0Kind
            f0Session = openF0(config.f0Kind, rmvpeFile, store)
            // 检索索引：失败只记警告并跳过（MicMask LiveRvc.kt:486-489 同款：无索引降级，不阻断变声）。
            index = role.indexBin?.let { file ->
                runCatching { FaissIvfIndex.load(file, netGEmb) }.onFailure {
                    Log.w(TAG, "live 检索索引已跳过：${it.message}")
                    onStatus("检索索引已跳过（${it.message}），继续变声")
                }.getOrNull()
            }
            // QNN EP 整图会话（仅 backend=QNN 时尝试；任何失败都回退 ORT，不抛错）。
            if (config.backend == NativeEngineConfig.BackendPreference.QNN) {
                qnnCtx = runCatching { NativeQnn.prepare(config) }.onFailure {
                    Log.w(TAG, "QNN EP 不可用，回退 ORT：${it.message}")
                    onStatus("NPU 不可用，已回退 CPU（${it.message}）")
                }.getOrNull()
                netGQnn = qnnCtx?.let { ctx ->
                    runCatching { NativeQnn.openSession(env, ctx, genForUse) { sessionOptions(effS) } }
                        .onFailure {
                            Log.w(TAG, "QNN EP 建会话失败，回退 ORT：${it.message}")
                            onStatus("NPU 建会话失败，已回退 CPU")
                            qnnCtx = null
                        }.getOrNull()
                }
                if (netGQnn != null) backendInUse = "QNN"
            }
            // 预热一次（弱噪声跑 hubert + f0，不输出；与 MicMask LiveRvc.kt:2128-2144 warmFeat 的首跑同构）。
            runCatching { warmFeat() }.onFailure { Log.w(TAG, "引擎预热失败（继续启动，首块可能较慢）", it) }
            history.clear()
            floatResampler.reset()
            prevTail = null
            phAcc = 0f
            sola.reset()
            speechGate.reset()
            running = true
            onStatus("原生引擎已启动（${config.tier}档 ${config.tier.blockMs}ms，后端 $backendInUse，特征 ${effF}线/合成 ${effS}线${if (serial) "·串行" else "·并行"}）")
            Log.i(TAG, "native start role=${role.vid} tier=${config.tier} backend=$backendInUse emb=$netGEmb sr=${role.sr} index=${index != null}")
        } catch (t: Throwable) {
            closeSessions()
            if (t is NativeEngineException || t is StreamQdqRoleException) throw t
            throw NativeEngineException("原生引擎启动失败：${t.message}", t)
        }
    }

    /** 加载音高会话：要 FCPE 但文件缺失或加载失败时退回 RMVPE 并记警告。 */
    private fun openF0(want: Int, rmvpeFile: File, store: NativeModelStore): OrtSession {
        if (want == 1) {
            val r = runCatching {
                val fcpeFile = store.resolveFcpe(filesDir)
                    ?: throw IllegalStateException("没有 fcpe.onnx（未下载，或下载后还没重新开始变声）")
                NativeOrtLoad.create(env, fcpeFile) { sessionOptions(effF, true) }
            }
            r.getOrNull()?.let { return it }
            Log.w(TAG, "live FCPE 不可用（${r.exceptionOrNull()?.message}），用 RMVPE")
            onStatus("FCPE 不可用，已回退 RMVPE")
        }
        return NativeOrtLoad.create(env, rmvpeFile) { sessionOptions(effF, true) }
    }

    /** 变声中切换音高算法：后台线程建新会话，再到特征线程上换掉旧的并测速（不停流、不重载 HuBERT / 合成器）。 */
    fun swapF0Async(want: Int) {
        if (!running || want !in 0..1 || want == f0KindInUse) return
        Thread({
            var made: OrtSession? = null
            try {
                val rmvpeFile = config.modelStore.resolveRmvpe(filesDir) ?: return@Thread
                val nf = openF0(want, rmvpeFile, config.modelStore)
                made = nf
                featExec.execute {
                    if (!running) { runCatching { nf.closeOwned() }; return@execute }
                    val old = f0Session
                    f0Session = nf
                    f0KindInUse = want
                    runCatching { old?.closeOwned() }
                    runCatching {
                        val z = java.util.Random(7).let { r -> FloatArray(HUBERT_IN) { (r.nextFloat() - 0.5f) * 0.01f } }
                        runF0(z)
                        Log.i(TAG, "live 音高算法热切换 → ${if (want == 1) "FCPE" else "RMVPE"}")
                    }.onFailure { Log.e(TAG, "live 音高算法热切换后测速失败", it) }
                }
            } catch (t: Throwable) {
                made?.let { m -> if (f0Session !== m) runCatching { m.closeOwned() } }
                Log.e(TAG, "live 音高算法热切换失败（保留 ${if (f0KindInUse == 1) "FCPE" else "RMVPE"}）", t)
            }
        }, "whale-f0swap").apply { isDaemon = true; start() }
    }

    /** 特征模型预热：弱噪声跑 hubert + rmvpe（不输出）一次，逼出 ORT 内核初始化与 .ort 缓存生成。 */
    private fun warmFeat() {
        val z = java.util.Random(7).let { r -> FloatArray(HUBERT_IN) { (r.nextFloat() - 0.5f) * 0.01f } }
        val hub = HubertFeature(env, hubert!!, effF)
        val a16 = decimator.process(FloatArray(WIN48) { 0f }, 0)
        hub.runHubert(a16, null, 0f, hubertEmb)
        runF0(z)
    }

    /**
     * 每 hop 调一次（由 AppAudioPreview 的推理线程调，见 §3.2）。
     * @param pcm48 一 hop 的 float PCM @48k（长度 == tier.blockSamples；不足时调用方先补齐，不得传短块）。
     * @param tAvail 该 hop 凑齐的时刻（elapsedRealtimeNanos，用于 lag 统计）。
     */
    fun submitHop(pcm48: FloatArray, tAvail: Long) {
        if (!running) return
        require(pcm48.size == config.tier.blockSamples) { "submitHop 须整 hop 传入：${pcm48.size} != ${config.tier.blockSamples}" }
        val block = blockOrder.tryAcquire(pcm48.size, 3)
        if (block == null) {
            dropped++
            return
        }
        history.append(pcm48)
        val win48 = history.snapshot()
        val id = ++blkSeq
        val adv = pcm48.size
        try {
            featExec.execute {
                var synEnqueued = false
            try {
                val serialBlock = serial
                val t0 = System.nanoTime()
                // 门限用原声判断（推理用同一窗口；本引擎无输入降噪，RNNoise 已在 AppAudioPreview 侧做过）。
                val decision = speechGate.inspect(win48, pcm48.size, config.gateDb)
                val zeroTail = decision == NativeSpeechGate.Decision.TAIL && hasZeroTail(win48, pcm48.size, XF)
                if (decision == NativeSpeechGate.Decision.QUIET || zeroTail) {
                    gated++
                    if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "native 块#$id 静音（${"%.0f".format(speechGate.peakDb)}dB < ${config.gateDb}）跳过推理 gate=$decision zeroTail=$zeroTail")
                    emitSilence(block, tAvail, t0)
                    return@execute
                }
                val tH = System.nanoTime()
                val a16 = decimator.process(win48, adv)
                val tR = System.nanoTime()
                val hub = HubertFeature(env, hubert!!, effF)
                val keepRaw = index != null && config.indexRate > 0.01f && config.protect < 0.5f
                val hubOut = hub.runHubert(a16, index, config.indexRate, dimension = hubertEmb, keepRaw = keepRaw)
                val phone = hubOut.phone
                val idxMs = hubOut.indexMs
                val tE = System.nanoTime()
                val f0All = runF0(a16, if (adv % 3 == 0) adv / 3 else 0)
                check(f0All.isNotEmpty() && f0All.all { it.isFinite() && it >= 0f }) { "基频输出无效" }
                // phone 第 i 帧与 f0[i]（= f0All[i+1]）对应；清音帧按 protect 混回未检索的原特征（与文件变声同口径）。
                val f0 = FloatArray(T) { i -> f0All[minOf(i + 1, f0All.size - 1)] }
                hubOut.raw?.let { NativeProtect.applyFlat(phone, it, hubertEmb, T, f0, config.protect) }
                val (pitch, pitchf) = Rmvpe.f0ToPitch(f0, config.pitchShift)
                lastFeatMs = (System.nanoTime() - t0) / 1_000_000
                val featMs = lastFeatMs
                val tQ = System.nanoTime()
                // 串行：等这块合成完，featExec 才接下一块，两段不同时抢大核
                val done = if (serialBlock) CountDownLatch(1) else null
                synExec.execute {
                    try {
                        val t1 = System.nanoTime()
                        val pl = config.phaseLock; if (pl) ph0Now = phAcc
                        val yRaw = runNetG(phone, pitch, pitchf)
                        val y = fitOutput(yRaw, config.tier.len * role.outUpp)
                        if (pl) {
                            // 相位累进覆盖本块实际播出的 BLOCK 帧（窗口帧 T-BLOCK-XF_FR .. T-XF_FR-1；
                            // 与 MicMask 的 o = T - y.size/UPP 同款，只是此处 y 尚未过 CUT，故直接用档位算）。
                            var a = phAcc.toDouble()
                            val o = T - config.tier.block - XF_FR
                            for (j in 0 until config.tier.block) {
                                val r = pitchf[o + j] / 100.0 + 0.5
                                a += r - Math.floor(r) - 0.5
                            }
                            phAcc = (a - Math.floor(a)).toFloat()
                        }
                        val t2 = System.nanoTime()
                        lastSynMs = (t2 - t1) / 1_000_000
                        emit(y)
                        val t3 = System.nanoTime()
                        val lag = (t3 - tAvail) / 1_000_000
                        val slow = if (serialBlock) featMs + lastSynMs else maxOf(featMs, lastSynMs)
                        val blockMs = config.tier.blockMs
                        val nowW = System.currentTimeMillis()
                        if ((slow > blockMs || lag > blockMs * 2) && nowW - lastOverWarn > 5000) {
                            lastOverWarn = nowW
                            if (slow > blockMs) Log.w(TAG, "native 块#$id 吞吐超预算：${if (serialBlock) "特征+合成" else if (featMs >= lastSynMs) "特征" else "合成"} ${slow}ms > 块长 ${blockMs}ms，会积压/断音")
                            else Log.w(TAG, "native 块#$id 延迟偏高：就绪到推送 ${lag}ms（块长 ${blockMs}ms）")
                        }
                        lastLagMs = lag
                        record(featMs, lastSynMs, lag, blockMs, slow)
                        if (Log.isLoggable(TAG, Log.DEBUG)) {
                            Log.d(TAG, "native 块#$id hubert=${(tR - tH) / 1_000_000}${if (idxMs > 0) "(检索 $idxMs)" else ""} " +
                                "f0=${(tE - tR) / 1_000_000} 特征=${featMs} 排队=${(t1 - tQ) / 1_000_000} 合成=$lastSynMs " +
                                "推送=${(t3 - t2) / 1_000_000} 就绪到推送=${lag}ms 在途=${blockOrder.pending} blockMs=$blockMs gate=$decision")
                        }
                    } catch (t: Throwable) {
                        Log.e(TAG, "native 合成失败", t)
                        onStatus("合成失败：${t.message}（本块已补静音）")
                        emit(FloatArray(config.tier.len * role.outUpp))
                    } finally { blockOrder.finish(); done?.countDown() }
                }
                synEnqueued = true
                done?.let { runCatching { it.await() } }
            } catch (t: Throwable) {
                if (NativeFailurePolicy.suppressFeatureFailure(running, t is java.util.concurrent.RejectedExecutionException)) {
                    Log.d(TAG, "native feature task ended during stop", t)
                    if (!synEnqueued) runCatching { blockOrder.finish() }
                } else {
                    Log.e(TAG, "native 特征失败", t)
                    onStatus("特征失败：${t.message}（本块已补静音）")
                    // 只有合成任务尚未入队时才由这里补静音；已入队时名额归合成任务的 finally 释放。
                    if (!synEnqueued) emitSilence(block, tAvail)
                }
            }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            runCatching { blockOrder.finish() }
        }
    }

    /** 音高：按当前音高会话走 RMVPE 或 FCPE，输出同为 100 帧/秒的 f0（Hz，0 = 清音），1.02 s 窗口 103 帧。 */
    private fun runF0(x16: FloatArray, advance: Int = 0): FloatArray {
        val s = f0Session ?: throw NativeEngineException("音高会话未建立")
        return if (f0KindInUse == 1) runFcpe(s, x16) else runRmvpe(s, x16, advance)
    }

    /** FCPE：Slaney log-mel [1,T,128] → salience [1,T,360] → local_argmax（阈值 0.006）。 */
    private fun runFcpe(s: OrtSession, x16: FloatArray): FloatArray {
        val mel = FcpeMel.logMel(x16)
        val t = FcpeMel.frames(x16.size)
        OnnxTensor.createTensor(env, NativeFeatureInput.fill(mel), longArrayOf(1, t.toLong(), FcpeMel.N_MELS.toLong())).use { tin ->
            s.run(mapOf(s.inputNames.first() to tin)).use { res ->
                val o = res.get(0) as OnnxTensor
                val sh = (o.info as TensorInfo).shape
                val tt = sh[1].toInt(); val d = sh[2].toInt()
                val all = FloatArray(tt * d); o.floatBuffer.get(all)
                return Fcpe.decode(all, tt)
            }
        }
    }

    /** RMVPE：HTK log-mel [1,128,T] → salience [1,T,360] → decode（阈值 0.03）；advance>0 时用 Sliding 复用。 */
    private fun runRmvpe(s: OrtSession, x16: FloatArray, advance: Int = 0): FloatArray {
        val mel = if (advance > 0) streamMel.logMel(x16, advance) else NativeMel.logMel(x16)
        val nMels = mel.size
        val frames = mel[0].size
        val (flat, total) = Rmvpe.padMel(mel)
        val name = s.inputNames.first()
        OnnxTensor.createTensor(env, NativeFeatureInput.fill(flat), longArrayOf(1, nMels.toLong(), total.toLong())).use { tin ->
            s.run(mapOf(name to tin)).use { res ->
                val o = res.get(0) as OnnxTensor
                val d = (o.info as TensorInfo).shape[2].toInt()
                val all = o.floatBuffer.takeCopiedFloats()
                require(all.size.toLong() >= total.toLong() * d) { "RMVPE 输出长度不足" }
                return Rmvpe.decode(all, frames, d)
            }
        }
    }

    /**
     * 合成：QNN EP 整图优先（未损坏时），失败即在本块回退 ORT 整图并记 qnnBroken（之后所有块直接走 ORT）。
     * 输出按名取 "audio"（ORT Java 1.22 规则：get(String) 返回 Optional，必须 .orElse(null)）；
     * 按名取不到时回退按序取第 0 个输出（与 MicMask runOrt 的 res.get(0) 同款）。
     */
    private fun runNetG(phone: FloatArray, pitch: LongArray, pitchf: FloatArray): FloatArray {
        val qnn = netGQnn
        if (qnn != null && !qnnBroken) {
            try {
                return runOrt(qnn, phone, pitch, pitchf).also { backendInUse = "QNN" }
            } catch (t: Throwable) {
                qnnBroken = true
                backendInUse = "ORT"
                Log.e(TAG, "QNN EP 合成失败，回退 ORT 整图", t)
                onStatus("NPU 合成失败，已回退 CPU（本块走 CPU）")
            }
        }
        return runOrt(netGOrt ?: throw NativeEngineException("生成器会话未建立"), phone, pitch, pitchf)
    }

    private fun runOrt(s: OrtSession, phone: FloatArray, pitch: LongArray, pitchf: FloatArray): FloatArray {
        withStreamResult(s, phone, pitch, pitchf) { res ->
            val tensor = (res.get("audio").orElse(null) as? OnnxTensor)
                ?: (res.get(0) as? OnnxTensor)
                ?: throw NativeEngineException("生成器无输出（既无 audio 也无第 0 输出）")
            val y = tensor.floatBuffer.takeCopiedFloats()
            checkWave(y, null)
            return y
        }
    }

    /** 生成器输出长度对齐：期望 len×outUpp（标准档 35×480=16,800 @48k）；长了截断，短了补零并记日志。 */
    private fun fitOutput(y: FloatArray, expected: Int): FloatArray {
        if (y.size == expected) return y
        Log.w(TAG, "生成器输出长度 ${y.size} 与期望 $expected 不符，已对齐（长截断/短补零）")
        return if (y.size > expected) y.copyOf(expected) else y.copyOf(expected)
    }

    /** 波形校验：非空、全部有限；expected 非空时长度也须一致。 */
    private fun checkWave(y: FloatArray, expected: Int?) {
        check(y.isNotEmpty() && y.all { it.isFinite() }) { "合成输出长度或数值异常" }
        if (expected != null) check(y.size == expected) { "合成输出长度 ${y.size} 与期望 $expected 不符" }
    }

    private inline fun <R> withStreamResult(s: OrtSession, phone: FloatArray, pitch: LongArray,
            pitchf: FloatArray, read: (OrtSession.Result) -> R): R {
        val buf = RvcSynthInputs.fill(phone, pitch, pitchf)
        val frames = longArrayOf(1, T.toLong())
        OnnxTensor.createTensor(env, buf.phone, longArrayOf(1, T.toLong(), (phone.size / T).toLong())).use { a ->
            OnnxTensor.createTensor(env, buf.pitch, frames).use { b ->
                OnnxTensor.createTensor(env, buf.pitchf, frames).use { c ->
                    return s.run(withPh0(s, mapOf("phone" to a, "pitch" to b, "pitchf" to c), ph0Now)).use(read)
                }
            }
        }
    }

    /**
     * 相位锁定输入：会话声明了 ph0 输入时才附加 ph0[1,1,1]（单位：周，当前累进相位）；
     * 未声明时原样返回。张量按线程缓存复用（MicMask LiveRvc.kt:143-150 withPh0 同款；
     * 每个线程一个直接内存张量，推理在合成线程里串行，改 buffer 即改值，不每块新建；
     * 这里的小张量随 GC 释放，不单独关闭）。
     */
    private val phLocal = ThreadLocal<Pair<java.nio.FloatBuffer, OnnxTensor>>()
    private fun withPh0(s: OrtSession, m: Map<String, OnnxTensor>, ph: Float): Map<String, OnnxTensor> {
        if (PhaseLock.INPUT !in s.inputNames) return m
        val p = phLocal.get() ?: run {
            val b = java.nio.ByteBuffer.allocateDirect(4).order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer()
            (b to OnnxTensor.createTensor(env, b, longArrayOf(1, 1, 1))).also { phLocal.set(it) }
        }
        p.first.put(0, ph)
        return m + (PhaseLock.INPUT to p.second)
    }

    /**
     * 拼接并播出：SOLA2（固定 hop 长度，默认关闭）或固定 50 ms 余弦淡化（默认）；非 48k 角色先经 FloatResampler 对齐到 48k 后交 onOutput。
     * @return 播出的 float 采样数，始终恒等于 BLOCK_S。
     */
    private fun emit(y: FloatArray): Int {
        if (!running) return 0
        val blockSamples = config.tier.blockSamples
        // 角色 sr != 48k 时先把生成器输出重采样到 48k（FloatResampler，与 RvcResampler 同绝对时间轴算法，
        //  float 进 float 出；RvcResampler.process 返回 ShortArray，不可用于 float 管线，见 FloatResampler 注释）。
        // 重采样后长度恒为 tier.len×480（40k 角色：14,000×48/40=16,800；32k：11,200×48/32=16,800）。
        val y48 = if (role.sr == SR) y else floatResampler.process(y, role.sr)
        // 高级档（CUT=5）：丢掉输出最前面 CUT 帧（输出与窗口末端对齐，丢的是最旧的部分；MicMask LiveRvc.kt:95 同款）。
        // 标准/省电档 CUT=0，不丢。丢完后长度恒为 BLOCK_S + XF（高级：16,800−2,400=14,400=12,000+2,400）。
        val cutSamples = config.tier.cut * UPP
        val yCut = if (cutSamples > 0) {
            require(y48.size > cutSamples) { "生成器输出 ${y48.size} 短于 CUT $cutSamples" }
            y48.copyOfRange(cutSamples, y48.size)
        } else y48
        val yFit = fitOutput(yCut, blockSamples + XF)
        val tail = prevTail
        val spliced = when {
            config.splice == NativeEngineConfig.SpliceMode.SOLA -> sola.splice(tail, yFit, blockSamples)
            tail == null -> NativeSola.Spliced(
                yFit.copyOfRange(0, blockSamples),
                yFit.copyOfRange(blockSamples, blockSamples + XF),
                0,
            )
            else -> sola.fixedFade(tail, yFit, blockSamples, fadeIn)
        }
        prevTail = spliced.nextTail
        onOutput(spliced.pcm)
        return spliced.pcm.size
    }

    /**
     * 静音块：经合成线程送出（MicMask LiveRvc.kt:1903-1927 emitSilence 同款路由）。
     * 必须走 synExec，不能在特征线程直接调 onOutput：OutputSpscRing 是单生产者环，
     * 生产者只能是合成线程；特征线程与合成线程同时写会破坏 SPSC 的单写者假设。
     * 与 MicMask 的区别：M3 不按上一块的 lag 配速等待（MicMask 的 silencePaceCredit 依赖注入侧的
     * BufferedIo 节拍，WhaleVC 的播放线程已按 AudioTrack 20 ms 节拍取数，静音块直接交出）；
     * 该差异须真机试听确认无“静音→说话时间轴跳变”（U-M3-12）。
     */
    private fun emitSilence(block: NativeBlockOrder.Block, tAvail: Long, t0: Long = System.nanoTime()) {
        try {
            synExec.execute {
                try {
                    if (!running) return@execute
                    onOutput(FloatArray(config.tier.blockSamples))
                    val lag = (System.nanoTime() - tAvail) / 1_000_000
                    lastLagMs = lag
                } finally {
                    blockOrder.finish()
                }
            }
        } catch (t: Throwable) {
            // 执行器已停：直接放行名额，不再补静音。
            runCatching { blockOrder.finish() }
            Log.w(TAG, "native 静音块投递失败（引擎已停）", t)
        }
    }

    private val closeScheduled = AtomicBoolean(false)
    private fun closeSessionsWhenWorkersExit() {
        if (featExec.isTerminated && synExec.isTerminated) { closeSessions(); return }
        if (!closeScheduled.compareAndSet(false, true)) return
        Thread({
            var interrupted = false
            while (!featExec.isTerminated || !synExec.isTerminated) {
                try {
                    featExec.awaitTermination(1, TimeUnit.SECONDS)
                    synExec.awaitTermination(1, TimeUnit.SECONDS)
                } catch (_: InterruptedException) {
                    interrupted = true
                }
            }
            closeSessions()
            if (interrupted) Thread.currentThread().interrupt()
        }, "whale-native-close").apply { isDaemon = true; start() }
    }

    /** 停止引擎：中断两个执行器，等会话调用真正退出后关 owned sessions；进程级 ORT Environment 不归本引擎所有。 */
    fun stop(silent: Boolean = false) {
        if (!running) {
            featExec.shutdownNow()
            synExec.shutdownNow()
            closeSessionsWhenWorkersExit()
            return
        }
        running = false
        featExec.shutdownNow()
        synExec.shutdownNow()
        closeSessionsWhenWorkersExit()
        if (NativeFailurePolicy.shouldReportStop(silent)) onStatus("原生引擎已停止")
        Log.i(TAG, "native stop blocks=$nBlocks dropped=$dropped gated=$gated")
    }

    private fun closeSessions() {
        runCatching { hubert?.closeOwned() }
        runCatching { f0Session?.closeOwned() }
        runCatching { netGOrt?.closeOwned() }
        runCatching { netGQnn?.closeOwned() }
        hubert = null; f0Session = null; netGOrt = null; netGQnn = null
    }

    /**
     * 不移植清单（有意为之，理由逐条）：
     *  - CpuPin 亲和性（MicMask 的 affinity.*）：WhaleVC 没有 CpuPin 类；M3 用线程优先级（boost()，URGENT_AUDIO/-10）
     *    与 effThreads() 的核数查表代替。绑核是 M3b 项（U-M3-10）。
     *  - PerfHint（ADPF）：MicMask 的 hint 依赖 shell 侧 InjectorService 设 Context 提供者；WhaleVC 的三线程骨架
     *    已有自己的 PerformanceHintManager 接线（AppAudioPreview.kt 的 adpf 逻辑），M3 不另起一套。
     *  - 声纹门（spk/SpeakerGate）：MicMask 的说话人验证模块，WhaleVC 无对应物；M3 不引入新模型依赖。
     *  - RvcTuning 测速与自动降档：M3 的档位是静态配置；首次测速 + 跟不上自动降档是 M3b 项（U-M3-11）。
     *  - TierBoundary 换档试用：换档须停引擎重建（配置不可变）；运行中换档是 M3b 项。
     *  - 共振峰 PSOLA（post()）与响度跟随：MicMask 的后处理，默认关闭；M3 默认关闭且不移植（开关本身也不留——
     *    留开关不留实现不符合交付规范；需要时由 M3b 另起一包）。
     *  - 输入/输出 TorchGate 降噪：MicMask 的可选降噪，默认关闭；WhaleVC 的降噪差异化是 RNNoise（已保留在采集侧），
     *    M3 不再引入第二套降噪。
     *  - RvcBacklog 积压压缩与 Rvc27Admit 调度：MicMask 的输入上限与在途满丢弃策略；M3 用 NativeBlockOrder（容量 3）
     *    + InputSpscRing 的 skipOldest（AppAudioPreview.kt:1345）两层已有的丢弃机制，不再引入第三套。
     *  - targetWindow 统计：MicMask 的目标录音窗口小结，供传音协议用；WhaleVC 无传音协议，不移植。
     *  - VocoderSplit / NeonVocoder / QnnVocoder.writeGraph / QnnHubert.rewrite：分离声码器整条线是 M3b 项（见 §0.8）。
     */
}
