package com.metrolist.desktop.crash

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.metrolist.desktop.utils.WaylandScale
import com.metrolist.desktop.utils.desktopRestartCommand
import com.metrolist.desktop.utils.prepareDesktopRelaunch
import com.metrolist.desktop.utils.saveDesktopFile
import com.metrolist.shared.BuildConfig
import com.metrolist.shared.crash.CrashReport
import com.metrolist.shared.crash.FatalCrashHandler
import com.metrolist.shared.crash.FileCrashStore
import com.metrolist.shared.crash.redactCrashReport
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.crash_close
import com.metrolist.shared.generated.resources.crash_copy_logs
import com.metrolist.shared.generated.resources.crash_description
import com.metrolist.shared.generated.resources.crash_imminent_message
import com.metrolist.shared.generated.resources.crash_imminent_title
import com.metrolist.shared.generated.resources.crash_let_it_crash
import com.metrolist.shared.generated.resources.crash_menu_reload
import com.metrolist.shared.generated.resources.crash_no_log
import com.metrolist.shared.generated.resources.crash_restart
import com.metrolist.shared.generated.resources.crash_share_logs
import com.metrolist.shared.generated.resources.crash_share_title
import com.metrolist.shared.generated.resources.crash_title
import com.metrolist.shared.utils.XdgUtils
import com.metrolist.shared.xmb.screens.XmbFrameButton
import com.metrolist.shared.xmb.screens.XmbNoticeScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import java.awt.BorderLayout
import java.awt.EventQueue
import java.awt.GraphicsEnvironment
import java.awt.HeadlessException
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import javax.swing.JButton
import javax.swing.JFileChooser
import javax.swing.JFrame
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.WindowConstants
import kotlin.system.exitProcess

object DesktopCrashRecovery {
    const val ARGUMENT = "--crash-report"
    val store get() = FileCrashStore(File(XdgUtils.getXdgDataHome(), "metrolist/crashes"))

    private val shareScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun install(onFailure: (Throwable) -> Unit) {
        val fallback =
            Thread.getDefaultUncaughtExceptionHandler() ?: Thread.UncaughtExceptionHandler { _, error ->
                System.err.println(redactCrashReport(error.stackTraceToString()))
                exitProcess(1)
            }
        Thread.setDefaultUncaughtExceptionHandler(
            FatalCrashHandler(fallback) { thread, error ->
                onFailure(error)
                val report = createReport(thread, error)
                handoffDesktopCrash(report, store, { prompt(report.text) }, ::desktopRestartCommand) { command ->
                    ProcessBuilder(command).prepareDesktopRelaunch().inheritIO().start()
                }
                Runtime.getRuntime().halt(1)
            },
        )
    }

    fun saveRecoveredFailure(error: Throwable) {
        runCatching { store.save(createReport(Thread.currentThread(), error), markPending = false) }
            .onFailure {
                System.err.println(redactCrashReport(error.stackTraceToString()))
                System.err.println("[CrashRecovery] Could not save recovered failure: ${it.javaClass.simpleName}")
            }
    }

    private fun createReport(
        thread: Thread,
        error: Throwable,
    ): CrashReport =
        CrashReport.create(
            BuildConfig.APP_VERSION,
            "${System.getProperty("os.name")} ${System.getProperty("os.version")} ${System.getProperty("os.arch")} / ${thread.name}",
            error,
        )

    private fun label(resource: StringResource) = runBlocking { getString(resource) }

    private fun prompt(report: String): DesktopCrashChoice =
        awaitDesktopCrashChoice(
            isHeadless = runCatching { GraphicsEnvironment.isHeadless() }.getOrDefault(true),
            isDispatchThread = runCatching { EventQueue.isDispatchThread() }.getOrDefault(false),
            dispatch = EventQueue::invokeLater,
        ) { onVisible ->
            val reload = label(Res.string.crash_menu_reload)
            val letItCrash = label(Res.string.crash_let_it_crash)
            val pane =
                JOptionPane(
                    label(Res.string.crash_imminent_message),
                    JOptionPane.ERROR_MESSAGE,
                    JOptionPane.DEFAULT_OPTION,
                    null,
                    arrayOf(reload, letItCrash),
                    letItCrash,
                )
            val dialog = pane.createDialog(null, label(Res.string.crash_imminent_title))
            dialog.pack()
            try {
                dialog.addWindowListener(
                    object : WindowAdapter() {
                        override fun windowOpened(event: WindowEvent) {
                            if (!onVisible()) dialog.dispose()
                        }
                    },
                )
                dialog.isVisible = true
                if (pane.value == reload) DesktopCrashChoice.RELOAD else DesktopCrashChoice.LET_IT_CRASH
            } finally {
                dialog.dispose()
            }
        }

    /** The crash screen the XMB way, in its own window: the report's start, and Copy, Share, Restart and Close. */
    fun show(id: String) {
        store.acknowledge(id)
        val report = store.list().firstOrNull { it.id == id }?.text ?: label(Res.string.crash_no_log)
        application {
            Window(
                onCloseRequest = { exitProcess(0) },
                title = label(Res.string.crash_title),
                state = rememberWindowState(width = 900.dp, height = 650.dp, position = WindowPosition(Alignment.Center)),
            ) {
                XmbNoticeScreen(
                    id = "crash",
                    title = stringResource(Res.string.crash_title),
                    message = stringResource(Res.string.crash_description),
                    details = report.lineSequence().take(CRASH_PREVIEW_LINES).joinToString("\n"),
                    buttons =
                        listOf(
                            XmbFrameButton(stringResource(Res.string.crash_restart)) {
                                ProcessBuilder(desktopRestartCommand()).prepareDesktopRelaunch().inheritIO().start()
                                exitProcess(0)
                            },
                            XmbFrameButton(stringResource(Res.string.crash_share_logs)) { share(report) },
                            XmbFrameButton(stringResource(Res.string.crash_copy_logs)) { copy(report) },
                            XmbFrameButton(stringResource(Res.string.crash_close)) { exitProcess(0) },
                        ),
                    onBack = { exitProcess(0) },
                )
            }
        }
    }

    private const val CRASH_PREVIEW_LINES = 8

    private fun copy(report: String) {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(report), null)
    }

    fun share(report: String) {
        if (WaylandScale.isNativeWaylandActive()) {
            // Swing is headless under native Wayland, so save through the file portal.
            shareScope.launch {
                val _ = runCatching { saveDesktopFile(label(Res.string.crash_share_title), "metrolist-crash", "txt")?.writeText(report) }
            }
            return
        }
        val chooser = JFileChooser().apply { selectedFile = File("metrolist-crash.txt") }
        if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) chooser.selectedFile.writeText(report)
    }
}
