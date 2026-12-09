package com.rvc.app

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Source guards for the triple-thread BLOCK-3/BLOCK-4 repairs that cannot run on a JVM (AudioRecord/AudioTrack). */
class TripleThreadingSourceGuardTest {
    private fun source(): String =
        File("src/main/java/com/rvc/app/AppAudioPreview.kt").let {
            if (it.exists()) it.readText() else File("android/app/src/main/java/com/rvc/app/AppAudioPreview.kt").readText()
        }

    @Test fun captureAndPlaybackFatalErrorsSignalTheSession() {
        val src = source()
        // Both child catches must route through the fatal helper (stops + interrupts + reports status).
        assertTrue(Regex("capture failed.*?signalTripleFatal", RegexOption.DOT_MATCHES_ALL).containsMatchIn(src))
        assertTrue(Regex("playback failed.*?signalTripleFatal", RegexOption.DOT_MATCHES_ALL).containsMatchIn(src))
        assertTrue(src.contains("sess.fatalReported.compareAndSet(false, true)"))
        assertTrue(src.contains("sess.interruptAndUnpark()"))
    }

    @Test fun captureReadsUseBoundedZeroBackoffAndFatalNegativeHandling() {
        val src = source()
        assertTrue(src.contains("val readPolicy = CaptureReadPolicy("))
        assertTrue(src.contains("if (sess.stopping) break"))
        assertTrue(src.contains("if (!readPolicy.onRead(n)) continue"))
        val policy = File("src/main/java/com/rvc/app/DelayedCloseHandoff.kt").let {
            if (it.exists()) it.readText() else File("android/app/src/main/java/com/rvc/app/DelayedCloseHandoff.kt").readText()
        }
        assertTrue(policy.contains("if (result < 0)"))
        assertTrue(policy.contains("park(5_000_000L)"))
        assertTrue(policy.contains("maxZeroReads: Int = 20"))
    }

    @Test fun tripleTeardownDefersReleaseAfterJoinTimeoutAndProductionDefaultsOn() {
        val src = source()
        assertTrue(src.contains("val captureAlive = sess.captureThread?.isAlive == true"))
        assertTrue(src.contains("val playbackAlive = sess.playbackThread?.isAlive == true"))
        assertTrue(src.contains("handoffAfterJoinTimedOut(true, captureClose)"))
        assertTrue(src.contains("handoffAfterJoinTimedOut(true, playbackClose)"))
        assertTrue(src.contains("captureClose.workerFinished()"))
        assertTrue(src.contains("playbackClose.workerFinished()"))
        assertTrue(Regex("@Volatile\\s+var useTripleThreading: Boolean = true").containsMatchIn(src))
    }
}
