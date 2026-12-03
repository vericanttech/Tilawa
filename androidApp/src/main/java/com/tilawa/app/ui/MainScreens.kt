package com.tilawa.app.ui

import com.tilawa.app.audio.Recitation
import androidx.compose.ui.semantics.role
import com.tilawa.app.i18n.trp
import com.tilawa.app.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.Share
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.text.style.TextAlign
import com.tilawa.app.data.AppState
import com.tilawa.app.data.Mushaf
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.tilawa.app.MainViewModel
import com.tilawa.app.data.Features
import com.tilawa.app.data.Language
import com.tilawa.app.data.LockDelay
import com.tilawa.app.data.ReadIn
import com.tilawa.app.data.ReadingGoal
import com.tilawa.app.data.ReadingSessionLength
import com.tilawa.app.data.Stats
import com.tilawa.app.data.Surah
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

// MARK: Today

@Composable
fun TodayScreen(vm: MainViewModel) {
    val state = vm.state
    val surah = vm.surah
    var showPicker by remember { mutableStateOf(false) }
    var serviceOn by remember { mutableStateOf(vm.accessibilityEnabled()) }
    var unlockLeft by remember { mutableLongStateOf(0L) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            serviceOn = vm.accessibilityEnabled()
            while (true) {
                unlockLeft = vm.appGuard.unlockRemainingMillis()
                delay(30_000)
            }
        }
    }
    if (showPicker) AppPickerSheet(vm) { showPicker = false }
    var wirdSheet by remember { mutableStateOf(false) }
    if (wirdSheet) WirdEditorSheet(vm, editing = null) { wirdSheet = false }
    var khatmSheet by remember { mutableStateOf(false) }
    if (khatmSheet) KhatmSheet(vm) { khatmSheet = false }
    // Ticks every minute, so a wird with a time appears when its time comes.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { now = System.currentTimeMillis(); delay(60_000 - now % 60_000) }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(tr("today.greeting"), color = T.Muted, fontSize = 15.sp)
                ScreenTitle(tr("tab.today"))
            }
            if (state.streakDays > 0) StreakPill("${state.streakDays}", trp("streak.days", state.streakDays))
        }

        if (Features.APP_PAUSING && unlockLeft > 0) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(T.AccentTint).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.LockOpen, null, tint = T.OnAccentTint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(10.dp))
                Text(tr("today.apps_open", (unlockLeft / 60_000).coerceAtLeast(1).toInt()), color = T.OnAccentTint, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // An available wird comes first. One with a time shows up from that time on its day.
        val wirdItems = com.tilawa.app.data.Wird.activeItems(state)
        val due = com.tilawa.app.data.Wird.available(state, now)
        val untimed = wirdItems.filter { it.remindAt == null }
        if (due.isNotEmpty()) WirdCard(vm, due, now) { wirdSheet = true }
        state.khatm?.let { KhatmCard(vm, it) { khatmSheet = true } }
        if (surah != null) NowCard(vm, surah)
        if (due.isEmpty() && (wirdItems.isEmpty() || untimed.isNotEmpty())) WirdCard(vm, untimed, now) { wirdSheet = true }
        if (state.khatm == null) KhatmPlanCard(vm) { khatmSheet = true }
        ReminderCard(vm)
        WeekCard(vm)

        if (Features.APP_PAUSING) Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("today.pause_apps"), color = T.Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (vm.guardedPackages.isEmpty()) tr("today.pause_choose_hint") else tr("today.pause_hint"),
                        color = T.Muted, fontSize = 13.sp,
                    )
                }
                PlainButton(if (vm.guardedPackages.isEmpty()) tr("common.choose") else tr("common.edit")) { showPicker = true }
            }
            vm.guardedPackages.sortedBy { vm.appLabel(it).lowercase() }.forEach { pkg ->
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LauncherIcon(pkg, vm.appLabel(pkg), size = 32)
                    Text(vm.appLabel(pkg), color = T.Ink, fontSize = 15.sp, modifier = Modifier.padding(start = 12.dp).weight(1f))
                    Switch(true, { vm.toggleGuard(pkg, it) }, colors = tilawaSwitchColors())
                }
            }
            if (vm.guardedPackages.isNotEmpty() && !serviceOn) {
                val context = LocalContext.current
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(T.StreakTint)
                        .clickable { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.AccessibilityNew, null, tint = T.Streak)
                    Text(
                        tr("today.pausing_off"),
                        color = T.Ink, fontSize = 13.sp, modifier = Modifier.padding(start = 10.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun NowCard(vm: MainViewModel, surah: Surah) {
    val state = vm.state
    val goal = state.goal
    val versesRead = surah.chunks.take(state.currentChunkIndex.coerceAtMost(surah.chunks.size)).sumOf { it.ayahIds.size }
    val strong = Stats.strongVerseCount(surah, state)
    val progress = if (goal == ReadingGoal.REVIEW) strong.toFloat() / surah.totalVerses else versesRead.toFloat() / surah.totalVerses
    val subtitle = when (goal) {
        ReadingGoal.REVIEW -> tr("today.review_line", strong, surah.totalVerses)
        ReadingGoal.FAMILIAR -> tr("today.familiar_line", Stats.ordinal(state.timesThroughSurah + 1), versesRead, surah.totalVerses)
        ReadingGoal.MEANING -> tr("today.meaning_line", versesRead, surah.totalVerses)
    }
    Card {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Overline(goal.nowLabel)
                Text(surah.title, color = T.Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = T.Muted, fontSize = 15.sp)
            }
            Spacer(Modifier.width(12.dp))
            RingProgress(progress)
        }
        Spacer(Modifier.height(18.dp))
        if (goal == ReadingGoal.REVIEW) {
            val due = Stats.versesDueToday(surah, state).take(4)
            Text(if (due.isEmpty()) tr("today.up_next") else tr("today.due_today"), color = T.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val shown = due.ifEmpty { listOfNotNull(Stats.nextReviewVerse(surah, state)) }
                shown.forEach { InfoPill(tr("today.ayah", it.id)) }
            }
        } else {
            val next = vm.currentVerses().firstOrNull()
            if (next != null) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(T.SurfaceMuted).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(tr("today.up_next_ayah", next.id), color = T.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    val translation = next.translation
                    if (state.readIn == ReadIn.ENGLISH && translation != null) {
                        Text(translationText(translation), color = T.InkSoft, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    } else if (state.readIn == ReadIn.TRANSLITERATION) {
                        Text(next.transliteration, color = T.InkSoft, fontFamily = SerifFont, fontSize = 19.sp, lineHeight = 26.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    } else {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                next.text, color = T.InkSoft, fontFamily = ArabicFont, fontSize = 22.sp, lineHeight = 38.sp,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton(goal.actionTitle) { vm.showGate(null) }
    }
}

@Composable
private fun WeekCard(vm: MainViewModel) {
    val days = Stats.history(vm.state, 7)
    val today = LocalDate.now()
    val total = days.sum()
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("week.title"), color = T.Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(trp("count.verses", total), color = T.Muted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            days.forEachIndexed { i, count ->
                val date = today.minusDays((6 - i).toLong())
                val isToday = i == 6
                val name = date.dayOfWeek.getDisplayName(TextStyle.NARROW, com.tilawa.app.i18n.L10n.locale)
                Column(
                    Modifier.weight(1f).clearAndSetSemantics {
                        contentDescription = tr("week.day_desc", if (isToday) tr("common.today") else date.dayOfWeek.getDisplayName(TextStyle.FULL, com.tilawa.app.i18n.L10n.locale), tr(if (count > 0) "week.read" else "week.not_yet"))
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(name, color = if (isToday) T.Ink else T.Muted, fontSize = 12.sp, fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal)
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier.size(36.dp)
                            .border(2.dp, if (isToday) T.Accent else Color.Transparent, CircleShape)
                            .padding(3.dp).clip(CircleShape).background(if (count > 0) T.Accent else T.Track),
                        contentAlignment = Alignment.Center,
                    ) { if (count > 0) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
                }
            }
        }
    }
}

// MARK: Surahs

@Composable
fun SurahLibrary(vm: MainViewModel, showTitle: Boolean, onBack: (() -> Unit)? = null, onPicked: () -> Unit = {}) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(0) } // 0 suggested, 1 short, 2 all
    val surahs = remember(query, filter) {
        when {
            query.isNotBlank() -> vm.quran.search(query)
            filter == 0 -> Suggested.library.mapNotNull { vm.quran.surah(it) }
            filter == 1 -> vm.quran.surahs.filter { it.totalVerses <= 20 }
            else -> vm.quran.surahs
        }
    }
    Column(Modifier.fillMaxSize().background(T.Mist).then(if (onBack != null) Modifier.statusBarsPadding() else Modifier)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (onBack != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircleIconButton(Icons.AutoMirrored.Filled.ArrowBack, tr("common.back"), background = T.Surface, onClick = onBack)
                    Spacer(Modifier.width(12.dp))
                    Text(tr("library.all"), color = T.Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            } else if (showTitle) ScreenTitle(tr("tab.surahs"))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = T.Muted) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, tr("library.clear"), tint = T.Muted) }
                },
                placeholder = { Text(tr("library.search"), color = T.Muted) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = T.Track,
                    unfocusedContainerColor = T.Track,
                    focusedBorderColor = T.Accent,
                    unfocusedBorderColor = T.Track,
                    cursorColor = T.Accent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            if (query.isEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(tr("library.suggested"), tr("library.short"), tr("library.all114")).forEachIndexed { i, label ->
                        val on = filter == i
                        Text(
                            label,
                            color = if (on) Color.White else T.Ink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(CircleShape).background(if (on) T.Accent else T.Surface)
                                .clickable(role = Role.Tab) { filter = i }
                                .semantics { selected = on }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                        )
                    }
                }
            }
        }
        LazyColumn(
            Modifier.weight(1f).padding(horizontal = 20.dp).clip(RoundedCornerShape(24.dp, 24.dp, 0.dp, 0.dp)).background(T.Surface),
        ) {
            itemsIndexed(surahs, key = { _, s -> s.id }) { index, surah ->
                // A surah read before as the main surah shows where it was left; picking it carries on there.
                val pausedAt = vm.state.surahPlaces[surah.id]?.takeIf { it.chunk > 0 }?.let { surah.chunks.getOrNull(it.chunk)?.ayahIds?.firstOrNull() }
                SurahRow(surah, vm.state.selectedSurahId == surah.id, pausedAt) {
                    vm.selectSurah(surah.id)
                    onPicked()
                }
                if (index < surahs.lastIndex) Box(Modifier.padding(start = 64.dp)) { Hairline() }
            }
            if (surahs.isEmpty()) item {
                Text(tr("library.no_match", query), color = T.Muted, fontSize = 15.sp, modifier = Modifier.padding(20.dp))
            }
        }
    }
}

@Composable
private fun SurahRow(surah: Surah, selected: Boolean, pausedAt: Int? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.RadioButton, onClick = onClick).semantics { this.selected = selected }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(if (selected) T.Accent else T.SurfaceMuted),
            contentAlignment = Alignment.Center,
        ) { Text(surah.id.toString(), color = if (selected) Color.White else T.MutedStrong, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(surah.name, color = T.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(
                tr(
                    "library.meta", trp("count.verses", surah.totalVerses), surah.typeLabel,
                    when {
                        selected -> tr("library.current")
                        pausedAt != null -> tr("library.at_ayah", pausedAt)
                        else -> ""
                    },
                ),
                color = if (selected) T.Accent else T.Muted, fontSize = 13.sp,
            )
        }
        Text(surah.nameArabic, color = if (selected) T.Accent else T.MutedStrong, fontFamily = ArabicFont, fontSize = 20.sp)
    }
}

// MARK: Progress

@Composable
fun ProgressScreen(vm: MainViewModel) {
    val state = vm.state
    val surah = vm.surah
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // The Mushaf card and the page map are drawn into a layer too, so they can be shared as a picture.
        val shareLayer = rememberGraphicsLayer()
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScreenTitle(tr("tab.progress"), Modifier.weight(1f))
            CircleIconButton(Icons.Default.Share, tr("progress.share"), background = T.Surface) {
                scope.launch { shareProgress(context, shareLayer) }
            }
        }
        val pageStates = remember(state.readAyahs) { Mushaf.pageStates(state.readAyahs) }
        var openJuz by remember { mutableStateOf<Int?>(null) }
        Column(
            Modifier.drawWithContent {
                shareLayer.record { this@drawWithContent.drawContent() }
                drawLayer(shareLayer)
            },
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            MushafCard(state, pageStates)
            PageByPageCard(state, pageStates) { openJuz = it }
        }
        openJuz?.let { juz -> JuzSheet(vm, juz, pageStates) { openJuz = null } }
        var khatmSheet by remember { mutableStateOf(false) }
        if (khatmSheet) KhatmSheet(vm) { khatmSheet = false }
        if (state.khatm != null) KhatmPlanCard(vm) { khatmSheet = true }
        val stats = when (state.goal) {
            ReadingGoal.REVIEW -> listOf(
                "${surah?.let { Stats.strongVerseCount(it, state) } ?: 0}/${surah?.totalVerses ?: 0}" to tr("stat.strong"),
                "${state.totalReviews}" to tr("stat.reviews"),
            )
            ReadingGoal.FAMILIAR -> listOf(
                "${state.timesThroughSurah}×" to tr("stat.through", surah?.title ?: tr("stat.the_surah")),
                "${state.totalAyahsRead}" to tr("stat.verses_read"),
            )
            ReadingGoal.MEANING -> listOf(
                "${state.totalAyahsRead}" to tr("stat.understood"),
                "${state.surahsCompleted}" to tr("stat.surahs_finished"),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            stats.forEach { (value, label) ->
                Card(Modifier.weight(1f), padding = 18.dp, radius = 20.dp) {
                    Text(value, color = T.Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(label, color = T.Muted, fontSize = 13.sp, maxLines = 2)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

// MARK: Settings

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val state = vm.state
    var showApps by remember { mutableStateOf(false) }
    var showReset by remember { mutableStateOf(false) }
    var showReciters by remember { mutableStateOf(false) }
    Recitation.attach(context)
    if (showReciters) ReciterSheet { showReciters = false }
    // Wird, Reading and Reminders fold away, one open at a time, so all three fit on screen.
    var open by remember { mutableStateOf<String?>(null) }
    val toggle = { key: String -> open = if (open == key) null else key }
    var khatmSheet by remember { mutableStateOf(false) }
    if (khatmSheet) KhatmSheet(vm) { khatmSheet = false }
    // null = closed; Pair(null) = adding; Pair(item) = editing that item.
    var wirdEditor by remember { mutableStateOf<Pair<com.tilawa.app.data.WirdItem?, Unit>?>(null) }
    var serviceOn by remember { mutableStateOf(vm.accessibilityEnabled()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { serviceOn = vm.accessibilityEnabled() } }

    if (showApps) AppPickerSheet(vm) { showApps = false }
    wirdEditor?.let { (item, _) -> WirdEditorSheet(vm, editing = item) { wirdEditor = null } }
    if (showReset) AlertDialog(
        onDismissRequest = { showReset = false },
        containerColor = T.Surface,
        title = { Text(tr("reset.title")) },
        text = { Text(tr("reset.text")) },
        confirmButton = { TextButton(onClick = { vm.resetProgress(); showReset = false }) { Text(tr("reset.confirm"), color = T.Danger) } },
        dismissButton = { TextButton(onClick = { showReset = false }) { Text(tr("common.cancel"), color = T.Accent) } },
    )

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ScreenTitle(tr("settings.title"))
        SectionLabel(tr("settings.goal"))
        ReadingGoal.entries.forEach { GoalCard(it, state.goal == it) { vm.setGoal(it) } }

        Spacer(Modifier.height(12.dp))
        val wirdNames = state.wird.mapNotNull { vm.quran.surah(it.surahId)?.title }
        Fold(tr("settings.wird"), wirdNames.joinToString(", ").ifEmpty { tr("wird.add") }, open == "wird", { toggle("wird") }) {
            WirdSettings(vm) { wirdEditor = it to Unit }
        }

        Fold(tr("khatm.title"), khatmSummary(state.khatm), open == "khatm", { toggle("khatm") }) {
            KhatmPlanCard(vm) { khatmSheet = true }
        }

        Fold(tr("settings.reading"), state.readIn.label + " · " + state.readingSessionLength.label, open == "reading", { toggle("reading") }) {
        Card(padding = 0.dp, radius = 20.dp) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("settings.read_in"), color = T.Ink, fontSize = 16.sp)
                Segmented(ReadIn.entries.map { it to it.label }, state.readIn) { v -> vm.update { it.copy(readIn = v) } }
                ReadingPreview(vm)
            }
            if (state.readIn != ReadIn.ARABIC) {
                Hairline()
                ToggleRow(tr("settings.show_arabic"), tr("settings.show_arabic_detail"), state.showArabic) { v -> vm.update { it.copy(showArabic = v) } }
            }
            if (state.readIn != ReadIn.TRANSLITERATION) {
                Hairline()
                ToggleRow(tr("settings.show_translit"), tr("settings.show_translit_detail"), state.showTransliteration) { v -> vm.update { it.copy(showTransliteration = v) } }
            }
            if (state.readIn != ReadIn.ENGLISH) {
                Hairline()
                ToggleRow(tr("settings.show_meaning"), tr("settings.show_meaning_detail"), state.showMeaning) { v -> vm.update { it.copy(showMeaning = v) } }
            }
            Hairline()
            ReciterRow { showReciters = true }
            Hairline()
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("settings.session_length"), color = T.Ink, fontSize = 16.sp)
                Text(tr("settings.session_detail"), color = T.Muted, fontSize = 13.sp, lineHeight = 18.sp)
                Segmented(ReadingSessionLength.entries.map { it to it.label }, state.readingSessionLength) { v ->
                    vm.update { it.copy(readingSessionLength = v) }
                }
            }
        }
        }

        Fold(tr("settings.reminders"), if (state.remindersOn) reminderSummary(state) else tr("remind.off_summary"), open == "reminders", { toggle("reminders") }) {
        Card(padding = 0.dp, radius = 20.dp) {
            ToggleRow(tr("settings.reading_reminders"), tr("notif.channel_desc"), state.remindersOn) { v -> vm.update { it.copy(remindersOn = v) } }
            if (state.remindersOn) {
                Hairline()
                Column(Modifier.padding(16.dp)) { ReminderOptions(vm) }
                if (!androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { NotificationsBlocked() }
                }
            }
            if ((context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                Hairline()
                SettingsRow(tr("settings.test_reminder"), tr("settings.test_reminder_detail")) { vm.testReminder() }
            }
        }
        }

        if (Features.APP_PAUSING) SectionLabel(tr("settings.paused_apps"))
        if (Features.APP_PAUSING) Card(padding = 0.dp, radius = 20.dp) {
            SettingsRow(tr("onb.choose_apps"), tr("apps.selected", vm.guardedPackages.size)) { showApps = true }
            Hairline()
            SettingsRow(
                tr("settings.app_pausing"),
                if (serviceOn) tr("settings.pausing_on") else tr("settings.pausing_off"),
            ) { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            Hairline()
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("settings.pause_again"), color = T.Ink, fontSize = 16.sp)
                Segmented(
                    listOf(LockDelay.FIFTEEN_MINUTES to "15m", LockDelay.THIRTY_MINUTES to "30m", LockDelay.SIXTY_MINUTES to "1h", LockDelay.TWO_HOURS to "2h", LockDelay.NONE to tr("common.off")),
                    state.lockDelay,
                ) { v -> vm.update { it.copy(lockDelay = v) } }
            }
        }

        SectionLabel(tr("settings.language"))
        Segmented(listOf(Language.ENGLISH to "English", Language.FRENCH to "Français", Language.ARABIC to "العربية"), state.language) { v ->
            vm.update { it.copy(language = v) }
        }

        SectionLabel(tr("settings.improve"))
        Card(padding = 0.dp, radius = 20.dp) {
            SettingsRow(tr("feedback.send"), tr("feedback.send_detail")) { sendFeedback(context) }
            Hairline()
            var sharing by remember { mutableStateOf(com.tilawa.app.analytics.Analytics.enabled) }
            ToggleRow(tr("usage.share"), tr("usage.share_detail"), sharing) { v ->
                // Said once, before it stops: so we can tell how many people turn it off.
                if (!v) com.tilawa.app.analytics.Analytics.track("usage_sharing_off")
                com.tilawa.app.analytics.Analytics.enabled = v
                sharing = v
            }
        }

        Spacer(Modifier.height(8.dp))
        TextButton(onClick = { showReset = true }, modifier = Modifier.fillMaxWidth()) {
            Text(tr("settings.reset"), color = T.Danger, fontSize = 15.sp)
        }
        AboutSection(vm, context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty())
    }
}

/** A short verse (Al-Kawthar 108:2) shown the way the person reads, under "Read in". */
@Composable
private fun ReadingPreview(vm: MainViewModel) {
    val state = vm.state
    val surah = vm.quran.surah(108) ?: return
    val verse = surah.verses.firstOrNull { it.id == 2 } ?: return
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(T.Paper).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            Text(tr("settings.preview"), color = T.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(surah.title, color = T.Muted, fontSize = 12.sp)
        }
        VerseMark(verse.id)
        VerseLines(verse, state.readIn, state.showArabic, state.showTransliteration, state.showMeaning)
    }
}

/** Where feedback goes. */
const val FEEDBACK_ADDRESS = "feedback@tilawa.app"

/** Opens an email to us with the app version, phone and language filled in underneath. */
private fun sendFeedback(context: android.content.Context) {
    com.tilawa.app.analytics.Analytics.track(com.tilawa.app.analytics.Events.FEEDBACK_OPENED)
    val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    val details = "\n\n\n—\nTilawa $version · Android ${android.os.Build.VERSION.RELEASE} · " +
        "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · ${com.tilawa.app.i18n.L10n.language.name.lowercase()}"
    val intent = Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
        .putExtra(Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_ADDRESS))
        .putExtra(Intent.EXTRA_SUBJECT, tr("feedback.subject"))
        .putExtra(Intent.EXTRA_TEXT, details)
    try {
        context.startActivity(intent)
    } catch (e: android.content.ActivityNotFoundException) {
        android.widget.Toast.makeText(context, tr("feedback.no_mail", FEEDBACK_ADDRESS), android.widget.Toast.LENGTH_LONG).show()
    }
}

/** About: version, where the text comes from (each with a link), and the privacy policy. */
@Composable
private fun AboutSection(vm: MainViewModel, version: String) {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    SectionLabel(tr("about.title"))
    Card(padding = 0.dp, radius = 20.dp) {
        Column(Modifier.padding(16.dp)) {
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    append("Tilaw")
                    pushStyle(androidx.compose.ui.text.SpanStyle(color = T.Accent)); append("a"); pop()
                },
                color = T.Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
            )
            Text(tr("about.version", version), color = T.Muted, fontSize = 12.sp)
        }
        Hairline()
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            AttributionLink(tr("about.quran_text"), tr("about.quran_text_src")) { uri.openUri("https://github.com/risan/quran-json") }
            AttributionLink(tr("about.translit"), "tanzil.net") { uri.openUri("https://tanzil.net") }
            AttributionLink(tr("about.page_numbers"), "Tanzil Quran metadata · CC BY 3.0") { uri.openUri("https://tanzil.net/docs/quran_metadata") }
            AttributionLink(tr("about.english"), vm.quran.translationCredit) { uri.openUri("https://quranenc.com/en/browse/english_saheeh") }
            AttributionLink(tr("audio.credit"), "${Recitation.reciter.name} · Quran Foundation") { uri.openUri("https://quran.foundation") }
        }
        Hairline()
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { uri.openUri("https://tilawa.app/privacy") }
                .heightIn(min = 48.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(tr("about.privacy"), color = T.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("↗", color = T.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    Text(tr("about.made_with_care"), color = T.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp, bottom = 24.dp))
}

@Composable
private fun AttributionLink(title: String, credit: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp).padding(vertical = 6.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(title, color = T.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(credit, color = T.Accent, fontSize = 13.sp)
    }
}

/** A settings group that folds away: its name and a line about it, opening on tap to show [content]. */
@Composable
private fun Fold(title: String, summary: String, open: Boolean, onToggle: () -> Unit, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(T.Surface)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = if (open) tr("common.open") else tr("common.closed") }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, color = T.Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(summary, color = T.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.KeyboardArrowDown, null, tint = T.Muted, modifier = Modifier.size(24.dp).rotate(if (open) 180f else 0f))
        }
        AnimatedVisibility(open, enter = expandVertically(), exit = shrinkVertically()) { content() }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, color = T.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, start = 4.dp))
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!checked) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = T.Ink, fontSize = 16.sp)
            Text(subtitle, color = T.Muted, fontSize = 13.sp)
        }
        Switch(checked, null, colors = tilawaSwitchColors())
    }
}

/** "Reciter", with who it is now; opens the picker. */
@Composable
private fun ReciterRow(onClick: () -> Unit) {
    val r = Recitation.reciter
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ReciterAvatar(r, 40.dp)
        Column(Modifier.weight(1f)) {
            Text(tr("settings.reciter"), color = T.Ink, fontSize = 16.sp)
            Text(listOfNotNull(r.name, r.style?.let { tr(it) }).joinToString(" · "), color = T.Muted, fontSize = 13.sp)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = T.Muted)
    }
}

@Composable
private fun SettingsRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp)) {
        Text(title, color = T.Ink, fontSize = 16.sp)
        Text(subtitle, color = T.Muted, fontSize = 13.sp)
    }
}

/**
 * Shares the Mushaf card and page map as a picture: on the app's background with a margin, and "Tilawa"
 * underneath so whoever receives it knows where it's from.
 */
private suspend fun shareProgress(context: android.content.Context, layer: androidx.compose.ui.graphics.layer.GraphicsLayer) {
    val shot = layer.toImageBitmap().asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
    val uri = withContext(Dispatchers.IO) {
        val pad = shot.width / 18
        val footer = pad * 2
        val out = android.graphics.Bitmap.createBitmap(shot.width + pad * 2, shot.height + pad + footer, android.graphics.Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(out).apply {
            drawColor(T.Mist.toArgb())
            drawBitmap(shot, pad.toFloat(), pad.toFloat(), null)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = T.Accent.toArgb()
                textSize = pad * 0.8f
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                textAlign = android.graphics.Paint.Align.CENTER
                letterSpacing = 0.12f
            }
            drawText(tr("share.mark"), out.width / 2f, shot.height + pad + footer * 0.55f, paint)
        }
        val dir = java.io.File(context.cacheDir, "shared").apply { mkdirs() }
        val file = java.io.File(dir, "tilawa-progress.png")
        file.outputStream().use { out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(android.content.Intent.EXTRA_STREAM, uri)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(android.content.Intent.createChooser(send, tr("progress.share")))
}

/** Pages finished today: the app's warm streak colour, a little lighter so it reads as a square. */
internal val TodayPage = Color(0xFFC98A3E)

/** The streak as it stands today: it holds through yesterday, so a day isn't lost before it ends. */
private fun currentStreak(state: AppState): Int {
    val last = state.lastReadEpochDay ?: return 0
    return if (Stats.today() - last <= 1) state.streakDays else 0
}

/** How many pages of the Mushaf are read, the share of a khatm, and this week's reading (the streak). */
@Composable
private fun MushafCard(state: AppState, pageStates: List<Mushaf.PageState>) {
    val read = pageStates.count { it == Mushaf.PageState.READ }
    val today = Mushaf.pagesLitToday(state).size
    val share = read.toFloat() / Mushaf.PAGE_COUNT
    val percent = Math.round(share * 100)
    val streak = currentStreak(state)
    val longest = maxOf(state.longestStreak, streak)
    val week = Stats.history(state, 7)
    val maxDay = (week.maxOrNull() ?: 1).coerceAtLeast(1)
    val todayDay = Stats.today()
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Overline(tr("mushaf.title"))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$read", color = T.Ink, fontSize = 34.sp, fontWeight = FontWeight.Bold, lineHeight = 38.sp)
                    Text(tr("mushaf.of_pages"), color = T.Muted, fontSize = 15.sp, modifier = Modifier.padding(bottom = 5.dp))
                }
                if (today > 0) {
                    Text(tr("mushaf.today", today), color = T.Streak, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(CircleShape).background(T.StreakTint).padding(horizontal = 10.dp, vertical = 4.dp))
                } else if (read == 0) {
                    Text(tr("mushaf.fills_in"), color = T.Muted, fontSize = 13.sp)
                }
            }
            Box(
                Modifier.size(72.dp).semantics { contentDescription = tr("mushaf.khatm_desc", percent) },
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = { if (read > 0) share.coerceAtLeast(0.012f) else 0f },
                    modifier = Modifier.fillMaxSize(),
                    color = T.Accent,
                    trackColor = T.Track,
                    strokeWidth = 7.dp,
                    strokeCap = StrokeCap.Round,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (read > 0 && percent == 0) "<1%" else "$percent%", color = T.Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, lineHeight = 19.sp)
                    Text(tr("mushaf.khatm"), color = T.Muted, fontSize = 9.sp, lineHeight = 10.sp)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Hairline()
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Overline(tr("week.title")) }
            Icon(Icons.Default.AutoStories, null, tint = T.Streak, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                if (streak == 0) trp("week.longest", longest) else trp("week.in_a_row", streak),
                color = T.Streak, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.padding(horizontal = 3.dp).clearAndSetSemantics {
                contentDescription = tr("week.read_on", week.count { it > 0 })
            },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            week.forEachIndexed { i, count ->
                val isToday = i == 6
                val ratio = count.toFloat() / maxDay
                val level = when { count == 0 -> 0; ratio > .66f -> 3; ratio > .33f -> 2; else -> 1 }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        Modifier.fillMaxWidth()
                            .border(1.5.dp, if (isToday) T.Streak else Color.Transparent, RoundedCornerShape(12.dp))
                            .padding(3.dp)
                            .aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(T.Heat[level]),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (count > 0) Text("$count", color = if (level >= 2) Color.White else T.OnAccentTint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    val day = java.time.LocalDate.ofEpochDay(todayDay - 6 + i)
                    Text(
                        if (isToday) tr("week.today_short") else day.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, com.tilawa.app.i18n.L10n.locale),
                        color = if (isToday) T.Streak else T.Muted, fontSize = 11.sp,
                        fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1,
                    )
                }
            }
        }
        // Only after a break: a gentle nudge, no "streak lost".
        if (streak == 0 && week[6] == 0) {
            Spacer(Modifier.height(10.dp))
            Text(tr("week.new_run"), color = T.Muted, fontSize = 13.sp)
        }
    }
}

/**
 * Every page of the Mushaf by juz: read, started, finished today; a finished juz is shaded. Straight on the
 * background (no card) so the pages get the full width; each is drawn page-shaped, taller than wide.
 */
@Composable
private fun PageByPageCard(state: AppState, pageStates: List<Mushaf.PageState>, onJuz: (Int) -> Unit) {
    val today = Mushaf.pagesLitToday(state).toSet()
    val read = pageStates.count { it == Mushaf.PageState.READ }
    val finishedJuz = remember(pageStates) { (1..30).filter { juz -> Mushaf.pagesOfJuz(juz).all { pageStates[it - 1] == Mushaf.PageState.READ } } }
    val widest = remember { (1..30).maxOf { Mushaf.pagesOfJuz(it).count() } }
    Column(Modifier.padding(top = 4.dp)) {
        Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Overline(tr("map.title")) }
            if (finishedJuz.isNotEmpty()) {
                Text(
                    if (finishedJuz.size == 1) tr("map.juz_complete", finishedJuz[0]) else trp("map.juz_count", finishedJuz.size),
                    color = T.OnAccentTint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(CircleShape).background(T.AccentTint).padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        BoxWithConstraints(
            Modifier.fillMaxWidth().semantics {
                contentDescription = tr("map.desc", read) + if (finishedJuz.isEmpty()) "" else ", " + trp("map.juz_count", finishedJuz.size)
            },
        ) {
        // The widest juz fills the row: row padding 8, label 16, gap 6, then the pages with 2.5 between.
        val cell = (maxWidth - 8.dp - 16.dp - 6.dp - 2.5.dp * (widest - 1)) / widest
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            for (juz in 1..30) {
                val finished = juz in finishedJuz
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                        .background(if (finished) T.AccentTint else Color.Transparent)
                        .clickable(role = Role.Button, onClickLabel = tr("khatm.juz", juz)) { onJuz(juz) }
                        .clearAndSetSemantics { contentDescription = tr("khatm.juz", juz); role = Role.Button }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("$juz", color = if (finished) T.Accent else T.Muted, fontSize = 10.sp, lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.5.dp)) {
                        for (page in Mushaf.pagesOfJuz(juz)) {
                            val color = when (pageStates[page - 1]) {
                                Mushaf.PageState.READ -> if (page in today) TodayPage else T.Accent
                                Mushaf.PageState.PARTIAL -> T.Heat[1]
                                Mushaf.PageState.UNREAD -> T.Track
                            }
                            Box(Modifier.size(cell, cell * 1.35f).clip(RoundedCornerShape(2.5.dp)).background(color))
                        }
                    }
                }
            }
        }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.padding(start = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            MushafLegend(T.Accent, tr("map.read"))
            MushafLegend(T.Heat[1], tr("map.started"))
            MushafLegend(TodayPage, tr("map.today"))
        }
        Spacer(Modifier.height(8.dp))
        Text(tr("map.tap_hint"), color = T.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
    }
}

@Composable
private fun MushafLegend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.5.dp)).background(color))
        Text(label, color = T.Muted, fontSize = 11.sp)
    }
}
