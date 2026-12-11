package com.rvc.app

/** Pure data describing one preset under test; independent of Android engine initialization. */
data class SelfTestTarget(val preset: Int, val label: String)

/** Structured result: no string matching is permitted for the PASS decision. */
data class SelfTestReport(
    val passCount: Int,
    val totalCount: Int,
    val summary: String,
    val stageReached: Int,
) {
    val isFullPass: Boolean get() = totalCount > 0 && passCount == totalCount
    val isPartial: Boolean get() = passCount in 1 until totalCount
    val isFailure: Boolean get() = passCount == 0

    companion object {
        fun fromResults(
            targets: List<SelfTestTarget>,
            results: Map<Int, Double>,
            stageReached: Int,
            prefix: String = "",
        ): SelfTestReport {
            val toneConfirmed = stageReached > 0
            val passCount = targets.count { toneConfirmed && (results[it.preset] ?: Double.NEGATIVE_INFINITY) > RMS_THRESHOLD }
            val lines = targets.map { target ->
                val rms = results[target.preset]
                when {
                    rms == null -> "❌ ${target.label}：未返回探针结果"
                    rms == -1.0 -> "❌ ${target.label}：打不开录音端"
                    rms == -2.0 -> "❌ ${target.label}：录音异常"
                    rms > RMS_THRESHOLD && toneConfirmed -> "✅ ${target.label}：RMS=${"%.0f".format(rms)}"
                    rms > RMS_THRESHOLD -> "❌ ${target.label}：测试音未确认写入（RMS=${"%.0f".format(rms)}）"
                    else -> "❌ ${target.label}：RMS=${"%.0f".format(rms)}"
                }
            }
            val summary = buildList {
                if (prefix.isNotBlank()) add(prefix)
                addAll(lines)
                add("通过 $passCount/${targets.size} 类")
            }.joinToString("\n")
            val visibleStage = when {
                passCount == 0 -> 0
                targets.isNotEmpty() && passCount == targets.size -> 3
                else -> stageReached.coerceIn(0, 2)
            }
            return SelfTestReport(passCount, targets.size, summary, visibleStage)
        }
        const val RMS_THRESHOLD = 300.0
    }
}
