package com.metrolist.desktop.xmb

import com.metrolist.desktop.state.app.AppState
import com.metrolist.desktop.utils.AppLogger
import com.metrolist.desktop.utils.DesktopStartup
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.xmb.logs.XmbBoot
import com.metrolist.shared.xmb.logs.XmbLogs
import com.metrolist.shared.xmb.logs.xmbLogFileName
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.openFileSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File

/**
 * The desktop's logs for the XMB's Logs page: diagnostic logging to files (the setting the stock
 * privacy page had), startup times from `startup.log`, and an export of the report with the log
 * files after it.
 */
internal object DesktopXmbLogs : XmbLogs {
    override val platform: String
        get() = "${System.getProperty("os.name")} ${System.getProperty("os.version")} ${System.getProperty("os.arch")}"

    override val savesToFiles: Boolean get() = Settings.shared.enableLogging

    override fun setSavesToFiles(save: Boolean) {
        Settings.shared.enableLogging = save
        AppLogger.setEnabled(save)
    }

    override fun boots(): List<XmbBoot> = DesktopStartup.recentBoots().mapNotNull(XmbBoot::parse)

    override fun export(
        report: String,
        done: (Boolean?) -> Unit,
    ) {
        AppState.scope.launch {
            val result =
                runCatching {
                    val target =
                        FileKit
                            .openFileSaver(
                                suggestedName = xmbLogFileName(System.currentTimeMillis()).removeSuffix(".txt"),
                                defaultExtension = "txt",
                                allowedExtensions = setOf("txt"),
                            )?.file
                            ?: return@runCatching null
                    withContext(Dispatchers.IO) { write(target, report) }
                    true
                }
            done(result.getOrElse { false })
        }
    }

    private fun write(
        target: File,
        report: String,
    ) {
        AppLogger.flush()
        target.bufferedWriter().use { out ->
            out.write(report)
            // The log files (newest first), each cut to its last part so the export stays small.
            AppLogger.getLogFiles().forEach { file ->
                out.write("\n\n===== ${file.name} =====\n")
                out.write(tail(file))
            }
        }
    }

    private fun tail(file: File): String =
        runCatching {
            val text = file.readText()
            if (text.length <= MAX_FILE_CHARS) text else "…\n" + text.takeLast(MAX_FILE_CHARS)
        }.getOrElse { "(couldn't read: ${it.message})" }

    override val openFolder: (() -> Unit)?
        get() =
            if (Desktop.isDesktopSupported()) {
                { runCatching { Desktop.getDesktop().open(AppLogger.getLogDirectory().apply { mkdirs() }) } }
            } else {
                null
            }

    private const val MAX_FILE_CHARS = 2_000_000
}
