package com.metrolist.shared.xmb.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.xmb_logs_clear
import com.metrolist.shared.generated.resources.xmb_logs_cleared
import com.metrolist.shared.generated.resources.xmb_logs_earlier_startup
import com.metrolist.shared.generated.resources.xmb_logs_empty
import com.metrolist.shared.generated.resources.xmb_logs_export
import com.metrolist.shared.generated.resources.xmb_logs_export_description
import com.metrolist.shared.generated.resources.xmb_logs_export_failed
import com.metrolist.shared.generated.resources.xmb_logs_exported
import com.metrolist.shared.generated.resources.xmb_logs_open_folder
import com.metrolist.shared.generated.resources.xmb_logs_refresh
import com.metrolist.shared.generated.resources.xmb_logs_refresh_description
import com.metrolist.shared.generated.resources.xmb_logs_save
import com.metrolist.shared.generated.resources.xmb_logs_save_description
import com.metrolist.shared.generated.resources.xmb_logs_startup
import com.metrolist.shared.generated.resources.xmb_logs_startup_step
import com.metrolist.shared.ui.settings.SettingsControl
import com.metrolist.shared.ui.settings.SettingsItemRegistration
import com.metrolist.shared.xmb.logs.XmbBoot
import com.metrolist.shared.xmb.logs.XmbLogBook
import com.metrolist.shared.xmb.logs.XmbLogLine
import com.metrolist.shared.xmb.logs.XmbLogs
import com.metrolist.shared.xmb.logs.xmbLogReport
import org.jetbrains.compose.resources.stringResource

/**
 * The Logs page: whether logs are saved to files, the last startup step by step (and earlier
 * startups' totals), Export, Open Folder, Clear, then the recent entries, newest first. The
 * entries are read when the page opens and on Refresh, so the list doesn't move while it's read.
 */
@Composable
internal fun xmbLogsRows(
    logs: XmbLogs?,
    toast: (String) -> Unit,
): List<SettingsItemRegistration> {
    var refreshes by remember { mutableIntStateOf(0) }
    val entries = remember(refreshes) { XmbLogBook.lines().asReversed().take(SHOWN_ENTRIES) }
    val boots = remember(refreshes, logs) { logs?.boots().orEmpty() }
    val exported = stringResource(Res.string.xmb_logs_exported)
    val exportFailed = stringResource(Res.string.xmb_logs_export_failed)
    val cleared = stringResource(Res.string.xmb_logs_cleared)
    val startupTitle = stringResource(Res.string.xmb_logs_startup)
    val stepTitle = stringResource(Res.string.xmb_logs_startup_step)
    val earlierTitle = stringResource(Res.string.xmb_logs_earlier_startup)
    return buildList {
        logs?.savesToFiles?.let { saving ->
            add(
                SettingsItemRegistration(
                    id = "xmb_logs_save",
                    title = stringResource(Res.string.xmb_logs_save),
                    description = stringResource(Res.string.xmb_logs_save_description),
                    control = SettingsControl.SWITCH,
                    checked = saving,
                    onCheckedChange = { logs.setSavesToFiles(it) },
                ),
            )
        }
        if (logs != null) {
            add(
                SettingsItemRegistration(
                    id = "xmb_logs_export",
                    title = stringResource(Res.string.xmb_logs_export),
                    description = stringResource(Res.string.xmb_logs_export_description),
                    control = SettingsControl.ACTION,
                    onClick = {
                        logs.export(xmbLogReportFor(logs)) { saved ->
                            when (saved) {
                                true -> toast(exported)
                                false -> toast(exportFailed)
                                null -> Unit
                            }
                        }
                    },
                ),
            )
        }
        logs?.openFolder?.let { open ->
            add(
                SettingsItemRegistration(
                    id = "xmb_logs_folder",
                    title = stringResource(Res.string.xmb_logs_open_folder),
                    control = SettingsControl.ACTION,
                    onClick = open,
                ),
            )
        }
        add(
            SettingsItemRegistration(
                id = "xmb_logs_refresh",
                title = stringResource(Res.string.xmb_logs_refresh),
                description = stringResource(Res.string.xmb_logs_refresh_description),
                control = SettingsControl.ACTION,
                onClick = { refreshes++ },
            ),
        )
        add(
            SettingsItemRegistration(
                id = "xmb_logs_clear",
                title = stringResource(Res.string.xmb_logs_clear),
                control = SettingsControl.ACTION,
                onClick = {
                    XmbLogBook.clear()
                    refreshes++
                    toast(cleared)
                },
            ),
        )
        boots.lastOrNull()?.let { last -> addAll(startupRows(last, startupTitle, stepTitle)) }
        boots.dropLast(1).asReversed().take(EARLIER_STARTUPS).forEachIndexed { index, boot ->
            add(
                SettingsItemRegistration(
                    id = "xmb_logs_boot_$index",
                    title = earlierTitle,
                    description = boot.started,
                    control = SettingsControl.ACTION,
                    valueLabel = boot.totalMs?.let(::seconds),
                ),
            )
        }
        if (entries.isEmpty()) {
            add(
                SettingsItemRegistration(
                    id = "xmb_logs_empty",
                    title = stringResource(Res.string.xmb_logs_empty),
                    control = SettingsControl.ACTION,
                ),
            )
        }
        entries.forEachIndexed { index, line -> add(entryRow(index, line, toast)) }
    }
}

private fun xmbLogReportFor(logs: XmbLogs): String = xmbLogReport(logs.platform, logs.boots())

private fun startupRows(
    boot: XmbBoot,
    title: String,
    stepTitle: String,
): List<SettingsItemRegistration> {
    val header =
        SettingsItemRegistration(
            id = "xmb_logs_startup",
            title = title,
            description = boot.started,
            control = SettingsControl.ACTION,
            valueLabel = boot.totalMs?.let(::seconds),
        )
    var previous = 0L
    val steps =
        boot.stages.mapIndexed { index, (stage, ms) ->
            val step = ms - previous
            previous = ms
            SettingsItemRegistration(
                id = "xmb_logs_startup_$index",
                title = stepTitle.replace("%1\$s", stage),
                description = "$ms ms",
                control = SettingsControl.ACTION,
                valueLabel = "+$step ms",
            )
        }
    return listOf(header) + steps
}

private fun entryRow(
    index: Int,
    line: XmbLogLine,
    toast: (String) -> Unit,
): SettingsItemRegistration {
    val firstLine =
        line.message
            .lineSequence()
            .firstOrNull()
            .orEmpty()
    return SettingsItemRegistration(
        id = "xmb_logs_entry_$index",
        title = firstLine.ifBlank { line.tag },
        description = "${line.clock}  ${line.level}  ${line.tag}",
        control = SettingsControl.ACTION,
        // Pressing an entry shows the start of it in full at the top.
        onClick = { toast(line.message.take(TOAST_CHARACTERS)) },
    )
}

/** "1.2 s". */
internal fun seconds(ms: Long): String {
    val tenths = (ms + 50) / 100
    return "${tenths / 10}.${tenths % 10} s"
}

private const val SHOWN_ENTRIES = 300
private const val EARLIER_STARTUPS = 5
private const val TOAST_CHARACTERS = 240
