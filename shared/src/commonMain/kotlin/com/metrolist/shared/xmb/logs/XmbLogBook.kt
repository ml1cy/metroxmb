package com.metrolist.shared.xmb.logs

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/** One log entry: when, how serious ([level]: DEBUG, INFO, WARN, ERROR), from where ([tag]) and what. */
data class XmbLogLine(
    val timeMs: Long,
    val level: String,
    val tag: String,
    val message: String,
) {
    /** "21:05:09.123" in local time. */
    val clock: String
        get() {
            val local = Instant.fromEpochMilliseconds(timeMs).toLocalDateTime(TimeZone.currentSystemDefault())

            fun two(value: Int) = value.toString().padStart(2, '0')
            return "${two(local.hour)}:${two(local.minute)}:${two(local.second)}.${(timeMs % 1000).toString().padStart(3, '0')}"
        }

    /** The line as it's exported: time, level, tag and message. */
    fun text(): String = "$clock ${level.padEnd(5)} [$tag] $message"
}

/**
 * The app's recent log, in memory on every platform: the last [CAPACITY] entries from the app's
 * logger, startup steps and the XMB's own notes. The Logs page shows it and exports it, so a
 * problem can be looked at without a debugger. Cheap enough to be always on; nothing is kept
 * across launches here (the platforms' log files do that).
 */
object XmbLogBook {
    const val CAPACITY = 2000

    private val lock = SynchronizedObject()
    private val entries = ArrayDeque<XmbLogLine>(CAPACITY)
    private val changes = MutableStateFlow(0)

    /** Bumped after every change, for pages showing the log. */
    val revision: StateFlow<Int> = changes.asStateFlow()

    fun add(
        level: String,
        tag: String,
        message: String,
        throwable: Throwable? = null,
        timeMs: Long = Clock.System.now().toEpochMilliseconds(),
    ) {
        val text = if (throwable == null) message else "$message: ${throwable.describe()}"
        synchronized(lock) {
            if (entries.size == CAPACITY) entries.removeFirst()
            entries.addLast(XmbLogLine(timeMs, level, tag, text))
        }
        changes.value++
    }

    fun d(
        tag: String,
        message: String,
    ) = add("DEBUG", tag, message)

    fun i(
        tag: String,
        message: String,
    ) = add("INFO", tag, message)

    fun w(
        tag: String,
        message: String,
        throwable: Throwable? = null,
    ) = add("WARN", tag, message, throwable)

    fun e(
        tag: String,
        message: String,
        throwable: Throwable? = null,
    ) = add("ERROR", tag, message, throwable)

    /** The entries, oldest first. */
    fun lines(): List<XmbLogLine> = synchronized(lock) { entries.toList() }

    fun clear() {
        synchronized(lock) { entries.clear() }
        changes.value++
    }

    /** The whole log as text, one entry per line, for export. */
    fun text(): String = lines().joinToString("\n", transform = XmbLogLine::text)

    private fun Throwable.describe(): String {
        val first = "${this::class.simpleName}: ${message.orEmpty()}"
        val frames =
            stackTraceToString()
                .lineSequence()
                .drop(1)
                .take(STACK_LINES)
                .joinToString("\n") { it.trimEnd() }
        return if (frames.isBlank()) first else "$first\n$frames"
    }

    private const val STACK_LINES = 12
}
