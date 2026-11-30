package com.tilawa.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tilawa.app.MainViewModel
import com.tilawa.app.data.Khatm
import com.tilawa.app.data.Khatm.pagesDone
import com.tilawa.app.data.Khatm.pagesLeft
import com.tilawa.app.data.Khatm.totalPages
import com.tilawa.app.data.KhatmPlan
import com.tilawa.app.data.Mushaf
import com.tilawa.app.data.Stats
import com.tilawa.app.i18n.L10n
import com.tilawa.app.i18n.tr
import com.tilawa.app.i18n.trp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** "12 Jan 2027", in the app language. */
fun khatmDate(day: Long): String =
    LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(L10n.locale))

/** Today: the pages to read today to finish the khatm on time, and a way in. */
@Composable
fun KhatmCard(vm: MainViewModel, plan: KhatmPlan, onEdit: () -> Unit) {
    val today = Khatm.today(plan)
    val complete = Khatm.isComplete(plan)
    val page = Khatm.currentPage(plan)
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Overline(tr("khatm.by", khatmDate(plan.endDay)))
            Spacer(Modifier.weight(1f))
            Text(
                tr("common.edit"), color = T.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onEdit).padding(4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        when {
            complete -> {
                Text(tr("khatm.complete"), color = T.Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(tr("khatm.complete_sub"), color = T.Muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(16.dp))
                SoftButton(tr("khatm.start_another"), Modifier.fillMaxWidth(), onClick = onEdit)
                return@Card
            }
            today.overdue -> {
                Text(tr("khatm.ended", khatmDate(plan.endDay)), color = T.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    trp("khatm.pages_to_go", plan.pagesLeft) + " " + tr("khatm.new_date_hint"),
                    color = T.Muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 4.dp),
                )
            }
            today.left > 0 -> {
                Text(trp("khatm.pages_today", today.left), color = T.Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(tr("mushaf.page_juz", page, Mushaf.juz(page)), color = T.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp))
            }
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(T.Accent), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(tr("khatm.done_today"), color = T.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Text(tr("khatm.done_today_sub"), color = T.Muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        LineProgress(plan.pagesDone.toFloat() / plan.totalPages)
        Spacer(Modifier.height(8.dp))
        Text(
            tr("khatm.progress", plan.pagesDone, plan.totalPages) +
                if (today.daysLeft > 0) " · " + trp("khatm.days_left", today.daysLeft) else "",
            color = T.Muted, fontSize = 13.sp,
        )
        Spacer(Modifier.height(16.dp))
        when {
            today.overdue -> PrimaryButton(tr("khatm.new_date"), Modifier.fillMaxWidth(), onClick = onEdit)
            today.left > 0 -> PrimaryButton(if (today.read > 0) tr("wird.continue") else tr("khatm.read"), Modifier.fillMaxWidth()) {
                vm.showGate(null, wirdId = Khatm.SEGMENT_ID)
            }
            else -> SoftButton(tr("khatm.read_more"), Modifier.fillMaxWidth()) { vm.showGate(null, wirdId = Khatm.SEGMENT_ID) }
        }
    }
}

/** The plan in a line, for the Khatm row in Settings. */
fun khatmSummary(plan: KhatmPlan?): String = when {
    plan == null -> tr("khatm.not_set")
    Khatm.isComplete(plan) -> tr("khatm.complete")
    Khatm.today(plan).overdue -> tr("khatm.ended", khatmDate(plan.endDay))
    else -> tr("khatm.by_date", khatmDate(plan.endDay)) + " · " + tr("khatm.progress", plan.pagesDone, plan.totalPages)
}

/** The plan in a line (Progress, Settings), or an invitation to set one (Today, Settings). */
@Composable
fun KhatmPlanCard(vm: MainViewModel, onOpen: () -> Unit) {
    val plan = vm.state.khatm
    Card(Modifier.clickable(role = Role.Button, onClick = onOpen)) {
        Overline(tr("khatm.title"))
        Spacer(Modifier.height(6.dp))
        if (plan == null) {
            Text(tr("khatm.plan"), color = T.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(tr("khatm.plan_sub"), color = T.Muted, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(14.dp))
            SoftButton(tr("khatm.plan_button"), Modifier.fillMaxWidth(), onClick = onOpen)
        } else {
            val today = Khatm.today(plan)
            Text(
                when {
                    Khatm.isComplete(plan) -> tr("khatm.complete")
                    today.overdue -> tr("khatm.ended", khatmDate(plan.endDay))
                    else -> tr("khatm.by_date", khatmDate(plan.endDay))
                },
                color = T.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            )
            Text(
                tr("khatm.progress", plan.pagesDone, plan.totalPages) +
                    if (today.daysLeft > 0 && !Khatm.isComplete(plan)) " · " + trp("khatm.per_day", Khatm.perDay(plan.pagesLeft, today.daysLeft)) else "",
                color = T.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 2.dp),
            )
            Spacer(Modifier.height(12.dp))
            LineProgress(plan.pagesDone.toFloat() / plan.totalPages)
        }
    }
}

/** Setting up (or changing) a khatm: when to finish, and where to start. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KhatmSheet(vm: MainViewModel, dismiss: () -> Unit) {
    val existing = vm.state.khatm?.takeUnless { Khatm.isComplete(it) }
    val ramadan = remember { Khatm.daysUntilRamadan() }
    val options = listOf(30, 60, 90).map { it to trp("khatm.days", it) }
    val choices = options.map { it.first } + listOfNotNull(ramadan)
    var days by remember { mutableIntStateOf(existing?.let { (it.endDay - Stats.today() + 1).toInt() }?.takeIf { it in choices } ?: 30) }
    var juz by remember { mutableIntStateOf(1) }
    val startPage = Mushaf.pagesOfJuz(juz).first
    val pages = existing?.pagesLeft ?: (Mushaf.PAGE_COUNT - startPage + 1)
    var confirmStop by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = T.Paper,
        contentColor = T.Ink,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (existing == null) tr("khatm.plan") else tr("khatm.change"), color = T.Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(tr("khatm.plan_sub"), color = T.Muted, fontSize = 14.sp, lineHeight = 20.sp)
            }
            Text(tr("khatm.finish_in"), color = T.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Segmented(options, days) { days = it }
            // Ramadan is the season for a khatm: finishing the day before it begins.
            if (ramadan != null) {
                val on = days == ramadan
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(if (on) T.AccentTint else T.Surface)
                        .clickable(role = Role.Tab) { days = ramadan }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("khatm.ramadan"), color = if (on) T.OnAccentTint else T.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(trp("khatm.days", ramadan), color = if (on) T.OnAccentTint else T.Muted, fontSize = 14.sp)
                }
            }
            if (existing == null) {
                Text(tr("khatm.start_at"), color = T.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(T.Surface).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(tr("khatm.page", startPage), color = T.Muted, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    JuzStep(Icons.Default.Remove, tr("khatm.earlier_juz")) { juz = (juz - 1).coerceAtLeast(1) }
                    Text(tr("khatm.juz", juz), color = T.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.width(80.dp))
                    JuzStep(Icons.Default.Add, tr("khatm.later_juz")) { juz = (juz + 1).coerceAtMost(30) }
                }
            }
            Text(
                tr("khatm.summary", trp("khatm.per_day", Khatm.perDay(pages, days)), khatmDate(Stats.today() + days - 1)),
                color = T.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            )
            PrimaryButton(if (existing == null) tr("khatm.start") else tr("common.save"), Modifier.fillMaxWidth()) {
                if (existing == null) vm.startKhatm(startPage, days) else vm.rescheduleKhatm(days)
                dismiss()
            }
            if (vm.state.khatm != null) {
                Text(
                    if (confirmStop) tr("khatm.stop_confirm") else tr("khatm.stop"),
                    color = if (confirmStop) T.Streak else T.Muted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) {
                        if (confirmStop) { vm.stopKhatm(); dismiss() } else confirmStop = true
                    }.padding(10.dp),
                )
            }
        }
    }
}

@Composable
private fun JuzStep(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(T.SurfaceMuted)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = T.Accent, modifier = Modifier.size(18.dp)) }
}
