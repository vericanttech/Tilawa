package com.tilawa.app.audio

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.tilawa.app.data.Mushaf
import java.util.Locale

/**
 * Streams Mishary Rashid Alafasy's recitation from Quran Foundation, one ayah per file, as a playlist so the
 * next ayahs buffer before the current one ends. The files stay on the provider's host (its terms forbid
 * rehosting). Same behaviour as RecitationPlayer on iOS.
 */
object Recitation {
    const val RECITER = "Mishary Rashid Alafasy"
    private const val FOLDER = "https://verses.quran.foundation/Alafasy/mp3/"

    /** The ayah playing (or paused on), null when stopped. */
    var current by mutableStateOf<Mushaf.Ref?>(null)
        private set

    /** Whether it's playing, or about to once buffered. */
    var wantsPlayback by mutableStateOf(false)
        private set

    /** The last start failed (usually no connection); cleared by the next start. */
    var failed by mutableStateOf(false)
        private set

    private var context: Context? = null
    private var player: ExoPlayer? = null
    private var refs: List<Mushaf.Ref> = emptyList()

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
            current = item?.mediaId?.let(::parse)
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            wantsPlayback = playWhenReady
        }

        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_ENDED) stop()
        }

        override fun onPlayerError(error: PlaybackException) {
            stop()
            failed = true
        }
    }

    private fun player(): ExoPlayer? {
        player?.let { return it }
        val ctx = context ?: return null
        return ExoPlayer.Builder(ctx)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
            .also { it.addListener(listener); player = it }
    }

    fun toggleVerse(ref: Mushaf.Ref) {
        if (current == ref) toggle() else selectSequence(listOf(ref))
    }

    fun toggleSequence(refs: List<Mushaf.Ref>, startingAt: Int = 0) {
        if (current != null && current in refs) toggle() else selectSequence(refs, startingAt)
    }

    fun selectSequence(refs: List<Mushaf.Ref>, startingAt: Int = 0, autoplay: Boolean = true) {
        if (startingAt !in refs.indices) return
        val p = player() ?: return
        failed = false
        if (refs == this.refs && p.mediaItemCount == refs.size) {
            p.seekTo(startingAt, 0L)
        } else {
            this.refs = refs
            p.setMediaItems(refs.map(::item), startingAt, 0L)
        }
        p.prepare()
        p.playWhenReady = autoplay
        current = refs[startingAt]
        wantsPlayback = autoplay
    }

    fun pause() {
        player?.playWhenReady = false
        wantsPlayback = false
    }

    fun stop() {
        player?.run {
            playWhenReady = false
            stop()
            clearMediaItems()
        }
        refs = emptyList()
        current = null
        wantsPlayback = false
        failed = false
    }

    private fun toggle() {
        val p = player ?: return
        if (wantsPlayback) pause() else {
            if (p.playbackState == Player.STATE_IDLE) p.prepare()
            p.playWhenReady = true
            wantsPlayback = true
        }
    }

    private fun item(ref: Mushaf.Ref): MediaItem {
        // The provider's files use three digits each for surah and ayah: 067001.mp3 is Al-Mulk 67:1.
        val file = String.format(Locale.ROOT, "%03d%03d.mp3", ref.surah, ref.ayah)
        return MediaItem.Builder().setMediaId("${ref.surah}:${ref.ayah}").setUri(FOLDER + file).build()
    }

    private fun parse(id: String): Mushaf.Ref? {
        val parts = id.split(':')
        return if (parts.size == 2) Mushaf.Ref(parts[0].toInt(), parts[1].toInt()) else null
    }

    internal fun attach(ctx: Context) {
        if (context == null) context = ctx.applicationContext
    }
}

/** For a screen that plays recitation: pauses when the app leaves the screen, stops when the screen goes away. */
@Composable
fun RecitationScope() {
    Recitation.attach(LocalContext.current)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) Recitation.pause() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            Recitation.stop()
        }
    }
}
