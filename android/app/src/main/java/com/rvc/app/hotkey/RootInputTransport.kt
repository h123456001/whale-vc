/* Copyright (C) 2026 WhaleVC contributors; SPDX-License-Identifier: GPL-3.0-only */
package com.rvc.app.hotkey

import java.io.File

/** Pure parser for proc input-device stanzas; only event nodes advertising volume keys qualify. */
object RootInputDeviceDiscovery {
    data class Candidate(val eventPath: String, val name: String, val evidence: Set<Int>)

    fun parse(text: String): List<Candidate> {
        val result = ArrayList<Candidate>()
        var stanza = StringBuilder()
        fun flush() {
            if (stanza.isEmpty()) return
            val body = stanza.toString()
            val handlers = Regex("(?m)^H:.*\\bHandlers=.*$").find(body)?.value.orEmpty()
            val path = Regex("\\bevent(\\d+)\\b").find(handlers)?.groupValues?.getOrNull(1)?.let { "/dev/input/event$it" }
            if (path != null) {
                val keys = Regex("(?m)^B: KEY=([0-9a-fA-F\\s]+)$").findAll(body).map { it.groupValues[1].trim() }.toList()
                val named = buildSet {
                    if (body.contains("KEY_VOLUMEUP")) add(RootInputEventParser.KEY_VOLUMEUP)
                    if (body.contains("KEY_VOLUMEDOWN")) add(RootInputEventParser.KEY_VOLUMEDOWN)
                }
                val evidence = named + keys.flatMap(::volumeCodesFromBitmap)
                if (evidence.isNotEmpty()) {
                    val name = Regex("(?m)^N: Name=\\\"([^\\\"]*)\\\"").find(body)?.groupValues?.getOrNull(1).orEmpty()
                    result += Candidate(path, name.take(128), evidence)
                }
            }
            stanza = StringBuilder()
        }
        for (line in text.lineSequence()) {
            if (line.startsWith("I: ") && stanza.isNotEmpty()) flush()
            stanza.append(line).append('\n')
        }
        flush()
        return result.distinctBy { it.eventPath }
    }

    /** /proc prints the kernel bitmap as high-to-low machine words, usually space-separated. */
    internal fun volumeCodesFromBitmap(hex: String): Set<Int> {
        val normalized = hex.trim().removePrefix("0x").lowercase()
        if (normalized.isEmpty() || normalized.any { it !in '0'..'9' && it !in 'a'..'f' && !it.isWhitespace() }) return emptySet()
        val tokens = normalized.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val result = linkedSetOf<Int>()
        if (tokens.size == 1) {
            val raw = tokens.single().removePrefix("0x")
            val bitmap = runCatching { java.math.BigInteger(raw,16) }.getOrNull() ?: return emptySet()
            for (code in listOf(RootInputEventParser.KEY_VOLUMEDOWN, RootInputEventParser.KEY_VOLUMEUP)) {
                if (bitmap.testBit(code)) result += code
            }
            return result
        }
        for (wordBits in listOf(64,32)) {
            for (code in listOf(RootInputEventParser.KEY_VOLUMEDOWN, RootInputEventParser.KEY_VOLUMEUP)) {
                val wordFromLow = code / wordBits
                val token = tokens.getOrNull(tokens.lastIndex - wordFromLow) ?: continue
                val word = runCatching { java.math.BigInteger(token,16) }.getOrNull() ?: continue
                if (word.testBit(code % wordBits)) result += code
            }
        }
        return result
    }
}

/** Process-local mutual exclusion. The root path is opt-in; accessibility is the fallback master. */
object RootAccessibilityArbiter {
    @Volatile private var rootActive = false
    @Synchronized fun tryStartRoot(enabled: Boolean): Boolean {
        if (!enabled || rootActive) return false
        rootActive = true
        return true
    }
    @Synchronized fun rootStopped() { rootActive = false }
    fun isRootActive(): Boolean = rootActive
    fun accessibilityMayHandle(): Boolean = !rootActive
}

/** Owns su cat process, event pump, monotonic anchor and long-press timer. Start/stop must be called off UI. */
class RootInputTransport(
    private val onCommand: (VolumeKeyStateMachine.Command) -> Unit,
    private val onState: (Boolean) -> Unit = {},
) {
    private val lock = Any()
    private val machine = VolumeKeyStateMachine()
    @Volatile private var stopped = true
    @Volatile private var process: Process? = null
    @Volatile private var readerThread: Thread? = null
    @Volatile private var timer: java.util.concurrent.ScheduledExecutorService? = null
    @Volatile private var longPressFuture: java.util.concurrent.ScheduledFuture<*>? = null

    fun start(enabled: Boolean): Boolean {
        synchronized(lock) {
            if (!stopped) return true
            if (!RootAccessibilityArbiter.tryStartRoot(enabled)) return false
            stopped = false
            onState(true)
            val scheduler = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "whale-root-key-timer").apply { isDaemon = true } }
            timer = scheduler
            val worker = Thread({ readLoop(scheduler) }, "whale-root-input").apply { isDaemon = true }
            readerThread = worker
            worker.start()
            return true
        }
    }

    fun stop() {
        val child: Process?
        val reader: Thread?
        synchronized(lock) {
            if (stopped) return
            stopped = true
            machine.reset()
            longPressFuture?.cancel(true); longPressFuture = null
            timer?.shutdownNow(); timer = null
            child = process; process = null
            reader = readerThread; readerThread = null
            RootAccessibilityArbiter.rootStopped()
            onState(false)
        }
        runCatching { child?.destroyForcibly() }
        reader?.interrupt()
        if (reader != null && reader !== Thread.currentThread()) runCatching { reader.join(750) }
    }

    companion object {
        const val PREF_FILE = "root_volume_input"
        const val PREF_ENABLED = "enabled"
        const val DEFAULT_ENABLED = false
        /** Explicit user opt-in; absent preference is always disabled. */
        fun startIfEnabled(context: android.content.Context, transport: RootInputTransport): Boolean {
            val enabled = context.getSharedPreferences(PREF_FILE, android.content.Context.MODE_PRIVATE).getBoolean(PREF_ENABLED, DEFAULT_ENABLED)
            return transport.start(enabled)
        }
        fun isEnabled(context: android.content.Context): Boolean =
            context.getSharedPreferences(PREF_FILE, android.content.Context.MODE_PRIVATE).getBoolean(PREF_ENABLED, DEFAULT_ENABLED)
        fun setEnabled(context: android.content.Context, enabled: Boolean) {
            context.getSharedPreferences(PREF_FILE, android.content.Context.MODE_PRIVATE).edit().putBoolean(PREF_ENABLED, enabled).apply()
        }
    }

    private fun readLoop(scheduler: java.util.concurrent.ScheduledExecutorService) {
        try {
            val procText = File("/proc/bus/input/devices").takeIf { it.isFile }?.readText().orEmpty()
            val candidate = RootInputDeviceDiscovery.parse(procText).firstOrNull() ?: return
            if (stopped) return
            val device = candidate.eventPath
            val child = Runtime.getRuntime().exec(arrayOf("su", "-c", "cat $device"))
            process = child
            child.inputStream.buffered().use { input ->
                while (!stopped) {
                    val bytes = RootInputEventParser.readFrame(input) ?: break
                    val parsed = RootInputEventParser.parseFrame(bytes) ?: continue
                    val event = parsed.event ?: continue
                    if (event.event.value == RootInputEventParser.VALUE_REPEAT) continue
                    val monotonicMs = RootInputClock.toMonotonicMillis(
                        event.event.seconds,
                        event.event.micros,
                        System.currentTimeMillis(),
                        android.os.SystemClock.uptimeMillis(),
                    ) ?: continue
                    val key = when (event.event.code) {
                        RootInputEventParser.KEY_VOLUMEDOWN -> VolumeKeyStateMachine.Key.VOLUME_DOWN
                        RootInputEventParser.KEY_VOLUMEUP -> VolumeKeyStateMachine.Key.VOLUME_UP
                        else -> continue
                    }
                    val action = if (event.event.value == RootInputEventParser.VALUE_DOWN) VolumeKeyStateMachine.Action.DOWN else VolumeKeyStateMachine.Action.UP
                    val wasDown = machine.isDown()
                    val result = machine.onEvent(key, action, monotonicMs)
                    if (machine.shouldScheduleLongPress(wasDown, key, action, result)) {
                        longPressFuture?.cancel(true)
                        longPressFuture = scheduler.schedule({
                            machine.onLongPress(monotonicMs + 500L).command?.let(onCommand)
                        }, 500, java.util.concurrent.TimeUnit.MILLISECONDS)
                    } else if (key == VolumeKeyStateMachine.Key.VOLUME_DOWN && action == VolumeKeyStateMachine.Action.UP) {
                        if (wasDown) { longPressFuture?.cancel(true); longPressFuture = null }
                    }
                    result.command?.let(onCommand)
                }
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (_: Throwable) {
            // Do not log other kernel input events or root read failures containing device/event data.
        } finally {
            runCatching { process?.destroyForcibly() }
            process = null
            synchronized(lock) {
                timer?.shutdownNow(); timer = null
                longPressFuture = null
                machine.reset()
                if (!stopped) {
                    stopped = true
                    RootAccessibilityArbiter.rootStopped()
                    onState(false)
                }
                if (readerThread === Thread.currentThread()) readerThread = null
            }
        }
    }
}
