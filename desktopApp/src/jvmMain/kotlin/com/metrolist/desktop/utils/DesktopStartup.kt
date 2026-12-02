package com.metrolist.desktop.utils

import com.metrolist.shared.utils.XdgUtils
import com.metrolist.shared.xmb.logs.XmbLogBook
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.lang.management.ManagementFactory
import java.time.LocalDateTime

internal class DesktopStartup {
    val firstFrame = CompletableDeferred<Unit>()
    val windowShown = CompletableDeferred<Unit>()
    val appFrame = CompletableDeferred<Unit>()

    @Volatile
    var initialized = false
        private set

    private val traceEnabled = System.getenv("METROLIST_STARTUP_TRACE") == "1"

    suspend fun initialize(initialize: () -> Unit) {
        firstFrame.await()
        windowShown.await()
        withContext(Dispatchers.IO) {
            initialize()
            // Shutdown must clean up even if the window closes before IO returns to Main.
            initialized = true
        }
        trace("backend")
    }

    fun frameDrawn(backendReady: Boolean) {
        if (backendReady) firstFrame.complete(Unit)
        val frame = if (backendReady) appFrame else firstFrame
        if (frame.complete(Unit)) trace(if (backendReady) "app-frame" else "shell-frame")
    }

    private var lastStageMs = 0L
    private val stages = StringBuilder()

    /**
     * Notes that startup reached [stage]: always in the XMB's Logs page and in `startup.log` (the
     * last [BOOTS_KEPT] launches, kept even with diagnostic logging off), so a slow start shows
     * which step took the time. METROLIST_STARTUP_TRACE=1 also prints it.
     */
    fun trace(stage: String) {
        val uptime = ManagementFactory.getRuntimeMXBean().uptime
        val step = synchronized(stages) { (uptime - lastStageMs).also { lastStageMs = uptime } }
        XmbLogBook.i("Startup", "$stage at $uptime ms (+$step ms)")
        if (traceEnabled) {
            println("[Startup] stage=$stage pid=${ProcessHandle.current().pid()} uptimeMs=$uptime")
        }
        synchronized(stages) { stages.append(" $stage=${uptime}ms") }
        if (stage == FINAL_STAGE) saveBoot()
    }

    private fun saveBoot() {
        runCatching {
            val file = File(XdgUtils.getXdgStateHome(), "metrolist/logs/startup.log")
            file.parentFile.mkdirs()
            val line = "${LocalDateTime.now().withNano(0)}${synchronized(stages) { stages.toString() }}"
            val kept = if (file.isFile) file.readLines().takeLast(BOOTS_KEPT - 1) else emptyList()
            file.writeText((kept + line).joinToString("\n", postfix = "\n"))
        }.onFailure { XmbLogBook.w("Startup", "Could not save startup.log", it) }
    }

    companion object {
        /** The last stage of a launch: the XMB's first frame. */
        const val FINAL_STAGE = "app-frame"
        const val BOOTS_KEPT = 20

        /** The launches `startup.log` holds, newest last. */
        fun recentBoots(): List<String> =
            runCatching { File(XdgUtils.getXdgStateHome(), "metrolist/logs/startup.log").readLines() }.getOrDefault(emptyList())
    }
}
