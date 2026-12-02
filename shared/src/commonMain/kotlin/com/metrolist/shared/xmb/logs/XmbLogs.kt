package com.metrolist.shared.xmb.logs

import com.metrolist.shared.BuildConfig

/**
 * One launch's startup: when it [started] and each step it reached ([stages]: name and process
 * uptime in milliseconds), in order.
 */
data class XmbBoot(
    val started: String,
    val stages: List<Pair<String, Long>>,
) {
    /** How long the launch took to its last step (the XMB's first frame). */
    val totalMs: Long? get() = stages.lastOrNull()?.second

    companion object {
        /** A `startup.log` line: the start time, then `stage=123ms` for each step. Null when it isn't one. */
        fun parse(line: String): XmbBoot? {
            val parts = line.trim().split(' ').filter(String::isNotEmpty)
            if (parts.size < 2) return null
            val stages =
                parts.drop(1).mapNotNull { part ->
                    val name = part.substringBefore('=', "")
                    val ms = part.substringAfter('=', "").removeSuffix("ms").toLongOrNull()
                    if (name.isEmpty() || ms == null) null else name to ms
                }
            return if (stages.isEmpty()) null else XmbBoot(parts[0], stages)
        }
    }
}

/** The platform's side of the XMB's Logs page. */
interface XmbLogs {
    /** The platform and OS, for the report's first line ("Windows 11", "Android 15"). */
    val platform: String

    /** Whether detailed logs are written to files (desktop's diagnostic logging); null where there's no such switch. */
    val savesToFiles: Boolean? get() = null

    fun setSavesToFiles(save: Boolean) = Unit

    /** Recent launches' startup steps, newest last. */
    fun boots(): List<XmbBoot> = emptyList()

    /**
     * Asks where to save, then writes [report] (and the platform's log files, if any) there;
     * [done] gets true, false on failure, or null when cancelled.
     */
    fun export(
        report: String,
        done: (Boolean?) -> Unit,
    )

    /** Opens the folder the log files are in, where the platform can. */
    val openFolder: (() -> Unit)? get() = null
}

/** The exported report: the app version, recent startups and the recent entries. */
fun xmbLogReport(
    platform: String,
    boots: List<XmbBoot>,
    lines: List<XmbLogLine> = XmbLogBook.lines(),
): String =
    buildString {
        appendLine("XMB Music ${BuildConfig.APP_VERSION} ($platform)")
        if (boots.isNotEmpty()) {
            appendLine()
            appendLine("Startups (process uptime at each step):")
            boots.forEach { boot ->
                appendLine("  ${boot.started}: " + boot.stages.joinToString(", ") { (stage, ms) -> "$stage ${ms}ms" })
            }
        }
        appendLine()
        appendLine("Recent entries (${lines.size}):")
        lines.forEach { appendLine(it.text()) }
    }

/** A file name for an export: xmb-music-logs-<time>.txt. */
fun xmbLogFileName(timeMs: Long): String = "xmb-music-logs-$timeMs.txt"
