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
 * Streams the chosen [Reciter] from Quran Foundation, one ayah per file, as a playlist so the next ayahs
 * buffer before the current one ends. The files stay on the provider's host (its terms forbid rehosting).
 * Same behaviour as RecitationPlayer on iOS.
 */
object Recitation {
    private const val HOST = "https://verses.quran.foundation/"
    private const val PREFS = "tilawa_audio"

    /** The start of Al-Fatihah, played as a sample in the reciter picker. */
    val SAMPLE = (1..4).map { Mushaf.Ref(1, it) }

    /** Who recites everywhere the app plays the Quran. Kept on this device. */
    var reciter by mutableStateOf(Reciter.default)
        private set

    /** The reciter whose sample is playing in the picker, if any. */
    var previewing by mutableStateOf<Reciter?>(null)
        private set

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
        if (previewing == null && current == ref) toggle() else selectSequence(listOf(ref))
    }

    fun toggleSequence(refs: List<Mushaf.Ref>, startingAt: Int = 0) {
        if (previewing == null && current != null && current in refs) toggle() else selectSequence(refs, startingAt)
    }

    fun selectSequence(refs: List<Mushaf.Ref>, startingAt: Int = 0, autoplay: Boolean = true) {
        if (startingAt !in refs.indices) return
        val p = player() ?: return
        failed = false
        if (previewing == null && refs == this.refs && p.mediaItemCount == refs.size) {
            p.seekTo(startingAt, 0L)
        } else {
            previewing = null
            this.refs = refs
            p.setMediaItems(refs.map { item(it, reciter) }, startingAt, 0L)
        }
        p.prepare()
        p.playWhenReady = autoplay
        current = refs[startingAt]
        wantsPlayback = autoplay
    }

    /** Plays [SAMPLE] in [r]'s voice, or stops it if it's the sample playing. */
    fun togglePreview(r: Reciter) {
        if (previewing == r) {
            stop()
            return
        }
        val p = player() ?: return
        failed = false
        refs = emptyList()
        previewing = r
        p.setMediaItems(SAMPLE.map { item(it, r) }, 0, 0L)
        p.prepare()
        p.playWhenReady = true
        current = SAMPLE.first()
        wantsPlayback = true
    }

    /** Chooses who recites from now on. What was playing carries on from the same ayah in the new voice. */
    fun choose(r: Reciter) {
        if (r == reciter) return
        reciter = r
        context?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString("reciter", r.id)?.apply()
        val playing = refs
        val at = current?.let { playing.indexOf(it) } ?: -1
        if (previewing == null && at >= 0) {
            val resume = wantsPlayback
            this.refs = emptyList()
            selectSequence(playing, at, autoplay = resume)
        }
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
        previewing = null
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

    private fun item(ref: Mushaf.Ref, r: Reciter): MediaItem {
        // The provider's files use three digits each for surah and ayah: 067001.mp3 is Al-Mulk 67:1.
        val file = String.format(Locale.ROOT, "%03d%03d.mp3", ref.surah, ref.ayah)
        return MediaItem.Builder().setMediaId("${ref.surah}:${ref.ayah}").setUri("$HOST${r.folder}/$file").build()
    }

    private fun parse(id: String): Mushaf.Ref? {
        val parts = id.split(':')
        return if (parts.size == 2) Mushaf.Ref(parts[0].toInt(), parts[1].toInt()) else null
    }

    internal fun attach(ctx: Context) {
        if (context == null) {
            context = ctx.applicationContext
            reciter = Reciter.byId(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("reciter", null))
        }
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
