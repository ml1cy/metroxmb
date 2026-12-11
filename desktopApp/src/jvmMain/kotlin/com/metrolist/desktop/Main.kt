/*
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:Suppress("FunctionName")

@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalComposeUiApi::class,
    ExperimentalFoundationApi::class,
)

package com.metrolist.desktop

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import coil3.compose.setSingletonImageLoaderFactory
import com.materialkolor.ktx.isLight
import com.materialkolor.utils.ColorUtils
import com.metrolist.desktop.backup.DesktopAutomaticBackupScheduler
import com.metrolist.desktop.backup.DesktopBackupRestoreManager
import com.metrolist.desktop.crash.DesktopCrashRecovery
import com.metrolist.desktop.deviceconnect.DesktopDeviceConnect
import com.metrolist.desktop.di.composeStateModule
import com.metrolist.desktop.history.HistoryRepository
import com.metrolist.desktop.input.DesktopShortcutLayer
import com.metrolist.desktop.input.desktopScrollConfig
import com.metrolist.desktop.input.initializeLinuxX11Threading
import com.metrolist.desktop.state.DesktopLocaleManager
import com.metrolist.desktop.state.app.AppState
import com.metrolist.desktop.state.app.DesktopNavigation
import com.metrolist.desktop.state.app.UiState
import com.metrolist.desktop.state.auth.AuthState
import com.metrolist.desktop.state.content.HomeState
import com.metrolist.desktop.state.content.LibraryContentState
import com.metrolist.desktop.state.content.LibraryState
import com.metrolist.desktop.state.playback.DesktopPlaybackController
import com.metrolist.desktop.state.playback.ListenTogetherState
import com.metrolist.desktop.state.playback.LyricsState
import com.metrolist.desktop.state.playback.PlayerState
import com.metrolist.desktop.storage.DownloadManager
import com.metrolist.desktop.storage.DownloadState
import com.metrolist.desktop.storage.SongCacheManager
import com.metrolist.desktop.ui.DesktopDensityProvider
import com.metrolist.desktop.ui.screens.DesktopOnboarding
import com.metrolist.desktop.ui.theme.MetrolistTheme
import com.metrolist.desktop.utils.AppLogger
import com.metrolist.desktop.utils.ComposeTrayManager
import com.metrolist.desktop.utils.DesktopImageLoader
import com.metrolist.desktop.utils.DesktopNativeCrashRecovery
import com.metrolist.desktop.utils.DesktopSingleInstance
import com.metrolist.desktop.utils.DesktopStartup
import com.metrolist.desktop.utils.DesktopUrlHandler
import com.metrolist.desktop.utils.NativeMemoryTrimmer
import com.metrolist.desktop.utils.STOP_OMARCHY_URL
import com.metrolist.desktop.utils.SentryManager
import com.metrolist.desktop.utils.SkiaCacheCleaner
import com.metrolist.desktop.utils.SystemMediaManager
import com.metrolist.desktop.utils.TaskbarProgressManager
import com.metrolist.desktop.utils.ThemeUtils
import com.metrolist.desktop.utils.WaylandScale
import com.metrolist.desktop.utils.WindowsAppIdentity
import com.metrolist.desktop.utils.allowMainQueueInAwtRunLoop
import com.metrolist.desktop.utils.configureDesktopJvmErrorFile
import com.metrolist.desktop.utils.configureLinuxWebKitRenderer
import com.metrolist.desktop.utils.desktopRenderApiOverride
import com.metrolist.desktop.utils.desktopRestartCommand
import com.metrolist.desktop.utils.isDesktopPlatformSupported
import com.metrolist.desktop.utils.isOmarchy
import com.metrolist.desktop.utils.openStopOmarchy
import com.metrolist.desktop.utils.prepareDesktopRelaunch
import com.metrolist.desktop.web.LastFmArtistBrowser
import com.metrolist.desktop.web.LastFmArtistBrowserHost
import com.metrolist.desktop.window.DesktopApplicationScope
import com.metrolist.desktop.window.DisplayArea
import com.metrolist.desktop.window.IconResources
import com.metrolist.desktop.window.LinuxWindowFrame
import com.metrolist.desktop.window.LocalCaptionBarInsets
import com.metrolist.desktop.window.LocalWindowsFrame
import com.metrolist.desktop.window.WindowFrame
import com.metrolist.desktop.window.WindowVisibility
import com.metrolist.desktop.window.WindowsFrameHolder
import com.metrolist.desktop.window.findSkiaLayer
import com.metrolist.desktop.window.jna.structure.isWindows10OrLater
import com.metrolist.desktop.window.rememberDesktopFrameScope
import com.metrolist.desktop.window.restoreWindowPosition
import com.metrolist.desktop.window.runOnDesktopUiThread
import com.metrolist.desktop.window.setWindowPlacement
import com.metrolist.desktop.window.windowStartBounds
import com.metrolist.desktop.xmb.XmbDesktopHost
import com.metrolist.desktop.youtube.DesktopPageBoundTokenHost
import com.metrolist.desktop.youtube.DesktopPageBoundTokenRuntime
import com.metrolist.shared.BuildConfig
import com.metrolist.shared.api.lastfm.LastFM
import com.metrolist.shared.auth.YouTubeSessionState
import com.metrolist.shared.db.DatabaseDowngradeException
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.discord.DiscordRpcManager
import com.metrolist.shared.discord.observeDiscordInitialization
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.action_login
import com.metrolist.shared.generated.resources.action_not_now
import com.metrolist.shared.generated.resources.app_name
import com.metrolist.shared.generated.resources.close
import com.metrolist.shared.generated.resources.copy
import com.metrolist.shared.generated.resources.desktop_display_unavailable
import com.metrolist.shared.generated.resources.desktop_omarchy_unsupported
import com.metrolist.shared.generated.resources.desktop_platform_unsupported
import com.metrolist.shared.generated.resources.learn_more
import com.metrolist.shared.generated.resources.liked_songs
import com.metrolist.shared.generated.resources.loading
import com.metrolist.shared.generated.resources.ok
import com.metrolist.shared.generated.resources.play
import com.metrolist.shared.generated.resources.playback_error
import com.metrolist.shared.generated.resources.technical_information
import com.metrolist.shared.generated.resources.youtube_session_expired_message
import com.metrolist.shared.generated.resources.youtube_session_expired_title
import com.metrolist.shared.playlist.PendingPlaylistAdds
import com.metrolist.shared.scrobble.ScrobbleSessions
import com.metrolist.shared.settings.AppLayout
import com.metrolist.shared.settings.LibraryFilterType
import com.metrolist.shared.settings.PlayerBackgroundStyle
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.settings.awaitDesktopCredentialChanges
import com.metrolist.shared.settings.defaultOpenTabRoot
import com.metrolist.shared.settings.defaultOpenTabScreen
import com.metrolist.shared.settings.desktopDefaultOpenTab
import com.metrolist.shared.settings.flushDesktopCredentialWarnings
import com.metrolist.shared.settings.flushDesktopSettings
import com.metrolist.shared.settings.recoverDesktopCredentials
import com.metrolist.shared.settings.refreshRecoveredDesktopCredentials
import com.metrolist.shared.state.GlobalInnerTube
import com.metrolist.shared.state.GlobalYouTube
import com.metrolist.shared.state.GlobalYouTubeRepository
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.state.SongMetadataState
import com.metrolist.shared.state.applyContentRegion
import com.metrolist.shared.state.coreModule
import com.metrolist.shared.ui.YouTubeSyncSnackbar
import com.metrolist.shared.ui.components.LocalDownloadedSongIds
import com.metrolist.shared.ui.components.LocalVisualWorkActive
import com.metrolist.shared.ui.navigation.LocalNavigationContainerState
import com.metrolist.shared.ui.navigation.LocalNavigator
import com.metrolist.shared.ui.navigation.NavigationContentProvider
import com.metrolist.shared.ui.navigation.Navigator
import com.metrolist.shared.ui.navigation.Screen
import com.metrolist.shared.ui.navigation.rememberNavigationState
import com.metrolist.shared.ui.playback.LocalPlaybackController
import com.metrolist.shared.ui.utils.LocalMouseScrollFactors
import com.metrolist.shared.ui.utils.desktopMouseScrollFactors
import com.metrolist.shared.ui.utils.verticalScrollWithDrag
import com.metrolist.shared.utils.OsUtil
import com.metrolist.shared.utils.PortableMode
import com.metrolist.shared.utils.XdgUtils
import com.metrolist.shared.utils.isCrashReportingAvailable
import com.metrolist.shared.xmb.XmbAppMessages
import com.metrolist.shared.xmb.screens.XmbBackdropScreen
import com.metrolist.shared.xmb.screens.XmbBusyOverlay
import com.metrolist.shared.youtube.di.sharedModule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import sun.misc.Signal
import sun.misc.SignalHandler
import java.awt.Desktop
import java.awt.EventQueue
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import java.awt.desktop.AppReopenedListener
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.io.File
import java.lang.management.ManagementFactory
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import java.util.concurrent.atomic.AtomicBoolean
import javax.imageio.ImageIO
import javax.swing.JOptionPane
import javax.swing.SwingUtilities
import kotlin.system.exitProcess
import dev.nucleusframework.window.tao.ApplicationScope as TaoApplicationScope
import java.awt.Color as AwtColor

@Composable
fun WindowScope.App(
    onMaximized: () -> Unit,
    toggleWindowFullscreen: () -> Unit,
    checkDarkMode: (Boolean) -> Unit,
    isLinux: Boolean = false,
    integrationsReady: Boolean = false,
) {
    val playbackController = remember { DesktopPlaybackController(AppState.scope) }
    val downloadStates = LibraryState.downloadStates
    val downloadedSongIds = remember(downloadStates) { downloadStates.filterValues { it == DownloadState.DOWNLOADED }.keys }
    NavigationContentProvider(
        LocalPlaybackController provides playbackController,
        LocalDownloadedSongIds provides downloadedSongIds,
        LocalMouseScrollFactors provides desktopMouseScrollFactors(LocalDensity.current),
        desktopScrollConfig(),
    ) {
        AppContent(checkDarkMode, isLinux, integrationsReady)
    }
}

/**
 * XMB Music: first-run onboarding, then the XMB. The stock Metrolist screens are gone; what stays
 * here is what the XMB still relies on (dialogs and windows the stock content used to draw).
 */
@Composable
private fun WindowScope.AppContent(
    checkDarkMode: (Boolean) -> Unit,
    isLinux: Boolean,
    integrationsReady: Boolean,
) {
    MetrolistTheme {
        val colorScheme = MaterialTheme.colorScheme
        // XMB Music: black behind the XMB, as on the startup sky, so nothing flashes before a frame.
        WindowsWindowBackground(Color.Black)
        var onboardingComplete by remember { mutableStateOf(Settings.shared.desktopOnboardingComplete) }
        if (!onboardingComplete) {
            checkDarkMode(!colorScheme.background.isLight())
            DesktopOnboarding { sendCrashReports, openLogin ->
                if (isCrashReportingAvailable()) {
                    if (Settings.shared.desktopPendingOnboardingSentryConsent.isNotBlank()) {
                        Settings.shared.desktopPendingOnboardingSentryConsent = sendCrashReports.toString()
                    }
                    Settings.shared.sentryEnabled = sendCrashReports
                }
                Settings.shared.desktopOnboardingComplete = true
                applicationScope.launch(Dispatchers.IO) { SentryManager.initialize() }
                if (openLogin) {
                    UiState.showSignIn = true
                    UiState.showSwitchChannel = false
                }
                onboardingComplete = true
            }
            return@MetrolistTheme
        }
        val lastFmBrowser = remember { LastFmArtistBrowser().also { LastFM.renderedPageLoader = it::load } }
        LaunchedEffect(colorScheme) {
            try {
                val bg = colorScheme.background.toArgb()
                val fg = colorScheme.onSurface.toArgb()
                val border = colorScheme.outline.toArgb()
                val dark = colorScheme.background.luminance() < 0.5f
                ComposeTrayManager.setThemeColors(bg, fg, border, dark)
                if (!isLinux) {
                    window.background = colorScheme.background.toAwtColor()
                }
            } catch (_: Exception) {
            }
        }
        // The XMB fills the window, title-bar strip included: the caption buttons sit on its sky.
        key(UiState.appRefreshKey) {
            XmbDesktopHost(checkDarkMode)
        }
        Box(Modifier.fillMaxSize().windowInsetsPadding(LocalCaptionBarInsets.current.only(WindowInsetsSides.Top))) {
            LastFmArtistBrowserHost(lastFmBrowser)
            // The session-expired, playback-error and browser-failure notices are drawn by the XMB (XmbDesktopHost).
            if (UiState.isRefreshingApp) {
                // XMB Music: the wait shows as the XMB's notice band.
                XmbBusyOverlay(stringResource(Res.string.loading))
            }
            // Background messages reach the XMB as toasts (SnackbarsAsXmbToasts in XmbDesktopHost).
            XmbAppMessages(AppState.snackbarHostState, listenTogether = ListenTogetherState.listenTogetherManager)
        }
    }
}

private fun Color.toAwtColor(): AwtColor = AwtColor(red, green, blue, alpha)

@Composable
private fun WindowScope.WindowsWindowBackground(color: Color) {
    if (!OsUtil.isWindows) return
    val window = window as? ComposeWindow ?: return
    SideEffect {
        val background = color.toAwtColor()
        window.background = background
        window.contentPane.background = background
        window.findSkiaLayer()?.let { layer ->
            layer.background = background
            layer.canvas.background = background
        }
    }
}

private val isShuttingDown = AtomicBoolean(false)

// Swing's main dispatcher initializes AWT, so create it only after display scale setup.
private val applicationScope by lazy { CoroutineScope(Dispatchers.Main + SupervisorJob()) }
private val shutdownScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
private var uiVisible by mutableStateOf(true)
private val uiDisposed = CompletableDeferred<Unit>()
private val startup = DesktopStartup()
private var startupJob: Job? = null
private const val UI_DISPOSE_TIMEOUT_MS = 500L

private suspend fun startupRuntimeAvailable(): Boolean {
    var probe: Path? = null
    return try {
        probe = Files.createTempFile("metrolist-startup-", ".tmp")
        Files.write(probe, ByteArray(4096))
        Class.forName("org.sqlite.JDBC")
        DriverManager.getConnection("jdbc:sqlite::memory:").use { }
        true
    } catch (error: Throwable) {
        if (error !is Exception && error !is LinkageError) throw error
        val location = System.getProperty("java.io.tmpdir")
        val message =
            "Metrolist cannot initialize its native runtime or temporary storage.\n\n" +
                "Location: $location\n" +
                "Error: ${error.message ?: error::class.simpleName}\n\n" +
                "Free disk space or adjust the temporary directory, then restart Metrolist."
        System.err.println(message)
        error.printStackTrace(System.err)
        withTimeoutOrNull(3_000L) { startup.windowShown.await() }
        showStartupErrorDialog(message, "Metrolist startup error")
        false
    } finally {
        probe?.let { val _ = runCatching { Files.deleteIfExists(it) } }
    }
}

private fun configureLinuxWindowIdentity() {
    if (!OsUtil.isLinux) return
    System.setProperty("awt.app.id", "Metrolist")
    if (WaylandScale.isNativeWaylandActive()) return
    val _ =
        runCatching {
            // XToolkit's constructor names the X11 class after the creating thread, so create it here and then rename it.
            val toolkit = Toolkit.getDefaultToolkit()
            if (toolkit.javaClass.name != "sun.awt.X11.XToolkit") return@runCatching
            toolkit.javaClass.getDeclaredField("awtAppClassName").apply {
                isAccessible = true
                set(null, "Metrolist")
            }
        }
}

private fun shutdownApp(onComplete: () -> Unit) {
    synchronized(shutdownRecoveryLock) {
        if (!isShuttingDown.compareAndSet(false, true)) return
        WaylandScale.stopLauncherRecovery()
    }
    shutdownScope.launch {
        try {
            val _ = runCatching { DiscordRpcManager.destroy() }
            // Bounded: after a fatal error the composition may never dispose, and cleanup must still run.
            withTimeoutOrNull(UI_DISPOSE_TIMEOUT_MS) {
                withContext(Dispatchers.Main) { uiVisible = false }
                uiDisposed.await()
            }
            startupJob?.cancelAndJoin()
            val _ = runCatching { applicationScope.coroutineContext[Job]?.cancelAndJoin() }
            if (startup.initialized) {
                val deviceConnectRelease = launch { val _ = runCatching { DesktopDeviceConnect.manager.release() } }
                val _ = runCatching { PlayerState.release() }
                val _ = runCatching { ComposeTrayManager.cleanup() }
                val _ = runCatching { SongCacheManager.release() }
                val _ = runCatching { DownloadManager.release() }
                val _ = runCatching { SystemMediaManager.shutdown() }
                val _ = runCatching { TaskbarProgressManager.shutdown() }
                val _ = runCatching { AppState.release() }
                val _ = runCatching { PlayerState.player.release() }
                val _ = runCatching { DesktopImageLoader.release() }
                val _ = runCatching { SentryManager.shutdown() }
                deviceConnectRelease.join()
            }
            val _ = runCatching { stopKoin() }
            runCatching { flushDesktopSettings() }.onFailure { it.printStackTrace() }
            DesktopNativeCrashRecovery.cleanExit()
            val _ = runCatching { AppLogger.shutdown() }
        } finally {
            DesktopSingleInstance.release()
            runOnDesktopUiThread(onComplete)
        }
    }
}

internal fun runBoundedShutdown(
    timeoutMillis: Long = 2_000L,
    beginShutdown: ((() -> Unit) -> Unit),
    terminate: () -> Unit,
    forceTerminate: () -> Unit,
) {
    val isTerminating = AtomicBoolean(false)
    val terminateOnce = { if (isTerminating.compareAndSet(false, true)) terminate() }
    Thread({
        val _ = runCatching { Thread.sleep(timeoutMillis) }
        forceTerminate()
    }, "ShutdownWatchdog").apply {
        priority = Thread.MAX_PRIORITY
        start()
    }
    Thread({
        try {
            beginShutdown(terminateOnce)
        } catch (_: Throwable) {
            terminateOnce()
        }
    }, "ShutdownCleanup").apply {
        priority = Thread.MAX_PRIORITY
        start()
    }
}

private fun installGracefulShutdownSignals() {
    Runtime.getRuntime().addShutdownHook(
        Thread({ runBlocking { DiscordRpcManager.destroy() } }, "DiscordPresenceShutdown"),
    )
    val handler =
        SignalHandler { signal ->
            AppLogger.info("Main", "Received ${signal.name} signal, shutting down")
            runBoundedShutdown(
                beginShutdown = ::shutdownApp,
                terminate = { exitProcess(0) },
                forceTerminate = { Runtime.getRuntime().halt(0) },
            )
        }
    val _ = runCatching { Signal.handle(Signal("TERM"), handler) }
    val _ = runCatching { Signal.handle(Signal("INT"), handler) }
}

fun main() {
    main(emptyArray())
}

fun main(args: Array<String>) {
    try {
        val recoveryIndex = args.indexOf(DesktopCrashRecovery.ARGUMENT)
        val pendingReport = if (recoveryIndex < 0) runCatching { DesktopCrashRecovery.store.pendingReportId() }.getOrNull() else null
        if (recoveryIndex < 0 && pendingReport == null) DesktopCrashRecovery.install(::retryWithXWayland)
        // Xlib must enter thread-safe mode before AWT can initialize it on Linux/X11.
        // XMB Music: the XMB draws in AWT windows, so Linux stays on X11/XWayland (upstream's native
        // Wayland backend makes AWT headless).
        if (OsUtil.isLinux) initializeLinuxX11Threading()
        // The JDK reads this once when its default proxy selector initializes.
        if (OsUtil.isWindows) System.getProperties().putIfAbsent("java.net.useSystemProxies", "true")
        val _ = runCatching { System.getProperty("metrolist.cds.cache")?.let { File(it).mkdirs() } }
        startup.trace("main")
        if (recoveryIndex >= 0 || pendingReport != null) {
            // XMB Music: the crash notice is an XMB screen in its own window (the app uses AWT windows only).
            DesktopCrashRecovery.show(pendingReport ?: args.getOrElse(recoveryIndex + 1) { "" })
            return
        }
        configureDesktopJvmErrorFile()
        NativeMemoryTrimmer.limitArenasByReexec()
        runDesktopApp(args)
    } catch (error: Throwable) {
        retryWithXWayland(error)
        val handler = Thread.getDefaultUncaughtExceptionHandler() ?: throw error
        handler.uncaughtException(Thread.currentThread(), error)
    }
}

private fun exitWithStartupMessage(message: String): Nothing {
    System.err.println(message)
    showStartupErrorDialog(message, runBlocking { getString(Res.string.app_name) })
    DesktopSingleInstance.release()
    exitProcess(1)
}

private fun runDesktopApp(args: Array<String>) {
    if (OsUtil.isLinux && isOmarchy()) exitOnOmarchy()
    if (!isDesktopPlatformSupported()) {
        exitWithStartupMessage(runBlocking { getString(Res.string.desktop_platform_unsupported) })
    }
    val isLinux = OsUtil.isLinux
    if (OsUtil.isWindows) {
        WindowsAppIdentity.setProcessIdentity()
    }
    if (isLinux) {
        configureLinuxWebKitRenderer()
        if (!WaylandScale.ensureDisplay()) {
            System.err.println(runBlocking { getString(Res.string.desktop_display_unavailable) })
            exitProcess(1)
        }
    }
    System.setProperty("org.bytedeco.javacpp.maxPhysicalBytes", "0")
    System.setProperty("org.bytedeco.javacpp.maxBytes", "0")
    if (PortableMode.directory != null) {
        System.setProperty("org.bytedeco.javacpp.cachedir", File(XdgUtils.getXdgCacheHome(), "javacpp").path)
    }
    if (!DesktopSingleInstance.acquire(args)) return
    installGracefulShutdownSignals()
    DesktopBackupRestoreManager
        .applyPendingRestore(Settings.shared)
    val settings = Settings.shared
    desktopRenderApiOverride(
        choice = settings.desktopRenderBackend,
        osName = OsUtil.name,
        osArch = System.getProperty("os.arch"),
        environment = System.getenv("SKIKO_RENDER_API"),
        property = System.getProperty("skiko.renderApi"),
    )?.let { System.setProperty("skiko.renderApi", it) }
    if (OsUtil.isMac) {
        System.setProperty("apple.awt.enableTemplateImages", "true")
        // Without this AppKit keeps the Aqua (light) title bar even in Dark Mode.
        System.setProperty("apple.awt.application.appearance", "system")
        if (System.getProperty("skiko.renderApi") == null && System.getenv("SKIKO_RENDER_API") == null) {
            System.setProperty("skiko.renderApi", "METAL")
        }
        DesktopUrlHandler.install()
    }
    args.firstOrNull { DesktopUrlHandler.canHandle(it) }?.let { url ->
        DesktopUrlHandler.handleUrl(url)
    }
    if (!settings.desktopOnboardingInitialized) {
        settings.desktopOnboardingComplete = File(XdgUtils.getXdgDataHome(), "metrolist/metrolist.db").isFile
        settings.desktopOnboardingInitialized = true
    }
    if (isCrashReportingAvailable()) {
        settings.desktopPendingOnboardingSentryConsent.takeIf(String::isNotBlank)?.let { consent ->
            settings.sentryEnabled = consent.toBooleanStrict()
            settings.desktopPendingOnboardingSentryConsent = ""
        }
    }
    DesktopLocaleManager.apply(settings.appLanguage)

    if (isLinux) {
        println("[Main] Linux detected, applying display scale")
        WaylandScale.detectAndApply()
        configureLinuxWindowIdentity()
    }
    DesktopSingleInstance.startRestoreWatcher()

    // Initialize logging only after settings migration to avoid java.util.prefs/JUL class-init deadlocks.
    AppLogger.initialize(applicationScope)
    AppLogger.setEnabled(settings.enableLogging)
    if (OsUtil.isMac) allowMainQueueInAwtRunLoop()
    flushDesktopCredentialWarnings()
    startup.trace("settings")

    AppLogger.info("Main", "Metrolist starting up")
    AppLogger.info("Main", "OS: ${OsUtil.name}")
    val javaVersion = Runtime.version()
    AppLogger.info(
        "Main",
        "Java Version: feature=${javaVersion.feature()} interim=${javaVersion.interim()} " +
            "update=${javaVersion.update()} patch=${javaVersion.patch()}",
    )
    AppLogger.info("Main", "App Version: ${BuildConfig.APP_VERSION}")
    if (settings.enableLogging && System.getProperty("skiko.hardwareInfo.enabled") == null) {
        System.setProperty("skiko.hardwareInfo.enabled", "true")
    }

    val windowsIdentity =
        if (OsUtil.isWindows) {
            applicationScope.launch(Dispatchers.IO) {
                startup.firstFrame.await()
                startup.windowShown.await()
                WindowsAppIdentity.register(getString(Res.string.app_name))
            }
        } else {
            null
        }
    val systemJvmLocale = DesktopLocaleManager.systemLocale
    // Create shared snapshot state before backend coroutines or composition first access it.
    val _ = UiState
    var backendReady by mutableStateOf(false)

    suspend fun initializeBackend() {
        startup.initialize {
            if (!startupRuntimeAvailable()) {
                DesktopSingleInstance.release()
                exitProcess(1)
            }
            startup.trace("runtime")
            if (settings.enableLogging) {
                val runtime = ManagementFactory.getRuntimeMXBean()
                AppLogger.info(
                    "Runtime",
                    "vendor=${runtime.vmVendor} version=${runtime.vmVersion} arch=${System.getProperty("os.arch")} " +
                        "mode=${System.getProperty("java.vm.info")}",
                )
                val diagnosticOptions =
                    runtime.inputArguments.filter { option ->
                        option.startsWith("-XX:TieredStopAtLevel=") || option.startsWith("-XX:CICompilerCount=") ||
                            option.startsWith("-XX:ReservedCodeCacheSize=") || option.startsWith("-Xshare:") ||
                            option.startsWith("-XX:SharedArchiveFile=") || option == "-XX:+AutoCreateSharedArchive"
                    }
                AppLogger.info("Runtime", "JIT/CDS options: ${diagnosticOptions.joinToString(" ")}")
                AppLogger.info(
                    "Runtime",
                    "Skiko request: env=${System.getenv("SKIKO_RENDER_API")} property=${System.getProperty("skiko.renderApi")} " +
                        "angle=${System.getProperty("skiko.rendering.angle.enabled")}",
                )
            }
            DesktopNativeCrashRecovery.start()
            startKoin {
                modules(
                    coreModule,
                    sharedModule,
                    composeStateModule,
                )
            }
            startup.trace("koin")
            val database =
                try {
                    GlobalContext.get().get<MusicDatabase>()
                } catch (error: Exception) {
                    val downgrade =
                        generateSequence<Throwable>(error) { it.cause }.filterIsInstance<DatabaseDowngradeException>().firstOrNull()
                            ?: throw error
                    withTimeoutOrNull(3_000L) { startup.windowShown.await() }
                    exitWithStartupMessage(downgrade.message.orEmpty())
                }
            startup.trace("database")
            SongLikeState.recoverDatabaseLikes(database)
            startup.trace("likes")
            SongMetadataState.bind(database, applicationScope)
            PendingPlaylistAdds.bind(database, applicationScope)
            applicationScope.launch(Dispatchers.IO) {
                runCatching { HistoryRepository.clearQueuedScrobbles() }
                    .onFailure { AppLogger.warning("Main", "Failed to clear legacy queued scrobbles", it) }
            }

            // Load independent HTTP/scrobble, storage index, playback, Home, and session state concurrently on IO.
            // Keep object initializers acyclic: PlayerState reads SongCacheManager/DownloadManager, which must not reach back to PlayerState.
            coroutineScope {
                launch {
                    LastFM.initialize(
                        apiKey = BuildConfig.LASTFM_API_KEY,
                        secret = BuildConfig.LASTFM_SECRET,
                    )
                    LastFM.sessionKey = settings.lastFmSession.ifBlank { null }
                    ScrobbleSessions.restorePersistedAccounts()
                    GlobalYouTube.applyContentRegion(
                        contentCountry = settings.contentCountry,
                        contentLanguage = settings.contentLanguage,
                        systemLocale = systemJvmLocale,
                    )
                }
                launch {
                    SongCacheManager.cacheDir
                    LibraryState.downloadStates
                }
                launch {
                    PlayerState.player
                    SongLikeState.likedSongIds.value
                    LyricsState.currentLyricsEntries
                }
                launch {
                    HomeState.uiState
                }
                launch {
                    DesktopDeviceConnect.manager
                    ListenTogetherState.listenTogetherManager
                }
                if (OsUtil.isWindows) {
                    launch {
                        listOf("previous.ico", "play.ico", "pause.ico", "next.ico").forEach { IconResources.toTempFile(it) }
                    }
                }
            }
            startup.trace("services")
        }

        fun fetchAnonymousVisitorData() {
            applicationScope.launchVisitorDataFetch(
                shouldFetch = !settings.credentialsPending && settings.innerTubeCookie.isBlank() && settings.visitorData.isBlank(),
                fetch = {
                    AppLogger.info("Main", "Fetching visitor data for unauthenticated user...")
                    GlobalInnerTube.instance.fetchFreshVisitorData()
                },
                save = saveVisitorData@{
                    if (settings.credentialsPending || settings.innerTubeCookie.isNotBlank() ||
                        settings.visitorData.isNotBlank()
                    ) {
                        return@saveVisitorData
                    }
                    settings.visitorData = it
                    GlobalYouTube.updateSession(
                        cookie = settings.innerTubeCookie,
                        visitorData = it,
                        dataSyncId = settings.dataSyncId,
                        authUser = settings.innerTubeAuthUser,
                        useLoginForBrowse = false,
                    )
                    AppLogger.info("Main", "Visitor data fetched")
                },
                onBlank = { AppLogger.warning("Main", "Visitor data fetch returned null/blank") },
                onFailure = { AppLogger.warning("Main", "Visitor data fetch failed", it) },
            )
        }
        fetchAnonymousVisitorData()

        AuthState.loadSession()
        PlayerState.onDependenciesReady()
        if (!settings.credentialsPending || (!isLinux && !OsUtil.isMac)) {
            PlayerState.onSessionReady()
        }
        if (isLinux || OsUtil.isMac) {
            applicationScope.launch(Dispatchers.IO) {
                var retryDelayMs = 1_000L
                while (true) {
                    when (recoverDesktopCredentials()) {
                        null -> {
                            if (!settings.credentialsPending) {
                                withContext(Dispatchers.Main) { PlayerState.onSessionReady() }
                            }
                            if (!isLinux || !awaitDesktopCredentialChanges()) break
                            retryDelayMs = 1_000L
                        }

                        true -> {
                            withContext(Dispatchers.Main) {
                                refreshRecoveredDesktopCredentials()
                                ScrobbleSessions.restorePersistedAccounts()
                                if (settings.enableDiscordIntegration) {
                                    DiscordRpcManager.init(GlobalYouTube.client)
                                }
                                settings.discordAccessToken.takeIf { it.isNotBlank() }?.let(DiscordRpcManager::reconnectWithToken)
                                GlobalYouTube.applyContentRegion(
                                    contentCountry = settings.contentCountry,
                                    contentLanguage = settings.contentLanguage,
                                    systemLocale = systemJvmLocale,
                                )
                                AuthState.loadSession()
                                fetchAnonymousVisitorData()
                                if (!settings.credentialsPending) {
                                    PlayerState.onSessionReady()
                                }
                            }
                            if (settings.deviceConnectEnabled) {
                                applicationScope.launch(Dispatchers.Default) {
                                    DesktopDeviceConnect.manager.restoreIfEnabled(Unit)
                                    DesktopDeviceConnect.manager.refreshPairingState()
                                }
                            }
                            if (!isLinux) break
                            retryDelayMs = 1_000L
                        }

                        false -> {
                            retryDelayMs = (retryDelayMs * 2).coerceAtMost(30_000L)
                            delay(retryDelayMs)
                        }
                    }
                }
            }
        }
        if (settings.deviceConnectEnabled && (!settings.credentialsPending || isLinux)) {
            applicationScope.launch(Dispatchers.Default) { DesktopDeviceConnect.manager.restoreIfEnabled(Unit) }
        }

        backendReady = true
        startup.appFrame.await()
        DesktopAutomaticBackupScheduler.start(applicationScope)
        applicationScope.launch(Dispatchers.IO) {
            try {
                SongCacheManager.reconcileStorage()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLogger.warning("Main", "Failed to reconcile song cache", error)
            }
        }
        applicationScope.launch(Dispatchers.IO) {
            if (settings.desktopOnboardingComplete) SentryManager.initialize()
            SentryManager.reportPlaybackClientStats()
        }
        applicationScope.launch {
            observeDiscordInitialization { DiscordRpcManager.init(GlobalYouTube.client) }
        }
        SkiaCacheCleaner.initialize()
        NativeMemoryTrimmer.initialize()
    }

    if (WaylandScale.isWayland() && !Settings.shared.waylandDefaultFrameApplied) {
        Settings.shared.enableSystemWindowFrame = true
        Settings.shared.waylandDefaultFrameApplied = true
    }
    if (OsUtil.isMac && !Settings.shared.macDefaultFrameApplied) {
        Settings.shared.enableSystemWindowFrame = true
        Settings.shared.macDefaultFrameApplied = true
    }
    val useSystemWindowFrame = Settings.shared.enableSystemWindowFrame

    applicationScope.launch(Dispatchers.IO) { ThemeUtils.observeSystemTheme() }
    startupJob = applicationScope.launch { initializeBackend() }

    startup.trace("ui-start")
    application {
        if (!uiVisible) {
            SideEffect { uiDisposed.complete(Unit) }
            LaunchedEffect(Unit) { awaitCancellation() }
            return@application
        }
        var integrationsReady by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            startup.appFrame.await()
            integrationsReady = true
        }
        val savedWidth = Settings.shared.savedWidth
        val savedHeight = Settings.shared.savedHeight

        val windowPlacement =
            remember {
                WindowPlacement.entries.firstOrNull { it.name == Settings.shared.desktopWindowPlacement } ?: WindowPlacement.Floating
            }
        val savedPosition =
            remember {
                restoreWindowPosition(
                    Settings.shared.desktopWindowPosition,
                    GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds },
                )
            }

        val floatingPosition = savedPosition?.let { WindowPosition(it.x.dp, it.y.dp) } ?: WindowPosition(Alignment.Center)
        val floatingSize = DpSize(savedWidth.coerceAtLeast(800).dp, savedHeight.coerceAtLeast(500).dp)
        // XMB Music: a window that opens full screen or maximized is created there, so it doesn't
        // appear at its normal size first and then jump.
        val startBounds =
            remember {
                runCatching {
                    windowStartBounds(
                        windowPlacement,
                        savedPosition,
                        GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { device ->
                            val config = device.defaultConfiguration
                            val insets =
                                java.awt.Toolkit
                                    .getDefaultToolkit()
                                    .getScreenInsets(config)
                            val bounds = config.bounds
                            DisplayArea(
                                bounds,
                                java.awt.Rectangle(
                                    bounds.x + insets.left,
                                    bounds.y + insets.top,
                                    bounds.width - insets.left - insets.right,
                                    bounds.height - insets.top - insets.bottom,
                                ),
                            )
                        },
                    )
                }.getOrNull()
            }
        val windowState =
            rememberWindowState(
                placement = windowPlacement,
                position = startBounds?.let { WindowPosition(it.x.dp, it.y.dp) } ?: floatingPosition,
                size = startBounds?.let { DpSize(it.width.dp, it.height.dp) } ?: floatingSize,
            )
        // Leaving full screen or maximized the first time goes back to the saved normal size.
        var floatingRestored by remember { mutableStateOf(startBounds == null) }
        LaunchedEffect(windowState.placement) {
            if (!floatingRestored && windowState.placement == WindowPlacement.Floating) {
                floatingRestored = true
                windowState.size = floatingSize
                windowState.position = floatingPosition
            }
        }

        var lastFloatingSize by remember { mutableStateOf(floatingSize) }
        var lastFloatingPosition by remember { mutableStateOf(floatingPosition) }
        SideEffect {
            if (floatingRestored && windowState.placement == WindowPlacement.Floating) {
                lastFloatingSize = windowState.size
                lastFloatingPosition = windowState.position
            }
        }
        DisposableEffect(windowState) {
            onDispose {
                Settings.shared.savedWidth = lastFloatingSize.width.value.toInt()
                Settings.shared.savedHeight = lastFloatingSize.height.value.toInt()
                (lastFloatingPosition as? WindowPosition.Absolute)?.let {
                    Settings.shared.desktopWindowPosition = "${it.x.value.toInt()},${it.y.value.toInt()}"
                }
                Settings.shared.desktopWindowPlacement = windowState.placement.name
            }
        }

        val lastNormalPlacement =
            remember {
                mutableStateOf(windowPlacement.takeUnless { it == WindowPlacement.Fullscreen } ?: WindowPlacement.Floating)
            }

        LaunchedEffect(windowState.placement) {
            if (windowState.placement != WindowPlacement.Fullscreen) {
                lastNormalPlacement.value = windowState.placement
            }
            UiState.isMaximized =
                windowState.placement == WindowPlacement.Maximized || windowState.placement == WindowPlacement.Fullscreen
            UiState.isNativeFullscreen = windowState.placement == WindowPlacement.Fullscreen
        }

        @Suppress("DEPRECATION")
        val logoPainter = painterResource("logo.svg")
        val iconColor =
            UiState.seedColor

        val dynamicIcon =
            remember(iconColor) {
                object : Painter() {
                    override val intrinsicSize: Size = Size(256f, 256f)

                    override fun DrawScope.onDraw() {
                        drawCircle(
                            brush =
                                Brush.linearGradient(
                                    colors =
                                        listOf(
                                            iconColor.copy(alpha = 0.8f),
                                            iconColor,
                                            iconColor.copy(alpha = 0.6f),
                                        ),
                                    start = Offset(0f, 0f),
                                    end = Offset(size.width, size.height),
                                ),
                            radius = size.minDimension / 2,
                            center = center,
                        )

                        drawCircle(
                            color = iconColor,
                            radius = size.minDimension / 2.5f,
                            center = center,
                        )

                        with(logoPainter) {
                            val logoSize = size * 0.75f
                            val offset =
                                Offset((size.width - logoSize.width) / 2f, (size.height - logoSize.height) / 2f)
                            translate(offset.x, offset.y) {
                                draw(
                                    logoSize,
                                    colorFilter =
                                        ColorFilter
                                            .tint(
                                                color =
                                                    if (ColorUtils.calculateLuminance(iconColor.toArgb()) > 0.4) {
                                                        Color(
                                                            red = (iconColor.red / 255) * (32 / 255),
                                                            green = (iconColor.green / 255) * (32 / 255),
                                                            blue = (iconColor.blue / 255) * (32 / 255),
                                                        )
                                                    } else {
                                                        Color.White
                                                    },
                                            ),
                                )
                            }
                        }
                    }
                }
            }

        fun minimizeToTrayOrClose() {
            if (Settings.shared.minimizeToTrayOnClose) {
                ComposeTrayManager.hideWindow()
            } else {
                shutdownApp { exitProcess(0) }
            }
        }

        Window(
            onCloseRequest = { minimizeToTrayOrClose() },
            title = if (BuildConfig.DEBUG) "Metrolist Debug" else "Metrolist",
            state = windowState,
            undecorated = isLinux && !useSystemWindowFrame,
            transparent = false,
            icon = dynamicIcon,
        ) {
            if (!startup.windowShown.isCompleted) SideEffect { startup.traceOnce("window-composed") }
            val desktopScope = rememberDesktopFrameScope()
            // XMB Music: the title-bar-less Windows frame, set up before the window is first shown
            // and shared by the startup sky and the XMB, so the window keeps one style throughout.
            val windowsFrame =
                remember(window) {
                    if (!OsUtil.isWindows || !isWindows10OrLater()) return@remember null
                    runCatching {
                        if (!window.isDisplayable) window.addNotify()
                        WindowsFrameHolder(window)
                    }.onFailure { AppLogger.warning("Main", "Could not set up the window frame early", it) }
                        .getOrNull()
                }
            LaunchedEffect(window) {
                while (!window.isShowing) delay(16L)
                startup.traceOnce("window-shown")
                startup.windowShown.complete(Unit)
                startup.firstFrame.await()
                AppLogger.info(
                    "Main",
                    "Skiko render API: requested=${System.getenv("SKIKO_RENDER_API") ?: System.getProperty("skiko.renderApi") ?: "AUTO"} " +
                        "actual=${window.findSkiaLayer()?.renderApi}",
                )
            }
            if (!backendReady) {
                desktopScope.DesktopDensityProvider {
                    MetrolistTheme(seedColor = UiState.seedColor) {
                        WindowsWindowBackground(Color.Black)
                        val shell: @Composable () -> Unit = {
                            // XMB Music: the XMB's sky while the app starts.
                            XmbBackdropScreen(
                                Modifier.fillMaxSize().drawWithContent {
                                    drawContent()
                                    startup.frameDrawn(backendReady = false)
                                },
                            ) { _, _ -> }
                        }
                        if (isLinux) {
                            LinuxWindowFrame(
                                onCloseRequest = { minimizeToTrayOrClose() },
                                darkTheme = !MaterialTheme.colorScheme.background.isLight(),
                                state = windowState,
                            ) { _, _ -> shell() }
                        } else {
                            shell()
                        }
                    }
                }
                return@Window
            }
            LaunchedEffect(window) {
                runCatching {
                    val icon =
                        withContext(Dispatchers.IO) {
                            Thread
                                .currentThread()
                                .contextClassLoader
                                .getResourceAsStream("logo.png")
                                ?.use(ImageIO::read)
                        }
                    if (icon != null) (window as? Frame)?.iconImage = icon
                }
            }

            LaunchedEffect(Unit) {
                try {
                    window.minimumSize = java.awt.Dimension(800, 500)
                } catch (_: Exception) {
                }
            }

            DisposableEffect(useSystemWindowFrame) {
                if (OsUtil.isMac && !useSystemWindowFrame) {
                    try {
                        val rootPane = window.rootPane
                        rootPane.putClientProperty("apple.awt.fullWindowContent", true)
                        rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                        rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
                        rootPane.putClientProperty("apple.awt.draggableWindowBackground", false)
                    } catch (_: Exception) {
                    }
                }
                onDispose { }
            }

            val placementBeforeMinimize = remember { mutableStateOf<WindowPlacement?>(null) }

            LaunchedEffect(windowState.isMinimized) {
                if (windowState.isMinimized) {
                    placementBeforeMinimize.value = windowState.placement
                } else {
                    placementBeforeMinimize.value?.let { saved ->
                        windowState.placement = saved
                        placementBeforeMinimize.value = null
                    }
                }
            }

            DisposableEffect(window) {
                UiState.isWindowFocused = window.isFocused
                var preMinimizePlacement: WindowPlacement? = null

                val listener =
                    object : WindowAdapter() {
                        override fun windowActivated(e: WindowEvent?) {
                            UiState.isWindowFocused = true
                        }

                        override fun windowDeactivated(e: WindowEvent?) {
                            UiState.isWindowFocused = false
                        }

                        override fun windowIconified(e: WindowEvent?) {
                            preMinimizePlacement = windowState.placement
                            ComposeTrayManager.setWindowVisible(false)
                        }

                        override fun windowDeiconified(e: WindowEvent?) {
                            ComposeTrayManager.setWindowVisible(true)
                            preMinimizePlacement?.let { targetPlacement ->
                                SwingUtilities.invokeLater {
                                    windowState.placement = targetPlacement
                                }
                            }
                        }
                    }
                window.addWindowListener(listener)

                // AppKit changes fullscreen outside Compose; defer until windowState.placement catches up.
                val windowStateListener =
                    java.awt.event.WindowStateListener { _ ->
                        if (OsUtil.isMac) {
                            SwingUtilities.invokeLater {
                                val isFs = windowState.placement == WindowPlacement.Fullscreen
                                UiState.isNativeFullscreen = isFs
                                UiState.isMaximized = windowState.placement == WindowPlacement.Maximized ||
                                    windowState.placement == WindowPlacement.Fullscreen
                            }
                        }
                    }
                window.addWindowStateListener(windowStateListener)

                var preFullscreenSize: java.awt.Dimension? = null
                var preFullscreenLocation: java.awt.Point? = null

                val componentListener =
                    object : java.awt.event.ComponentAdapter() {
                        override fun componentResized(e: java.awt.event.ComponentEvent?) {
                            if (OsUtil.isMac) {
                                val isFs = windowState.placement == WindowPlacement.Fullscreen
                                if (!isFs) {
                                    preFullscreenSize = window.size
                                    preFullscreenLocation = window.location
                                }
                                UiState.isNativeFullscreen = isFs
                            }
                        }

                        override fun componentMoved(e: java.awt.event.ComponentEvent?) {
                            if (OsUtil.isMac) {
                                if (windowState.placement != WindowPlacement.Fullscreen) {
                                    preFullscreenLocation = window.location
                                }
                                if (!useSystemWindowFrame && windowState.placement == WindowPlacement.Floating &&
                                    !UiState.isMaximized
                                ) {
                                    try {
                                        val config = window.graphicsConfiguration ?: return
                                        val insets =
                                            java.awt.Toolkit
                                                .getDefaultToolkit()
                                                .getScreenInsets(config)
                                        val minTopY = insets.top
                                        if (window.y < minTopY) {
                                            window.setLocation(window.x, minTopY)
                                        }
                                    } catch (_: Exception) {
                                    }
                                }
                            }
                        }
                    }
                window.addComponentListener(componentListener)

                onDispose {
                    window.removeWindowListener(listener)
                    window.removeWindowStateListener(windowStateListener)
                    window.removeComponentListener(componentListener)
                }
            }

            LaunchedEffect(window) {
                startup.appFrame.await()
                windowsIdentity?.join()
                SystemMediaManager.onQuit = {
                    AppLogger.info("Main", "Media controls requested quit, shutting down")
                    shutdownApp { exitProcess(0) }
                }
                SystemMediaManager.initialize()
                SystemMediaManager.onRaise = ComposeTrayManager::showWindow
            }

            LaunchedEffect(window) {
                ComposeTrayManager.initialize(windowState, window) {
                    shutdownApp { exitProcess(0) }
                }
                DesktopSingleInstance.setRestoreHandler { payload ->
                    ComposeTrayManager.showWindow()
                    if (DesktopUrlHandler.canHandle(payload)) {
                        DesktopUrlHandler.handleUrl(payload)
                    }
                }
                startup.appFrame.await()
                if (!OsUtil.isMac) withContext(Dispatchers.IO) { DesktopUrlHandler.install() }
                DesktopUrlHandler.onUiReady()
            }

            if (OsUtil.isMac) {
                DisposableEffect(Unit) {
                    val reopenListener =
                        AppReopenedListener {
                            ComposeTrayManager.showWindow()
                        }
                    runCatching {
                        if (Desktop.isDesktopSupported()) {
                            Desktop.getDesktop().addAppEventListener(reopenListener)
                        }
                    }
                    onDispose {
                        runCatching {
                            if (Desktop.isDesktopSupported()) {
                                Desktop.getDesktop().removeAppEventListener(reopenListener)
                            }
                        }
                    }
                }
            }

            LaunchedEffect(UiState.restartRequested) {
                if (UiState.restartRequested) {
                    AppLogger.info("Main", "Restarting application for setting change")
                    shutdownApp {
                        DesktopBackupRestoreManager
                            .restart()
                            .getOrElse { exitProcess(1) }
                    }
                }
            }

            LaunchedEffect(UiState.updateManagerStarted) {
                if (UiState.updateManagerStarted) {
                    AppLogger.info("Main", "Update manager started, shutting down")
                    shutdownApp { exitProcess(0) }
                }
            }

            fun onClose() {
                if (Settings.shared.minimizeToTrayOnClose) {
                    ComposeTrayManager.hideWindow()
                } else {
                    AppLogger.info("Main", "Application shutting down")
                    shutdownApp { exitProcess(0) }
                }
            }

            val areWeInDarkMode = remember { mutableStateOf(false) }

            CompositionLocalProvider(LocalWindowsFrame provides windowsFrame) {
                desktopScope.DesktopDensityProvider {
                    Box(
                        Modifier.fillMaxSize().drawWithContent {
                            drawContent()
                            startup.frameDrawn(backendReady = true)
                        },
                    ) {
                        WindowVisibility(desktopScope, windowState, windowShown = ComposeTrayManager.windowVisible) {
                            val mainWindowVisibility = LocalVisualWorkActive.current
                            LaunchedEffect(mainWindowVisibility) {
                                try {
                                    mainWindowVisibility.collect(PlayerState::setVideoWindowVisible)
                                } finally {
                                    PlayerState.setVideoWindowVisible(false)
                                }
                            }
                            desktopScope.WindowFrame(
                                onCloseRequest = { onClose() },
                                lastNormalPlacement = lastNormalPlacement.value,
                                darkTheme = areWeInDarkMode.value,
                                state = windowState,
                            ) { _, contentInset, onMaximized, toggleFullscreen ->
                                CompositionLocalProvider(LocalCaptionBarInsets provides contentInset) {
                                    App(
                                        onMaximized = { onMaximized() },
                                        toggleWindowFullscreen = toggleFullscreen,
                                        checkDarkMode = { areWeInDarkMode.value = it },
                                        isLinux = isLinux,
                                        integrationsReady = integrationsReady,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (integrationsReady) {
            val awtScope = this
            val trayScope =
                remember(awtScope) {
                    object : DesktopApplicationScope {
                        override val awtApplicationScope = awtScope
                        override val taoApplicationScope: TaoApplicationScope? = null

                        override fun exitApplication() = awtScope.exitApplication()
                    }
                }
            with(ComposeTrayManager) { trayScope.TrayIcon() }
        }
    }
}

private val shutdownRecoveryLock = Any()

private fun showStartupErrorDialog(
    message: String,
    title: String,
) {
    if (GraphicsEnvironment.isHeadless()) return
    val show = {
        runCatching {
            JOptionPane.showMessageDialog(null, message, title, JOptionPane.ERROR_MESSAGE)
        }
    }
    if (SwingUtilities.isEventDispatchThread()) {
        val _ = show()
    } else {
        val _ = runCatching { SwingUtilities.invokeAndWait { val _ = show() } }
    }
}

private val waylandFallbackAttempted = AtomicBoolean(false)

private fun retryWithXWayland(error: Throwable) {
    synchronized(shutdownRecoveryLock) {
        if (!OsUtil.isLinux || !WaylandScale.isNativeWaylandActive() || isShuttingDown.get()) return
        val hasX11Display =
            !System.getenv("DISPLAY").isNullOrBlank() ||
                System.getenv("XDG_RUNTIME_DIR")?.let { File(it, "x11-display").isFile } == true
        if (!hasX11Display || !waylandFallbackAttempted.compareAndSet(false, true)) return
        System.err.println("[Main] Wayland failed, retrying with XWayland: ${error.javaClass.simpleName}")
        val recordedWaylandAttempt = System.getenv("METROLIST_WAYLAND_ATTEMPT_FILE")?.let { File(it).length() > 0 } == true
        if (WaylandScale.hasLauncherSupervisor() && recordedWaylandAttempt) {
            // Let the launcher keep ownership of the replacement process and terminal signals.
            DesktopCrashRecovery.saveRecoveredFailure(error)
            Runtime.getRuntime().halt(1)
        }
        val result =
            runCatching {
                val builder = ProcessBuilder(desktopRestartCommand()).prepareDesktopRelaunch(resetWaylandFallback = false)
                builder.environment()["METROLIST_WAYLAND_FALLBACK"] = builder.environment()["METROLIST_USE_WAYLAND"].orEmpty()
                builder.environment()["METROLIST_USE_WAYLAND"] = "0"
                builder.environment()["GDK_BACKEND"] = "x11"
                DesktopSingleInstance.release()
                builder.inheritIO().start()
            }
        if (result.isSuccess) {
            DesktopCrashRecovery.saveRecoveredFailure(error)
            Runtime.getRuntime().halt(0)
        }
        System.err.println("[Main] XWayland retry failed: ${result.exceptionOrNull()?.javaClass?.simpleName}")
    }
}

private fun exitOnOmarchy(): Nothing {
    val message = runBlocking { getString(Res.string.desktop_omarchy_unsupported) }
    System.err.println("$message $STOP_OMARCHY_URL")
    if (!GraphicsEnvironment.isHeadless()) {
        val _ =
            runCatching {
                val learnMore = runBlocking { getString(Res.string.learn_more) }
                val choice =
                    JOptionPane.showOptionDialog(
                        null,
                        message,
                        runBlocking { getString(Res.string.app_name) },
                        JOptionPane.DEFAULT_OPTION,
                        JOptionPane.ERROR_MESSAGE,
                        null,
                        arrayOf(learnMore, runBlocking { getString(Res.string.close) }),
                        learnMore,
                    )
                if (choice == 0) openStopOmarchy()
            }
    }
    DesktopSingleInstance.release()
    exitProcess(1)
}
