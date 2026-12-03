package com.tilawa.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tilawa.app.audio.Recitation
import com.tilawa.app.data.Mushaf
import com.tilawa.app.i18n.tr

/** Shown under the header when the recitation couldn't start or stopped on an error. */
@Composable
internal fun RecitationError() {
    if (!Recitation.failed) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Default.ErrorOutline, null, tint = T.Streak, modifier = Modifier.size(16.dp))
        Text(tr("audio.unavailable"), color = T.Streak, fontSize = 13.sp, lineHeight = 18.sp)
    }
}

/** Play or pause one ayah (Muraja'ah). */
@Composable
internal fun VerseRecitationButton(ref: Mushaf.Ref) {
    val isCurrent = Recitation.current == ref
    val playing = isCurrent && Recitation.wantsPlayback
    val label = tr(if (playing) "audio.pause_ayah" else "audio.listen_ayah", ref.ayah)
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label) { Recitation.toggleVerse(ref) },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(if (isCurrent) T.Paper else T.AccentTint), contentAlignment = Alignment.Center) {
            Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, label, tint = T.Accent, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * The reading screen's player: a headphones button that opens into a bar with the ayah playing, previous,
 * play/pause, next and minimize. [visibleIndex] is where play starts when nothing is playing yet; [follow]
 * brings the playing ayah back into view and turns auto-follow back on.
 */
@Composable
internal fun ReadingAudioControls(
    refs: List<Mushaf.Ref>,
    visibleIndex: Int,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    follow: (Mushaf.Ref) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentIndex = Recitation.current?.let { refs.indexOf(it) }?.takeIf { it >= 0 }
    val index = (currentIndex ?: visibleIndex).coerceIn(0, refs.lastIndex)
    val playing = Recitation.wantsPlayback
    AnimatedContent(expanded, modifier.padding(horizontal = 20.dp, vertical = 8.dp), label = "player", transitionSpec = { fadeIn() togetherWith fadeOut() }) { open ->
        if (open) {
            Row(
                Modifier.fillMaxWidth().shadow(8.dp, RoundedCornerShape(20.dp), ambientColor = T.Ink.copy(alpha = 0.12f), spotColor = T.Ink.copy(alpha = 0.12f))
                    .clip(RoundedCornerShape(20.dp)).background(T.Surface).border(1.dp, T.Outline, RoundedCornerShape(20.dp))
                    .padding(start = 14.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Column(
                    Modifier.weight(1f).heightIn(min = 44.dp)
                        .clickable(enabled = currentIndex != null, onClickLabel = tr("audio.follow_ayah")) { Recitation.current?.let(follow) },
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(tr("audio.player_title"), color = T.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(tr("today.ayah", refs[index].ayah), color = T.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                SmallCircle(Icons.Default.SkipPrevious, tr("audio.previous_ayah"), T.AccentTint, enabled = index > 0) {
                    Recitation.selectSequence(refs, index - 1, autoplay = playing)
                    follow(refs[index - 1])
                }
                AudioCircle(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, tr(if (playing) "audio.pause" else "audio.resume"), 44.dp) {
                    if (!playing) Recitation.current?.let(follow)
                    Recitation.toggleSequence(refs, visibleIndex.coerceIn(0, refs.lastIndex))
                }
                SmallCircle(Icons.Default.SkipNext, tr("audio.next_ayah"), T.AccentTint, enabled = index < refs.lastIndex) {
                    Recitation.selectSequence(refs, index + 1, autoplay = playing)
                    follow(refs[index + 1])
                }
                SmallCircle(Icons.Default.KeyboardArrowDown, tr("audio.minimize"), T.SurfaceMuted) { onExpandedChange(false) }
            }
        } else {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                AudioCircle(if (playing) Icons.Default.GraphicEq else Icons.Default.Headphones, tr("audio.open_player"), 48.dp, shadow = true) {
                    onExpandedChange(true)
                }
            }
        }
    }
}

@Composable
private fun AudioCircle(icon: ImageVector, label: String, size: Dp, shadow: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(size)
            .then(if (shadow) Modifier.shadow(8.dp, CircleShape, ambientColor = T.Ink.copy(alpha = 0.2f), spotColor = T.Ink.copy(alpha = 0.2f)) else Modifier)
            .clip(CircleShape).background(T.Accent)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun SmallCircle(icon: ImageVector, label: String, background: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).alpha(if (enabled) 1f else 0.35f).clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = T.Accent, modifier = Modifier.size(20.dp))
        }
    }
}
