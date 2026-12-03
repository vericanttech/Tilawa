package com.tilawa.app.ui

import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.runtime.LaunchedEffect
import com.tilawa.app.audio.RecitationScope
import com.tilawa.app.audio.Recitation
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tilawa.app.MainViewModel
import com.tilawa.app.data.Mushaf
import com.tilawa.app.data.ReadIn
import com.tilawa.app.i18n.tr

/**
 * One juz from the Progress map: its pages and surahs. Tapping one opens it right here, in the same sheet,
 * to read page by page; "I read this page" lights it on the map and turns to the next. The main surah, the
 * wird and the khatm plan don't move back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JuzSheet(vm: MainViewModel, juz: Int, pageStates: List<Mushaf.PageState>, dismiss: () -> Unit) {
    // The page being read, or null for the juz overview.
    var reading by remember { mutableStateOf<Int?>(null) }
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = T.Paper,
        contentColor = T.Ink,
    ) {
        val page = reading
        if (page == null) JuzOverview(vm, juz, pageStates) { reading = it }
        else PageReader(vm, page, pageStates, back = { reading = null }) { reading = it }
    }
}

@Composable
private fun JuzOverview(vm: MainViewModel, juz: Int, pageStates: List<Mushaf.PageState>, open: (Int) -> Unit) {
    val pages = Mushaf.pagesOfJuz(juz).toList()
    val read = pages.count { pageStates[it - 1] == Mushaf.PageState.READ }
    val today = Mushaf.pagesLitToday(vm.state).toSet()
    val unread = Mushaf.nextUnread(vm.state.readAyahs, Mushaf.juzIndices(juz))
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("khatm.juz", juz), color = T.Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(tr("juz.pages_read", read, pages.size) + " · " + tr("juz.pick_page"), color = T.Muted, fontSize = 14.sp, lineHeight = 20.sp)
        }
        // The pages, five to a row, each numbered.
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in pages.chunked(5)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (page in row) {
                        val (bg, fg) = pageColors(pageStates[page - 1], page in today)
                        Box(
                            Modifier.weight(1f).aspectRatio(1.25f).clip(RoundedCornerShape(8.dp)).background(bg)
                                .clickable(role = Role.Button, onClickLabel = tr("juz.page", page)) { open(page) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("$page", color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                    }
                    // Keep the last row's squares the same size.
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Text(tr("juz.surahs"), color = T.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Column(Modifier.clip(RoundedCornerShape(14.dp)).background(T.Surface)) {
            Mushaf.surahsIn(juz).forEachIndexed { i, ref ->
                val surah = vm.quran.surah(ref.surah) ?: return@forEachIndexed
                if (i > 0) Hairline()
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { open(Mushaf.page(ref.surah, ref.ayah)) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("${surah.id}. ${surah.title}", color = T.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        if (ref.ayah > 1) Text(tr("juz.from_ayah", ref.ayah), color = T.Muted, fontSize = 13.sp)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = T.Muted)
                }
            }
        }
        vm.surah?.let { Text(tr("juz.note", it.title), color = T.Muted, fontSize = 13.sp, lineHeight = 18.sp) }
        if (unread != null) {
            val page = Mushaf.ref(unread).let { Mushaf.page(it.surah, it.ayah) }
            PrimaryButton(tr(if (read == 0 && pageStates[page - 1] == Mushaf.PageState.UNREAD) "juz.start" else "juz.continue", page), Modifier.fillMaxWidth()) {
                open(page)
            }
        } else {
            SoftButton(tr("juz.again"), Modifier.fillMaxWidth()) { open(pages.first()) }
        }
    }
}

/** One Mushaf page to read in the sheet: the whole page as in the Mushaf, or verse by verse for other readers. */
@Composable
private fun PageReader(vm: MainViewModel, page: Int, pageStates: List<Mushaf.PageState>, back: () -> Unit, turn: (Int) -> Unit) {
    val state = vm.state
    val refs = remember(page) { Mushaf.refs(page, vm.quran) }
    val isRead = pageStates[page - 1] == Mushaf.PageState.READ
    // Shown on the next page after "I read this page".
    var marked by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxWidth().fillMaxHeight(0.94f).navigationBarsPadding().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(T.Surface).clickable(role = Role.Button, onClickLabel = tr("juz.all_pages"), onClick = back),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("juz.all_pages"), tint = T.Ink, modifier = Modifier.size(20.dp)) }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(tr("mushaf.page_juz", page, Mushaf.juz(page)), color = T.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                val note = marked?.let { tr("juz.page_marked", it) } ?: if (isRead) tr("map.read") else null
                if (note != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.Check, null, tint = T.Accent, modifier = Modifier.size(14.dp))
                        Text(note, color = T.Accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            PageArrow(Icons.AutoMirrored.Filled.KeyboardArrowLeft, tr("mushaf.prev"), page > 1) { marked = null; turn(page - 1) }
            Spacer(Modifier.size(8.dp))
            PageArrow(Icons.AutoMirrored.Filled.KeyboardArrowRight, tr("juz.page", page + 1), page < Mushaf.PAGE_COUNT) { marked = null; turn(page + 1) }
        }
        RecitationScope()
        LaunchedEffect(page) { Recitation.stop() }
        // Listening is separate from "I read this page": it plays the page's ayahs and stops at its end.
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val playing = Recitation.wantsPlayback
            Row(
                Modifier.clip(RoundedCornerShape(20.dp))
                    .clickable(enabled = refs.isNotEmpty(), role = Role.Button) { Recitation.toggleSequence(refs) }
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = T.Accent, modifier = Modifier.size(20.dp))
                Text(tr(if (playing) "audio.pause" else "audio.listen_page"), color = T.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            Recitation.current?.let { Text(tr("today.ayah", it.ayah), color = T.Muted, fontSize = 13.sp) }
        }
        RecitationError()
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier.weight(1f).verticalScroll(remember(page) { ScrollState(0) }),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Runs of verses from the same surah, each starting with its title band.
            val runs = refs.fold(mutableListOf<MutableList<Mushaf.Ref>>()) { acc, ref ->
                if (acc.lastOrNull()?.firstOrNull()?.surah == ref.surah) acc.last() += ref else acc += mutableListOf(ref)
                acc
            }
            runs.forEach { run ->
                val surah = vm.quran.surah(run.first().surah) ?: return@forEach
                if (run.first().ayah == 1) {
                    Text(
                        surah.nameArabic, color = T.Accent, fontFamily = ArabicFont, fontSize = 20.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().border(1.dp, T.PaperLine, RoundedCornerShape(8.dp)).padding(vertical = 6.dp),
                    )
                }
                val verses = run.mapNotNull { ref -> surah.verses.firstOrNull { it.id == ref.ayah } }
                if (state.readIn == ReadIn.ARABIC) {
                    // As on the Mushaf page: the verses run on, each closed by its number.
                    val text = buildAnnotatedString {
                        verses.forEach { verse ->
                            val ayah = verse.text + " \uFD3F" + Mushaf.arabicNumber(verse.id) + "\uFD3E "
                            if (Recitation.current == Mushaf.Ref(surah.id, verse.id)) withStyle(SpanStyle(background = T.AccentTint)) { append(ayah) }
                            else append(ayah)
                        }
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(text, color = T.Ink, fontFamily = ReadingArabicFont, fontSize = 28.sp, lineHeight = 50.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                } else {
                    verses.forEach { verse ->
                        val playing = Recitation.current == Mushaf.Ref(surah.id, verse.id)
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (playing) T.AccentTint else Color.Transparent).padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            VerseMark(verse.id)
                            VerseLines(verse, state.readIn, state.showArabic, state.showTransliteration, state.showMeaning)
                        }
                    }
                }
            }
            Text("$page", color = T.Muted, fontSize = 12.sp)
            Text(tr("juz.reader_note"), color = T.Muted, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton(tr("juz.mark_read"), Modifier.fillMaxWidth()) {
            vm.markPageRead(page)
            if (page < Mushaf.PAGE_COUNT) {
                turn(page + 1)
                marked = page
            } else back()
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PageArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(if (enabled) T.AccentTint else T.Track)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (enabled) T.Accent else T.Muted, modifier = Modifier.size(22.dp)) }
}

private fun pageColors(state: Mushaf.PageState, today: Boolean) = when {
    state == Mushaf.PageState.READ && today -> TodayPage to T.Paper
    state == Mushaf.PageState.READ -> T.Accent to T.Paper
    state == Mushaf.PageState.PARTIAL -> T.Heat[1] to T.Ink
    else -> T.Surface to T.Muted
}
