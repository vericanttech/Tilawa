package com.tilawa.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tilawa.app.MainViewModel
import com.tilawa.app.data.Mushaf
import com.tilawa.app.i18n.tr

/**
 * One juz from the Progress map: its pages (tap one to read from there), its surahs, and a button to carry on
 * at the first page not read yet. Reading here doesn't move the main surah, the wird or the khatm plan back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JuzSheet(vm: MainViewModel, juz: Int, pageStates: List<Mushaf.PageState>, dismiss: () -> Unit) {
    val pages = Mushaf.pagesOfJuz(juz).toList()
    val read = pages.count { pageStates[it - 1] == Mushaf.PageState.READ }
    val today = Mushaf.pagesLitToday(vm.state).toSet()
    val unread = Mushaf.firstUnread(vm.state.readAyahs, Mushaf.juzIndices(juz))
    fun read(index: Int, source: String) {
        dismiss()
        vm.readFrom(index, source)
    }

    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = T.Paper,
        contentColor = T.Ink,
    ) {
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
                            val state = pageStates[page - 1]
                            val (bg, fg) = when {
                                state == Mushaf.PageState.READ && page in today -> TodayPage to T.Paper
                                state == Mushaf.PageState.READ -> T.Accent to T.Paper
                                state == Mushaf.PageState.PARTIAL -> T.Heat[1] to T.Ink
                                else -> T.Surface to T.Muted
                            }
                            Box(
                                Modifier.weight(1f).aspectRatio(1.25f).clip(RoundedCornerShape(8.dp)).background(bg)
                                    .clickable(role = Role.Button, onClickLabel = tr("juz.page", page)) { read(Mushaf.indices(page).first, "juz_page") },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("$page", color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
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
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { read(Mushaf.index(ref.surah, ref.ayah), "juz_surah") }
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
                    read(unread, "juz_continue")
                }
            } else {
                SoftButton(tr("juz.again"), Modifier.fillMaxWidth()) { read(Mushaf.juzIndices(juz).first, "juz_again") }
            }
        }
    }
}
