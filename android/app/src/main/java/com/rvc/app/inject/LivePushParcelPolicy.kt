package com.rvc.app.inject

/** Pure protocol validation shared by the Binder TX_LIVE_PUSH path and JVM tests. */
object LivePushParcelPolicy {
    const val MAX_LIVE_PUSH_BYTES = 256 * 1024

    fun validPayload(lengthPrefix: Int, availableBytes: Int): Boolean =
        lengthPrefix >= 0 && lengthPrefix <= MAX_LIVE_PUSH_BYTES &&
            lengthPrefix % 2 == 0 && availableBytes >= 4 && availableBytes - 4 >= lengthPrefix

    fun allowedCaller(callingUid: Int, registeredAppUid: Int): Boolean =
        callingUid == 0 || callingUid == 2000 || (registeredAppUid >= 0 && callingUid == registeredAppUid)
}
