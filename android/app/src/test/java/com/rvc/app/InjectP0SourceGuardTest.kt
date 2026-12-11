package com.rvc.app

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class InjectP0SourceGuardTest {
    private fun source(path: String): String {
        val candidates = listOf(File("android/app/src/main/java/$path"), File("src/main/java/$path"))
        return candidates.firstOrNull { it.isFile }?.readText() ?: error("missing source $path")
    }

    @Test fun shizukuRecordReadUsesShellAndHasFailureNullBoundary() {
        val src = source("com/rvc/app/RvcViewModel.kt")
        val body = src.substringAfter("private fun readRecordActivity(): List<String>?").substringBefore("/** 注入实时吞吐")
        assertTrue(body.contains("InjectMode.SHIZUKU"))
        assertTrue(body.contains("WhaleShizukuLauncher.shellCmd(command)"))
        assertTrue(body.contains("DeviceGuard.suExec"))
        assertTrue(body.contains("rc != 0 || !text.contains(\"Events log: recording activity\") || !text.contains(\"AudioDeviceBroker\")"))
        assertTrue(body.contains("InjectRecordReadPolicy.Result.Unavailable -> return null"))
    }

    @Test fun failedArbiterReadReturnsBeforeDecisionOrClose() {
        val src = source("com/rvc/app/RvcViewModel.kt")
        val body = src.substringAfter("private suspend fun tickArbiter()").substringBefore("/** 仲裁器最近一次")
        val failed = body.indexOf("if (activityLines == null)")
        val decision = body.indexOf("InjectArbiter.decide")
        assertTrue(failed >= 0 && decision > failed)
        assertTrue(body.substring(failed, decision).contains("return@withContext"))
    }

    @Test fun rootHelperFastPathSkipsForceSleepAndCombinesPidWithLaunch() {
        val src = source("com/rvc/app/VirtualMicEngine.kt")
        val body = src.substringAfter("fun startHelper(").substringBefore("/** Shizuku shell 注入入口")
        val setup = body.substringAfter("val setup = ").substringBefore(".waitFor(20,")
        assertTrue(setup.contains("if alive; then"))
        assertTrue(setup.contains("if alive; then force; sleep 0.5;"))
        assertTrue(body.contains("echo ${'$'}{android.os.Process.myPid()} > '${'$'}dir/app_pid'"))
        assertFalse(body.contains("val appPidSetup ="))
    }

    @Test fun modeSwitchCancelsWatchdogAndPerformsReleaseOnIoBeforeReset() {
        val src = source("com/rvc/app/RvcViewModel.kt")
        val body = src.substringAfter("fun setInjectMode(mode: InjectMode)").substringBefore("private val _rootType")
        assertTrue(body.contains("injectWatchdog?.cancel()"))
        assertTrue(body.contains("injectReqSeq.invalidateAll()"))
        assertTrue(body.contains("_injectOpening.value = true"))
        assertTrue(body.contains("withContext(Dispatchers.IO)"))
        assertTrue(body.contains("WhaleShizukuLauncher.resetBackend(app)"))
        val ui = source("com/rvc/app/GlassVmicScreen.kt")
        assertTrue(ui.contains("clickable(enabled = !injectOpening)"))
    }

    @Test fun rootHelperPendingStartIsInvalidatedBeforeLifecycleOwnerAcquisition() {
        val src = source("com/rvc/app/VirtualMicEngine.kt")
        val body = src.substringAfter("fun startHelper(").substringBefore("/** Shizuku shell 注入入口")
        val thread = body.indexOf("Thread({")
        val reserved = body.indexOf("helperStartRequests.reserve()")
        val worker = body.substringAfter("Thread({")
        assertTrue(reserved >= 0 && thread > reserved)
        assertTrue(worker.contains("synchronized(lifecycleCleanupLock)"))
        assertTrue(worker.indexOf("helperStartRequests.isCurrent(startRequest)") < worker.indexOf("life.beginAfterCleanup"))
    }

    @Test fun shizukuStartThreadCatchesThrowableAndCompletesFailureCallback() {
        val src = source("com/rvc/app/VirtualMicEngine.kt")
        val body = src.substringAfter("fun startShizuku(").substringBefore("/** 同步版")
        assertTrue(body.contains("Thread({"))
        assertTrue(body.contains("catch (t: Throwable)"))
        assertTrue(body.contains("onState(false, err, false)"))
    }

    @Test fun rootProbeProcessIsTrackedAndRemovedForUnifiedCleanup() {
        val src = source("com/rvc/app/hotkey/RootInputTransport.kt")
        val body = src.substringAfter("private fun runAsRoot(").substringBefore("private fun startRootInputProcess")
        assertTrue(body.contains("processes += child"))
        assertTrue(body.contains("finally"))
        assertTrue(body.contains("processes.remove(it)"))
        assertTrue(body.contains("child?.let(RootProcessCleanup::destroyAndWait)"))
    }

    @Test fun shizukuCleanupGuardWrapsRootTeardown() {
        val src = source("com/rvc/app/VirtualMicEngine.kt")
        val body = src.substringAfter("private fun cleanupDetached(").substringBefore("fun release(")
        val gate = body.indexOf("InjectModeCleanupPolicy.needsRootTeardown(oldMode)")
        val teardown = body.indexOf("suExec(su, teardown)")
        assertTrue(gate >= 0 && teardown > gate)
        assertTrue(body.substring(gate - 80, gate).contains("if (helperDir.isNotEmpty()"))
    }

    @Test fun selfTestFeedsToneWhileProbeRunsAndUsesCurrentModeTransport() {
        val viewModel = source("com/rvc/app/RvcViewModel.kt")
        assertTrue(viewModel.contains("VirtualMicEngine.feedTestTone(ms = SelfTestTonePlan.TONE_MS)"))
        assertTrue(viewModel.contains("toneJob.cancelAndJoin()"))
        val engine = source("com/rvc/app/VirtualMicEngine.kt")
        assertTrue(engine.contains("if (currentMode == InjectMode.SHIZUKU)"))
        assertTrue(engine.contains("stageSelfTestDexForShizuku(ctx)"))
        assertTrue(engine.contains("WhaleShizukuLauncher.shellCmd(cmd)"))
    }

    @Test fun selfTestUiUsesStructuredCountsAndNoSubstringPassHeuristic() {
        val ui = source("com/rvc/app/GlassVmicScreen.kt")
        assertTrue(ui.contains("selfTestReport?.isFullPass == true"))
        assertTrue(ui.contains("selfTestReport?.isPartial == true"))
        assertTrue(ui.contains("selfTestReport?.passCount"))
        assertFalse(ui.contains("contains(\"通过\")"))
        assertFalse(ui.contains("contains(\"PASS\""))
    }

    @Test fun volumeServiceFiltersOnlyVolumeKeysAndDoesNotConsumeRepeats() {
        val src = source("com/rvc/app/hotkey/VolumeKeyService.kt")
        val body = src.substringAfter("override fun onKeyEvent(")
        val policy = source("com/rvc/app/InjectHotfixPolicies.kt")
        val predicate = policy.substringAfter("fun shouldIntercept(").substringAfter("): Boolean =").trim().substringBefore("\n    }")
        assertTrue(predicate.indexOf("keyCode in") >= 0 && predicate.indexOf("repeatCount") > predicate.indexOf("keyCode in"))
        assertTrue(body.indexOf("VolumeKeyServicePolicy.shouldIntercept") < body.indexOf("val key=when(event.keyCode)"))
    }

    @Test fun userServiceUsesOfficialShizukuDestroyTransactionAndStopAlias() {
        val src = source("com/rvc/app/hotkey/VolumeKeyUserService.kt")
        assertTrue(src.contains("const val DESTROY_TRANSACTION = 16_777_114"))
        assertTrue(src.contains("TX_STOP, DESTROY_TRANSACTION"))
    }

    @Test fun ensureBoundAlwaysPostsConnectOnMainHandler() {
        val src = source("com/rvc/app/inject/WhaleShizukuLauncher.kt")
        val body = src.substringAfter("fun ensureBound(").substringBefore("/** 上次自启成功过")
        assertTrue(body.contains("main.post { startConnect(ctx) }"))
        assertFalse(body.contains("else startConnect(ctx)"))
    }
}
