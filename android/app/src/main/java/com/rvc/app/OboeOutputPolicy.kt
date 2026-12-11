package com.rvc.app

/** Pure policy for the explicitly opted-in Oboe output experiment. */
internal object OboeOutputPolicy {
    const val PREFERENCE_KEY = "oboe_output_experiment_enabled"
    const val DEFAULT_ENABLED = false
    private const val MIN_AAUDIO_API = 26

    fun shouldAttempt(userEnabled: Boolean, apiLevel: Int, aecAvailable: Boolean): Boolean =
        userEnabled && apiLevel >= MIN_AAUDIO_API && aecAvailable

    fun shouldUseOboe(available: Boolean, started: Boolean, echoControlActive: Boolean): Boolean =
        available && started && echoControlActive

    fun shouldFallbackToAudioTrack(expectedSamples: Int, acceptedSamples: Int, oboeRunning: Boolean): Boolean =
        expectedSamples <= 0 || acceptedSamples != expectedSamples || !oboeRunning

    fun shouldStartAudioTrackAtPlaybackStart(oboeSelected: Boolean, oboeRunning: Boolean): Boolean =
        oboeSelected && !oboeRunning

    fun copyWithLocalGain(input: FloatArray, output: FloatArray, gain: Float, count: Int = input.size) {
        require(count in 0..input.size && count <= output.size)
        for (i in 0 until count) output[i] = input[i] * gain
    }
}
