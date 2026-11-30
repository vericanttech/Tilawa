package com.tilawa.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import com.tilawa.app.data.Mushaf
import com.tilawa.app.data.QuranRepository

/**
 * A small Mushaf page in the corner of the reading: its lines, with the verse being read (dark)
 * and the rest of this session's verses (light) marked.
 */
@Composable
fun MushafThumbnail(page: Int, lines: List<Mushaf.Line>, session: Set<Mushaf.Ref>, now: Mushaf.Ref?, onClick: () -> Unit) {
    Column(
        Modifier.width(56.dp).clip(RoundedCornerShape(8.dp)).background(T.Paper)
            // A double frame, like a printed Mushaf page.
            .border(1.dp, T.PaperLine, RoundedCornerShape(8.dp))
            .padding(3.dp)
            .border(0.75.dp, T.Accent.copy(alpha = 0.3f), RoundedCornerShape(5.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Mushaf page $page. Shows the whole page." }
            .padding(5.dp),
        verticalArrangement = Arrangement.spacedBy(2.5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        lines.forEach { line ->
            if (line.isHeader) {
                Box(Modifier.padding(horizontal = 5.dp).fillMaxWidth().height(4.dp).border(1.dp, T.Outline, RoundedCornerShape(1.5.dp)))
            } else {
                val target = when {
                    now != null && now in line.refs -> T.Accent
                    line.refs.any { it in session } -> T.Accent.copy(alpha = 0.35f)
                    else -> T.Outline
                }
                val color by animateColorAsState(target, label = "line")
                Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(color))
            }
        }
        Column(Modifier.padding(top = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("PAGE", color = T.Muted, fontSize = 7.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp, lineHeight = 8.sp)
            Text("$page", color = T.Muted, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, lineHeight = 12.sp)
        }
    }
}

/** A one-time bubble under the page thumbnail saying what it is. */
@Composable
fun MushafHint(dismiss: () -> Unit) {
    Column(
        Modifier.width(210.dp).clickable(role = Role.Button, onClick = dismiss),
        horizontalAlignment = Alignment.End,
    ) {
        Canvas(Modifier.padding(end = 21.dp).size(14.dp, 7.dp)) {
            drawPath(Path().apply { moveTo(size.width / 2, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }, T.Accent)
        }
        Text(
            "Your place on the Mushaf page. Tap to see the whole page.",
            color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth().shadow(4.dp, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp))
                .background(T.Accent).padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

/**
 * The whole Mushaf page, in our Uthmanic text, with this session's verses marked. For seeing where you
 * are only: it doesn't move the reading, and verses outside this session are blurred so they're read
 * in the reading itself, where they're tracked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MushafPageSheet(
    page: Int,
    quran: QuranRepository,
    session: Set<Mushaf.Ref>,
    now: Mushaf.Ref?,
    dismiss: () -> Unit,
) {
    // The page on screen: the reading's page, or another of this session's pages.
    var shown by remember { mutableIntStateOf(page) }
    val sessionPages = remember(session) {
        val first = session.minOrNull()
        val last = session.maxOrNull()
        if (first == null || last == null) page..page else Mushaf.page(first.surah, first.ayah)..Mushaf.page(last.surah, last.ayah)
    }
    val refs = Mushaf.refs(shown, quran)
    // Runs of verses from the same surah.
    val runs = refs.fold(mutableListOf<MutableList<Mushaf.Ref>>()) { acc, ref ->
        if (acc.lastOrNull()?.firstOrNull()?.surah == ref.surah) acc.last() += ref else acc += mutableListOf(ref)
        acc
    }
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = T.Paper,
        contentColor = T.Ink,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp)) {
            Text("Page $shown · Juz ${Mushaf.juz(shown)}", color = T.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.verticalScroll(remember(shown) { ScrollState(0) }).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                runs.forEach { run ->
                    val surah = quran.surah(run.first().surah) ?: return@forEach
                    if (run.first().ayah == 1) {
                        Text(
                            surah.nameArabic, color = T.Accent, fontFamily = ArabicFont, fontSize = 20.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().border(1.dp, T.PaperLine, RoundedCornerShape(8.dp)).padding(vertical = 6.dp),
                        )
                    }
                    // Consecutive verses all in this session, or all outside it.
                    val segments = run.fold(mutableListOf<MutableList<Mushaf.Ref>>()) { acc, ref ->
                        if (acc.lastOrNull()?.first()?.let { (it in session) == (ref in session) } == true) acc.last() += ref
                        else acc += mutableListOf(ref)
                        acc
                    }
                    segments.forEach { segment ->
                    val inSession = segment.first() in session
                    val text = buildAnnotatedString {
                        segment.forEach { ref ->
                            val verse = surah.verses.firstOrNull { it.id == ref.ayah } ?: return@forEach
                            val part = verse.text + " \uFD3F" + Mushaf.arabicNumber(ref.ayah) + "\uFD3E "
                            val background = when {
                                ref == now -> T.Accent.copy(alpha = 0.22f)
                                ref in session -> T.AccentTint
                                else -> null
                            }
                            if (background != null) withStyle(SpanStyle(background = background)) { append(part) } else append(part)
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text, color = T.Ink, fontFamily = ReadingArabicFont, fontSize = 26.sp, lineHeight = 46.sp,
                            textAlign = TextAlign.Center,
                            modifier = if (inSession) Modifier.fillMaxWidth()
                            else Modifier.fillMaxWidth().alpha(0.4f).blur(4.dp).clearAndSetSemantics {},
                        )
                    }
                    }
                }
                Text("$shown", color = T.Muted, fontSize = 12.sp)
                // The session goes on to another page: turn to it.
                if (sessionPages.first != sessionPages.last) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (shown > sessionPages.first) SoftButton("Previous page", Modifier.weight(1f).height(46.dp)) { shown -= 1 }
                        if (shown < sessionPages.last) {
                            Button(
                                onClick = { shown += 1 }, shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = T.Accent, contentColor = Color.White),
                                modifier = Modifier.weight(1f).height(46.dp),
                            ) { Text("Next page · ${shown + 1}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }
                Text("The verses you’re reading are marked. The rest of the page opens as you read on.", color = T.Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
    }
}
