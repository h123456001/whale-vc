package com.rvc.app.inject

/**
 * Pure decision for a late Shizuku generation cleanup.
 *
 * A stale generation may stop its captured Binder only when no successor owns the
 * lifecycle state (activeOwner == 0) and the Binder is still the one it captured.
 * If a successor already owns the lifecycle, stopping is forbidden.
 */
object BinderStopPolicy {
    fun shouldStopCapturedBinder(generation: Int, activeOwner: Int, binderStillSame: Boolean): Boolean =
        generation > 0 && activeOwner == 0 && binderStillSame
}
