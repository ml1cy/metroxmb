package com.metrolist.shared.xmb

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import com.metrolist.shared.deviceconnect.DeviceConnectManager
import com.metrolist.shared.listentogether.ListenTogetherManager
import com.metrolist.shared.model.LyricsEntry
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.state.SongLikeState
import com.metrolist.shared.ui.TokenLoginCredentials
import com.metrolist.shared.ui.playback.PlaybackController
import com.metrolist.shared.ui.settings.SettingsPageId
import com.metrolist.shared.ui.settings.SharedIntegrationsHost
import com.metrolist.shared.ui.settings.SharedSettingsHost
import com.metrolist.shared.xmb.adapters.XmbMusicSource
import com.metrolist.shared.xmb.adapters.XmbPlaylists
import com.metrolist.shared.xmb.adapters.XmbSearch
import com.metrolist.shared.xmb.logs.XmbLogs
import com.metrolist.shared.xmb.settings.XmbSystemPages
import kotlinx.coroutines.flow.StateFlow

/** Platform downloads, where the platform has them. */
interface XmbDownloads {
    val downloadedSongIds: StateFlow<Set<String>>

    fun download(song: SongItem)

    fun remove(song: SongItem)
}

/**
 * The platform's sign-in flows. The account the Users column shows comes from `Settings.shared`
 * (name, email, picture, cookie), which these flows update.
 */
interface XmbAccount {
    fun signIn()

    fun switchChannel()

    fun signOut()

    /** A token sign-in was saved ([xmbTokenSignIn]); the platform reloads what depends on the account. */
    fun tokenSaved(credentials: TokenLoginCredentials) {}
}

/**
 * The settings registry's host for this platform ([host] is read in composition, so a host backed
 * by state stays current) and the platform parts of the custom pages the XMB draws itself
 * ([system]). Pages the XMB doesn't draw are left out of the column.
 */
class XmbSettingsHost(
    val host: () -> SharedSettingsHost,
    val system: XmbSystemPages? = null,
    /** The integrations host (Discord, scrobbling, Device Connect, car lights), whose pages join the settings column. */
    val integrations: (@Composable () -> SharedIntegrationsHost)? = null,
)

/** The integrations registry's pages, which open the stock integrations screen rather than settings. */
val XMB_INTEGRATION_PAGES =
    setOf(
        SettingsPageId.DISCORD,
        SettingsPageId.SCROBBLING,
        SettingsPageId.CAR_LIGHTS,
        SettingsPageId.DEVICE_CONNECT,
        SettingsPageId.LISTEN_TOGETHER,
    )

/** The platform's music video surface: draws the playing video's frames, scaled to fit. */
interface XmbVideo {
    @Composable
    fun Surface(modifier: Modifier)
}

/**
 * The platform's lyrics: [request] fetches a song's lyrics, [lines] returns them once loaded (null
 * while loading or for another song). Reads are snapshot state, so a view recomposes when they arrive.
 */
interface XmbLyrics {
    fun request(song: SongItem)

    fun lines(songId: String): List<LyricsEntry>?
}

/** The player's volume, 0 to 1, for the volume and mute shortcuts. */
interface XmbVolume {
    val level: Float

    fun set(level: Float)
}

/**
 * Background images (Theme Settings): [pick] asks the user for an image file and passes its
 * path on; [load] reads one (null when it can't).
 */
interface XmbWallpaper {
    fun pick(onPicked: (String) -> Unit)

    suspend fun load(path: String): ImageBitmap?
}

/** Listen Together: the platform's room manager, and a way to copy the invite link. */
class XmbListenTogether(
    val manager: ListenTogetherManager,
    val copyText: (String) -> Unit,
)

/**
 * What the XMB needs from its host: the platform's playback controller, the source for
 * drill-down lists, and optionally downloads, search, settings, sign-in, video, lyrics and
 * Listen Together. Likes go through the
 * shared [SongLikeState], like the stock menus.
 */
class XmbServices(
    val playback: PlaybackController,
    val music: XmbMusicSource,
    val downloads: XmbDownloads? = null,
    val isLiked: (String) -> Boolean = SongLikeState::isLiked,
    val toggleLike: (SongItem) -> Unit = { SongLikeState.toggleLike(it) },
    val search: XmbSearch? = null,
    val settings: XmbSettingsHost? = null,
    val account: XmbAccount? = null,
    val video: XmbVideo? = null,
    val lyrics: XmbLyrics? = null,
    val listenTogether: XmbListenTogether? = null,
    /** Device Connect: the user's other devices, listed with the cast devices to move playback to. */
    val deviceConnect: DeviceConnectManager? = null,
    /** Playlists for Add to Playlist; null hides the option. */
    val playlists: XmbPlaylists? = null,
    /** Identify Song (Android's microphone recognition); null hides it. */
    val recognition: XmbRecognition? = null,
    val volume: XmbVolume? = null,
    val wallpaper: XmbWallpaper? = null,
    /** Export and log files for Settings > Logs; null leaves the page to the recent entries. */
    val logs: XmbLogs? = null,
)
