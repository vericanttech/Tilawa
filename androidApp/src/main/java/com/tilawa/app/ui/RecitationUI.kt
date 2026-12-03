package com.tilawa.app.ui

import android.annotation.SuppressLint
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import com.tilawa.app.audio.Reciter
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
                    Text(Recitation.reciter.name, color = T.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

/** Who recites: one card per reciter with a sample to hear, the chosen one ticked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReciterSheet(dismiss: () -> Unit) {
    Recitation.attach(LocalContext.current)
    DisposableEffect(Unit) { onDispose { if (Recitation.previewing != null) Recitation.stop() } }
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = T.Paper,
        contentColor = T.Ink,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(tr("reciter.title"), color = T.Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(tr("reciter.hint"), color = T.Muted, fontSize = 14.sp, lineHeight = 20.sp)
            RecitationError()
            Spacer(Modifier.height(4.dp))
            Reciter.all.forEach { r -> ReciterCard(r, chosen = r == Recitation.reciter) { Recitation.choose(r) } }
        }
    }
}

@Composable
private fun ReciterCard(r: Reciter, chosen: Boolean, choose: () -> Unit) {
    val playing = Recitation.previewing == r && Recitation.wantsPlayback
    val details = listOfNotNull(tr(r.country), r.style?.let { tr(it) }).joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(T.Surface)
            .border(if (chosen) 2.dp else 1.dp, if (chosen) T.Accent else T.Hairline, RoundedCornerShape(18.dp))
            .selectable(selected = chosen, role = Role.RadioButton, onClick = choose)
            .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ReciterAvatar(r, 56.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(r.nameArabic, color = T.Ink, fontFamily = ArabicFont, fontSize = 20.sp, maxLines = 1, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
            Text(r.name, color = T.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, lineHeight = 20.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (chosen) Icon(Icons.Default.Check, null, tint = T.Accent, modifier = Modifier.size(14.dp))
                Text(if (chosen) tr("reciter.selected") + " · " + details else details, color = if (chosen) T.Accent else T.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val label = if (playing) tr("reciter.stop_sample") else tr("reciter.sample", r.name)
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label) { Recitation.togglePreview(r) },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(T.AccentTint), contentAlignment = Alignment.Center) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, label, tint = T.Accent, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/** The reciter's photo when the app has one (res/drawable/reciter_<id>), else the first letter of the Arabic name. */
@Composable
internal fun ReciterAvatar(r: Reciter, size: Dp) {
    val context = LocalContext.current
    @SuppressLint("DiscouragedApi")
    val photo = remember(r.id) { context.resources.getIdentifier("reciter_" + r.id, "drawable", context.packageName) }
    if (photo != 0) {
        Image(painterResource(photo), null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
    } else {
        Box(Modifier.size(size).clip(CircleShape).background(T.AccentTint), contentAlignment = Alignment.Center) {
            Text(r.nameArabic.take(1), color = T.Accent, fontFamily = ArabicFont, fontSize = (size.value * 0.42f).sp)
        }
    }
}
