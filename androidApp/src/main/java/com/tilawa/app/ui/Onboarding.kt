package com.tilawa.app.ui

import com.tilawa.app.i18n.trp
import com.tilawa.app.i18n.tr
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.tilawa.app.MainViewModel
import com.tilawa.app.data.Features
import com.tilawa.app.data.ReadIn
import com.tilawa.app.data.ReadingGoal
import com.tilawa.app.data.ReadingSessionLength
import com.tilawa.app.data.Surah
import com.tilawa.app.data.Verse
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/** Starter surahs suggested in onboarding and the library. */
object Suggested {
    val starters get() = listOf(1 to tr("starter.gentle"), 67 to tr("starter.night"), 36 to null, 18 to tr("starter.friday"))
    val library = listOf(67, 1, 36, 18, 55, 56, 112, 113, 114)
}

fun ReadingGoal.icon(): ImageVector = when (this) {
    ReadingGoal.FAMILIAR -> Icons.Default.Repeat
    ReadingGoal.REVIEW -> Icons.Default.Psychology
    ReadingGoal.MEANING -> Icons.Default.Translate
}

@Composable
fun OnboardingScreen(vm: MainViewModel) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var browsing by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = step > 0 || browsing) { if (browsing) browsing = false else step -= 1 }

    if (browsing) {
        SurahLibrary(vm, showTitle = true, onBack = { browsing = false }, onPicked = { browsing = false })
        return
    }
    when (step) {
        0 -> Welcome { step = 1 }
        1 -> GoalStep(vm, back = { step = 0 }) { step = 2 }
        2 -> ReadInStep(vm, back = { step = 1 }) { step = 3 }
        3 -> if (Features.APP_PAUSING) AppsStep(vm, back = { step = 2 }) { step = 4 } else RemindersStep(vm, back = { step = 2 }) { step = 4 }
        else -> SurahStep(vm, back = { step = 3 }, browse = { browsing = true }) { vm.completeOnboarding() }
    }
}

@Composable
private fun Welcome(next: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(T.Mist).statusBarsPadding().navigationBarsPadding().padding(24.dp),
    ) {
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(96.dp).clip(RoundedCornerShape(28.dp)).background(T.Accent),
            contentAlignment = Alignment.Center,
        ) { Text("اقرأ", color = androidx.compose.ui.graphics.Color.White, fontFamily = ArabicFont, fontSize = 34.sp) }
        Spacer(Modifier.height(28.dp))
        Text(tr("onb.hero"), color = T.Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 36.sp)
        Spacer(Modifier.height(12.dp))
        Text(tr("onb.hero_sub"), color = T.Muted, fontSize = 17.sp, lineHeight = 24.sp)
        Spacer(Modifier.height(24.dp))
        listOf(tr("onb.point1"), tr("onb.point2"), tr("onb.point3")).forEach {
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(24.dp).clip(CircleShape).background(T.AccentTint), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Check, null, tint = T.Accent, modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(it, color = T.InkSoft, fontSize = 16.sp)
            }
        }
        Spacer(Modifier.weight(1f))
        PrimaryButton(tr("onb.get_started"), onClick = next)
        Text(tr("onb.setup_time"), color = T.Muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

private const val STEPS = 4

@Composable
private fun StepScaffold(
    current: Int,
    title: String,
    subtitle: String,
    back: () -> Unit,
    footer: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(T.Mist).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(Icons.AutoMirrored.Filled.ArrowBack, tr("common.back"), background = T.Surface, onClick = back)
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                StepBars(current, STEPS)
                Text(tr("onb.step", current, STEPS), color = T.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, color = T.Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp)
            Text(subtitle, color = T.Muted, fontSize = 16.sp, lineHeight = 22.sp)
            Spacer(Modifier.height(8.dp))
            content()
        }
        Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) { footer() }
    }
}

@Composable
private fun GoalStep(vm: MainViewModel, back: () -> Unit, next: () -> Unit) {
    StepScaffold(
        1,
        tr("onb.goal_title"),
        tr("onb.goal_sub"),
        back,
        footer = { PrimaryButton(tr("common.continue"), onClick = next) },
    ) {
        ReadingGoal.entries.forEach { goal -> GoalCard(goal, vm.state.goal == goal) { vm.setGoal(goal) } }
    }
}

@Composable
fun GoalCard(goal: ReadingGoal, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(T.Surface)
            .border(2.dp, if (on) T.Accent else T.Surface, RoundedCornerShape(20.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { selected = on }
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(if (on) T.Accent else T.AccentTint),
            contentAlignment = Alignment.Center,
        ) { Icon(goal.icon(), null, tint = if (on) androidx.compose.ui.graphics.Color.White else T.Accent) }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(goal.title, color = T.Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                if (goal == ReadingGoal.REVIEW) Text("  مراجعة", color = T.Muted, fontFamily = ArabicFont, fontSize = 16.sp)
            }
            Text(goal.summary, color = T.Muted, fontSize = 14.sp, lineHeight = 19.sp)
        }
    }
}

/** Which text the person can read: it becomes the large text at every pause. */
@Composable
private fun ReadInStep(vm: MainViewModel, back: () -> Unit, next: () -> Unit) {
    val sample = vm.quran.surah(1)?.verses?.firstOrNull()
    StepScaffold(
        2,
        tr("onb.readin_title"),
        tr("onb.readin_sub"),
        back,
        footer = { PrimaryButton(tr("common.continue"), onClick = next) },
    ) {
        ReadIn.entries.forEach { option ->
            ReadInCard(option, sample, vm.state.readIn == option) { vm.update { it.copy(readIn = option) } }
        }
    }
}

@Composable
private fun ReadInCard(option: ReadIn, sample: Verse?, on: Boolean, onClick: () -> Unit) {
    val (title, detail) = when (option) {
        ReadIn.ARABIC -> tr("onb.readin.arabic") to tr("onb.readin.arabic_detail")
        ReadIn.TRANSLITERATION -> tr("onb.readin.translit") to tr("onb.readin.translit_detail")
        ReadIn.ENGLISH -> tr("onb.readin.meaning") to tr("onb.readin.meaning_detail")
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(T.Surface)
            .border(2.dp, if (on) T.Accent else T.Surface, RoundedCornerShape(20.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { selected = on }
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = T.Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(detail, color = T.Muted, fontSize = 14.sp, lineHeight = 19.sp)
            }
            Box(
                Modifier.size(22.dp).clip(CircleShape)
                    .background(if (on) T.Accent else T.Surface)
                    .border(2.dp, if (on) T.Accent else T.Outline, CircleShape),
                contentAlignment = Alignment.Center,
            ) { if (on) Icon(Icons.Default.Check, null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(14.dp)) }
        }
        if (sample != null) {
            // A real first verse, so people can tell which one they can read.
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(T.Paper).padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                when (option) {
                    ReadIn.ARABIC -> CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(sample.text, color = T.Ink, fontFamily = ReadingArabicFont, fontSize = 30.sp, lineHeight = 44.sp, textAlign = TextAlign.Center)
                    }
                    ReadIn.TRANSLITERATION -> Text(sample.transliteration, color = T.Ink, fontFamily = SerifFont, fontSize = 22.sp, lineHeight = 28.sp, textAlign = TextAlign.Center)
                    // Only the licensed translation text, never a paraphrase.
                    ReadIn.ENGLISH -> sample.translation?.let {
                        Text(translationText(it), color = T.Ink, fontFamily = SerifFont, fontSize = 19.sp, lineHeight = 25.sp, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppsStep(vm: MainViewModel, back: () -> Unit, next: () -> Unit) {
    val context = LocalContext.current
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var serviceOn by rememberSaveable { mutableStateOf(vm.accessibilityEnabled()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { serviceOn = vm.accessibilityEnabled() }
    }
    if (showPicker) AppPickerSheet(vm) { showPicker = false }
    val count = vm.guardedPackages.size

    StepScaffold(
        3,
        tr("onb.apps_title"),
        tr("onb.apps_sub"),
        back,
        footer = {
            PrimaryButton(if (count == 0) tr("onb.skip") else tr("common.continue"), onClick = next)
        },
    ) {
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (count == 0) tr("onb.no_apps") else trp("onb.apps_chosen", count), color = T.Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text(tr("onb.apps_examples"), color = T.Muted, fontSize = 14.sp)
                }
            }
            if (count > 0) {
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    vm.guardedPackages.take(6).forEach { LauncherIcon(it, it, size = 36) }
                }
            }
            Spacer(Modifier.height(14.dp))
            SoftButton(if (count == 0) tr("onb.choose_apps") else tr("onb.edit_apps"), Modifier.fillMaxWidth()) { showPicker = true }
        }
        Card {
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Default.AccessibilityNew, null, tint = T.Accent)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(if (serviceOn) tr("onb.pausing_on") else tr("onb.pausing_turn_on"), color = T.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        tr("onb.pausing_why"),
                        color = T.Muted, fontSize = 13.sp, lineHeight = 18.sp,
                    )
                    if (!serviceOn) {
                        Text(
                            tr("onb.open_a11y"),
                            color = T.Accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                                .clickable(role = Role.Button) { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                        )
                        Text(tr("onb.find_guard"), color = T.Muted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/** Reading reminders: how often and when, then the notification permission. */
@Composable
private fun RemindersStep(vm: MainViewModel, back: () -> Unit, next: () -> Unit) {
    val permission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { next() }
    StepScaffold(
        3,
        tr("onb.remind_title"),
        tr("onb.remind_sub"),
        back,
        footer = {
            PrimaryButton(tr("onb.remind_on")) {
                vm.update { it.copy(remindersOn = true) }
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    next()
                }
            }
            PlainButton(tr("common.not_now"), Modifier.fillMaxWidth()) {
                vm.update { it.copy(remindersOn = false) }
                next()
            }
        },
    ) {
        ReminderPreview(vm)
        Spacer(Modifier.height(4.dp))
        ReminderOptions(vm)
    }
}

@Composable
private fun SurahStep(vm: MainViewModel, back: () -> Unit, browse: () -> Unit, start: () -> Unit) {
    val goal = vm.state.goal
    val title = when (goal) {
        ReadingGoal.FAMILIAR -> tr("onb.surah_title.familiar")
        ReadingGoal.REVIEW -> tr("onb.surah_title.review")
        ReadingGoal.MEANING -> tr("onb.surah_title.meaning")
    }
    val subtitle = when (goal) {
        ReadingGoal.FAMILIAR -> tr("onb.surah_sub.familiar")
        ReadingGoal.REVIEW -> tr("onb.surah_sub.review")
        ReadingGoal.MEANING -> tr("onb.surah_sub.meaning")
    }
    StepScaffold(4, title, subtitle, back, footer = { PrimaryButton(tr("onb.start"), onClick = start) }) {
        val ids = Suggested.starters.map { it.first }.let { if (vm.state.selectedSurahId in it) it else listOf(vm.state.selectedSurahId) + it }
        ids.forEach { id ->
            val surah = vm.quran.surah(id) ?: return@forEach
            SurahChoice(surah, Suggested.starters.firstOrNull { it.first == id }?.second, vm.state.selectedSurahId == id) { vm.selectSurah(id) }
        }
        PlainButton(tr("onb.browse_all"), onClick = browse)
        Spacer(Modifier.height(4.dp))
        Text(tr("settings.session_length"), color = T.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Segmented(ReadingSessionLength.entries.map { it to it.label }, vm.state.readingSessionLength) { v ->
            vm.update { it.copy(readingSessionLength = v) }
        }
    }
}

@Composable
private fun SurahChoice(surah: Surah, note: String?, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(T.Surface)
            .border(2.dp, if (on) T.Accent else T.Surface, RoundedCornerShape(18.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { selected = on }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(surah.title, color = T.Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(listOfNotNull(trp("count.verses", surah.totalVerses), note).joinToString(" · "), color = T.Muted, fontSize = 13.sp)
        }
        Text(surah.nameArabic, color = if (on) T.Accent else T.MutedStrong, fontFamily = ArabicFont, fontSize = 22.sp)
    }
}

