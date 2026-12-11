package com.metrolist.desktop.utils

import com.metrolist.shared.utils.XdgUtils
import com.metrolist.shared.xmb.logs.XmbLogBook
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.lang.management.ManagementFactory
import java.time.LocalDateTime
import kotlin.concurrent.thread

internal class DesktopStartup {
    val firstFrame = CompletableDeferred<Unit>()
    val windowShown = CompletableDeferred<Unit>()
    val appFrame = CompletableDeferred<Unit>()

    @Volatile
    var initialized = false
        private set

    private val traceEnabled = System.getenv("METROLIST_STARTUP_TRACE") == "1"

    suspend fun initialize(initialize: suspend () -> Unit) {
        currentCoroutineContext().ensureActive()
        withContext(Dispatchers.IO + NonCancellable) {
            initialize()
            // Shutdown must clean up even if the window closes before IO returns to Main.
            initialized = true
        }
        currentCoroutineContext().ensureActive()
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
        lastProgress = System.nanoTime()
        XmbLogBook.i("Startup", "$stage at $uptime ms (+$step ms)")
        if (traceEnabled) {
            println("[Startup] stage=$stage pid=${ProcessHandle.current().pid()} uptimeMs=$uptime")
        }
        synchronized(stages) { stages.append(" $stage=${uptime}ms") }
        if (stage == FIRST_STAGE) {
            logClassSharing()
            startWatchdog()
        }
        if (stage == FINAL_STAGE) {
            finished = true
            saveBoot()
        }
    }

    private val traced = HashSet<String>()

    /** [trace], the first time [stage] is reached only. */
    fun traceOnce(stage: String) {
        if (synchronized(traced) { traced.add(stage) }) trace(stage)
    }

    private fun note(
        tag: String,
        message: String,
        warning: Boolean = false,
    ) {
        if (warning) XmbLogBook.w(tag, message) else XmbLogBook.i(tag, message)
        if (traceEnabled) println("[$tag] $message")
    }

    @Volatile
    private var lastProgress = System.nanoTime()

    @Volatile
    private var finished = false

    /**
     * While startup runs, a step that takes longer than [STALL_MS] logs where the main and UI
     * threads are (up to [STALL_DUMPS] times), so a slow start on someone's machine shows what it
     * waits on: class loading, a network call, a lock.
     */
    private fun startWatchdog() {
        thread(isDaemon = true, name = "StartupWatchdog", priority = Thread.MIN_PRIORITY) {
            var dumps = 0
            while (!finished && dumps < STALL_DUMPS) {
                runCatching { Thread.sleep(STALL_MS / 3) }
                val stalledMs = (System.nanoTime() - lastProgress) / 1_000_000
                if (finished || stalledMs < STALL_MS) continue
                dumps++
                lastProgress = System.nanoTime()
                note("StartupStall", "No startup step for $stalledMs ms; where the app is:\n${stacks()}", warning = true)
            }
        }
    }

    private fun stacks(): String =
        Thread
            .getAllStackTraces()
            .filterKeys { it.name == "main" || it.name.startsWith("AWT-EventQueue") || it.name.startsWith("DefaultDispatcher") }
            .filterValues { it.isNotEmpty() }
            .entries
            .sortedBy { it.key.name }
            .take(STALL_THREADS)
            .joinToString("\n") { (thread, frames) ->
                "  ${thread.name} (${thread.state}):\n" + frames.take(STALL_FRAMES).joinToString("\n") { "    at $it" }
            }

    /**
     * Whether class data sharing is on and the app's archive exists: without it every launch
     * loads its classes from the jars, which is several times slower (more so with a virus scanner
     * reading each one).
     */
    private fun logClassSharing() {
        runCatching {
            val sharing = System.getProperty("java.vm.info").orEmpty().contains("sharing")
            // The launcher's options (the packaged runtime has no jdk.management to ask the VM).
            val archive =
                ManagementFactory
                    .getRuntimeMXBean()
                    .inputArguments
                    .lastOrNull { it.startsWith("-XX:SharedArchiveFile=") }
                    ?.substringAfter('=')
                    .orEmpty()
            val file = archive.takeIf(String::isNotBlank)?.let(::File)
            val found = file?.let { if (it.isFile) "exists, ${it.length() / 1024} KB" else "missing" } ?: "none set"
            note(
                "Startup",
                "Class data sharing ${if (sharing) "on" else "off"}; app archive $archive ($found); " +
                    "cache folder ${System.getProperty("metrolist.cds.cache")}",
            )
        }.onFailure { XmbLogBook.w("Startup", "Could not read class data sharing state", it) }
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
        /** The first stage of a launch (main) and the last: the XMB's first frame. */
        const val FIRST_STAGE = "main"
        const val FINAL_STAGE = "app-frame"
        const val STALL_MS = 3_000L
        const val STALL_DUMPS = 10
        const val STALL_THREADS = 4
        const val STALL_FRAMES = 30
        const val BOOTS_KEPT = 20

        /** The launches `startup.log` holds, newest last. */
        fun recentBoots(): List<String> =
            runCatching { File(XdgUtils.getXdgStateHome(), "metrolist/logs/startup.log").readLines() }.getOrDefault(emptyList())
    }
}
