package dev.ricketymajor.bare.home

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalContext
import dev.ricketymajor.bare.avisos.AvisosService
import dev.ricketymajor.bare.ui.tui.TuiItem
import kotlinx.coroutines.delay

/** "▶ radiohead — nude  2:31/4:15"; ‖ when paused; no time without a duration. */
fun musicLine(artist: String?, title: String?, positionMs: Long, durationMs: Long, playing: Boolean): String {
    val name = listOfNotNull(artist, title).filter { it.isNotBlank() }.joinToString(" — ").lowercase()
    val time = if (durationMs > 0) "  ${mss(positionMs.coerceIn(0, durationMs))}/${mss(durationMs)}" else ""
    return "${if (playing) "▶" else "‖"} $name$time"
}

private fun mss(ms: Long) = "%d:%02d".format(ms / 60_000, ms / 1_000 % 60)

private data class Track(
    val pkg: String,
    val artist: String?,
    val title: String?,
    val durationMs: Long,
    val state: PlaybackState?,
)

private fun trackOf(c: MediaController) = Track(
    pkg = c.packageName,
    artist = c.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST),
    title = c.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE),
    durationMs = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
    state = c.playbackState,
)

/** SPEC M0: the active media session (Spindle or any player). Tap opens the player. */
@Composable
fun MusicLine() {
    val context = LocalContext.current
    var track by remember { mutableStateOf<Track?>(null) }
    DisposableEffect(Unit) {
        val msm = context.getSystemService(MediaSessionManager::class.java)
        val listener = ComponentName(context, AvisosService::class.java)
        var controller: MediaController? = null
        val callback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) { track = controller?.let(::trackOf) }
            override fun onPlaybackStateChanged(state: PlaybackState?) { track = controller?.let(::trackOf) }
            override fun onSessionDestroyed() { track = null }
        }
        fun pick(sessions: List<MediaController>?) {
            controller?.unregisterCallback(callback)
            controller = sessions?.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: sessions?.firstOrNull()
            controller?.registerCallback(callback, Handler(Looper.getMainLooper()))
            track = controller?.let(::trackOf)
        }
        val onChange = MediaSessionManager.OnActiveSessionsChangedListener { pick(it) }
        // Needs notification access (AvisosService); without it there is simply no music line.
        val granted = try {
            msm.addOnActiveSessionsChangedListener(onChange, listener)
            pick(msm.getActiveSessions(listener))
            true
        } catch (e: SecurityException) {
            false
        }
        onDispose {
            if (granted) msm.removeOnActiveSessionsChangedListener(onChange)
            controller?.unregisterCallback(callback)
        }
    }
    track?.let { t -> TrackLine(t) { open(context, t.pkg) } }
}

@Composable
private fun TrackLine(t: Track, onClick: () -> Unit) {
    val playing = t.state?.state == PlaybackState.STATE_PLAYING
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    // Design F1: ticks only while home is drawn and something plays. withFrameMillis suspends while the
    // activity is stopped (Compose pauses the frame clock), so this never runs in the background.
    LaunchedEffect(playing, t) {
        while (playing) {
            withFrameMillis { now = SystemClock.elapsedRealtime() }
            delay(1_000)
        }
    }
    val pos = t.state?.let { s ->
        if (playing) s.position + ((now - s.lastPositionUpdateTime) * s.playbackSpeed).toLong() else s.position
    } ?: 0L
    TuiItem(musicLine(t.artist, t.title, pos, t.durationMs, playing), onClick = onClick)
}

private fun open(context: Context, pkg: String) {
    context.packageManager.getLaunchIntentForPackage(pkg)?.let(context::startActivity)
}
