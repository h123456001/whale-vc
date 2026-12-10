package com.rvc.app.nativeengine

/** Guards model changes from racing the live capture stream. */
object DpdfExperimentPolicy {
    fun canChangeModel(previewRunning: Boolean): Boolean = !previewRunning

    fun canEnable(previewRunning: Boolean, modelVerified: Boolean): Boolean =
        !previewRunning && modelVerified
}
