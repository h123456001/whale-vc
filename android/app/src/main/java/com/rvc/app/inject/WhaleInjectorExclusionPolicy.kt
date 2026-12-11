package com.rvc.app.inject

/** M1 shell does not capture the physical microphone; only the registered app caller must be excluded. */
object WhaleInjectorExclusionPolicy {
    fun uids(callerUid: Int): List<Int> = if (callerUid >= 0) listOf(callerUid) else emptyList()
}
