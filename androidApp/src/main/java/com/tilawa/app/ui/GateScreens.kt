package com.tilawa.app.ui

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import com.tilawa.app.audio.RecitationScope
import com.tilawa.app.audio.Recitation
import com.tilawa.app.i18n.trp
import com.tilawa.app.i18n.tr
import androidx.compose.foundation.border
import androidx.compose.runtime.snapshotFlow
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.DpOffset
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import com.tilawa.app.data.Khatm
import com.tilawa.app.data.Mushaf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import com.tilawa.app.MainViewModel
import com.tilawa.app.Segment
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.mutableStateListOf
import com.tilawa.app.data.DoneInfo
import com.tilawa.app.data.Features
import com.tilawa.app.data.ReviewItem
import com.tilawa.app.data.ReadIn
import com.tilawa.app.data.ReadingGoal
import com.tilawa.app.data.Stats
import com.tilawa.app.data.Verse
import kotlinx.coroutines.delay

/** The pause: reading (Get familiar / Read with meaning) or recall (Muraja'ah), then the done screen. */
@Composable
fun GateScreen(vm: MainViewModel) {
    val done = vm.done
    when {
        done != null -> DoneScreen(vm, done)
        // A wird is read, even when the goal is Muraja'ah.
        vm.state.goal == ReadingGoal.REVIEW && vm.gateWirdId == null -> RecallScreen(vm)
        else -> ReadingScreen(vm)
    }
}

/** Quiet header on the paper: a small letterspaced title, with close and text settings kept faint. */
@Composable
private fun GateHeader(title: String, onClose: (() -> Unit)?, trailing: @Composable () -> Unit = { Spacer(Modifier.size(44.dp)) }) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onClose != null) {
            QuietIcon(tr("common.close"), onClose) { Icon(Icons.Default.Close, null, tint = T.Muted, modifier = Modifier.size(20.dp)) }
        } else {
            Spacer(Modifier.size(44.dp))
        }
        Text(
            title.uppercase(),
            color = T.Accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 2.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

@Composable
private fun QuietIcon(description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape)
            .clickable(onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** The one place to act, set apart from the reading surface by a hairline. */
@Composable
private fun BottomBar(label: String? = null, trailingLabel: String? = null, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(T.Paper)
            .drawBehind { drawLine(T.PaperLine, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }
            .padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (label != null) {
            Row(Modifier.fillMaxWidth()) {
                Text(label.uppercase(), color = T.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
                if (trailingLabel != null) Text(trailingLabel, color = T.Muted, fontSize = 12.sp)
            }
        }
        content()
    }
}

@Composable
private fun ArabicText(text: String, size: Int, color: Color, modifier: Modifier = Modifier) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Text(
            text,
            color = color,
            fontFamily = ReadingArabicFont,
            fontSize = size.sp,
            lineHeight = (size * 1.45).sp,
            textAlign = TextAlign.Center,
            modifier = modifier.fillMaxWidth(),
        )
    }
}

/** Small outlined verse number, centered above the verse. */
@Composable
internal fun VerseMark(number: Int) {
    Box(
        Modifier.size(28.dp)
            .drawBehind { drawCircle(T.Accent.copy(alpha = 0.45f), radius = size.minDimension / 2 - 0.5.dp.toPx(), style = Stroke(1.dp.toPx())) }
            .semantics { contentDescription = tr("gate.ayah_mark", number) },
        contentAlignment = Alignment.Center,
    ) { Text(number.toString(), color = T.Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun VerseDivider() {
    Box(Modifier.padding(vertical = 22.dp).width(56.dp).height(1.dp).background(T.PaperLine))
}

// MARK: Reading

/**
 * A reading pause, one page at a time. After the first page, "Keep reading" turns to the next one
 * (the rest of a wird, the next wird due today, then the main surah), and every page read counts.
 */
@Composable
private fun ReadingScreen(vm: MainViewModel) {
    val state = vm.state
    var page by remember { mutableStateOf(vm.firstSegment()) }
    val current = page ?: return
    // Pages already counted in this pause, and surahs finished along the way.
    val read = remember { mutableStateListOf<Segment>() }
    val finished = remember { mutableStateListOf<String>() }
    val verses = current.verses
    val surah = current.surah
    val canClose = vm.isManualGate
    var menu by remember { mutableStateOf(false) }
    val scroll = remember(current) { ScrollState(0) }
    val next = remember(current) { vm.nextSegment(current) }
    // The page thumbnail follows the verse at the top of the screen.
    val verseTops = remember(current) { mutableStateMapOf<Int, Int>() }
    val density = LocalDensity.current
    val topVerse by remember(current) {
        derivedStateOf {
            val line = scroll.value + with(density) { 160.dp.toPx() }.toInt()
            verseTops.filter { it.value <= line }.maxByOrNull { it.value }?.key ?: current.verses.firstOrNull()?.id
        }
    }
    val nowRef = topVerse?.let { Mushaf.Ref(surah.id, it) }
    val sessionRefs = remember(current) { verses.map { Mushaf.Ref(surah.id, it.id) }.toSet() }
    val mushafPage = nowRef?.let { Mushaf.page(it.surah, it.ayah) }
    val mushafLines = remember(mushafPage) { mushafPage?.let { Mushaf.lines(it, vm.quran) }.orEmpty() }
    var showingMushaf by remember { mutableStateOf(false) }
    val hints = LocalContext.current.getSharedPreferences("tilawa_hints", android.content.Context.MODE_PRIVATE)
    var mushafHintSeen by remember { mutableStateOf(hints.getBoolean("mushafThumbnailSeen", false)) }
    val seeMushafHint = {
        mushafHintSeen = true
        hints.edit().putBoolean("mushafThumbnailSeen", true).apply()
    }
    // The recitation player: the verses of this page in order, whether the bar is open, and whether the
    // page follows the ayah playing (scrolling by hand stops that until they tap the ayah in the bar).
    val recitationRefs = remember(current) { verses.map { Mushaf.Ref(surah.id, it.id) } }
    var playerOpen by remember { mutableStateOf(false) }
    var showReciters by remember { mutableStateOf(false) }
    var followsRecitation by remember { mutableStateOf(true) }
    var autoScrolling by remember { mutableStateOf(false) }
    var viewport by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    fun scrollToRecitation(ref: Mushaf.Ref) {
        val top = verseTops[ref.ayah] ?: return
        scope.launch {
            autoScrolling = true
            try {
                scroll.animateScrollTo((top + with(density) { 16.dp.toPx() }.toInt() - viewport / 3).coerceAtLeast(0))
            } finally {
                autoScrolling = false
            }
        }
    }
    LaunchedEffect(current) { Recitation.stop() }
    LaunchedEffect(scroll) {
        snapshotFlow { scroll.isScrollInProgress }.collect { if (it && !autoScrolling && Recitation.current != null) followsRecitation = false }
    }
    LaunchedEffect(Recitation.current) {
        Recitation.current?.let { if (followsRecitation && it in sessionRefs) scrollToRecitation(it) }
    }
    if (showingMushaf && mushafPage != null) {
        MushafPageSheet(mushafPage, vm.quran, sessionRefs, nowRef, dismiss = { showingMushaf = false })
    }

    BackHandler { if (canClose) vm.dismissGate() }

    // Whether the end of this page has been on screen. Done before that asks how far they read, so only
    // what was read is counted (they may have read on the Mushaf page, or stopped partway).
    var reachedEnd by remember(current) { mutableStateOf(false) }
    LaunchedEffect(current) {
        snapshotFlow { scroll.maxValue == 0 || scroll.value >= scroll.maxValue - with(density) { 24.dp.toPx() } }
            .collect { if (it) reachedEnd = true }
    }
    // Set while asking how far they read: what to do once they answer (true = keep reading, false = done).
    var askingHowFar by remember(current) { mutableStateOf<Boolean?>(null) }

    fun recordCurrent(upTo: Int? = null) {
        val segment = if (upTo == null) current else current.copy(verses = current.verses.filter { it.id <= upTo })
        if (segment.verses.isEmpty()) return
        vm.recordSegment(segment)?.let { finished += it }
        read += segment
    }

    fun finishOrContinue(keepReading: Boolean, upTo: Int? = null) {
        recordCurrent(upTo)
        if (keepReading) {
            // After a partial page, the next one starts right after the last verse they read.
            val readPart = if (upTo == null) current else current.copy(verses = current.verses.filter { it.id <= upTo })
            vm.nextSegment(readPart, partial = upTo != null && upTo < (verses.lastOrNull()?.id ?: 0))
                ?.let { page = it } ?: vm.finishSession(read.toList(), finished.toList())
        } else {
            vm.finishSession(read.toList(), finished.toList())
        }
    }

    // Done or Keep reading before the end of the page has been on screen: ask how far they read first.
    fun leave(keepReading: Boolean) {
        Recitation.stop()
        if (!reachedEnd && verses.size > 1) askingHowFar = keepReading
        else finishOrContinue(keepReading)
    }

    fun done() = leave(keepReading = false)

    askingHowFar?.let { keepReading ->
        HowFarSheet(
            verses = verses.map { it.id },
            start = topVerse ?: verses.first().id,
            dismiss = { askingHowFar = null },
        ) { upTo ->
            askingHowFar = null
            finishOrContinue(keepReading, upTo)
        }
    }

    val range = when {
        verses.isEmpty() -> ""
        verses.size == 1 -> tr("gate.range_one", verses.first().id, surah.totalVerses)
        else -> tr("gate.range", verses.first().id, verses.last().id, surah.totalVerses)
    }
    val sessionCount = read.sumOf { it.verses.size }

    Column(Modifier.fillMaxSize().background(T.Paper).statusBarsPadding().navigationBarsPadding()) {
        GateHeader(tr("gate.surah", surah.title), if (canClose) vm::dismissGate else null) {
            Box {
                QuietIcon(tr("gate.text_settings"), { menu = true }) {
                    Text("Aa", color = T.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                DropdownMenu(
                    expanded = menu,
                    onDismissRequest = { menu = false },
                    offset = DpOffset((-8).dp, 4.dp),
                    shape = RoundedCornerShape(20.dp),
                    containerColor = T.Surface,
                    tonalElevation = 0.dp,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, T.PaperLine),
                ) {
                    TextSettings(vm) { menu = false; showReciters = true }
                }
            }
        }
        RecitationScope()
        if (showReciters) ReciterSheet { showReciters = false }
        RecitationError()

        Box(Modifier.weight(1f).onGloballyPositioned { viewport = it.size.height }) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 28.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Room for the page thumbnail, so it doesn't cover the first verse.
            if (mushafPage != null) Spacer(Modifier.height(78.dp))
            if (current.wirdId != null && current.wirdId != Khatm.SEGMENT_ID && current.wirdId != Mushaf.READ_HERE_ID && verses.firstOrNull()?.id == 1) {
                Text(tr("gate.todays_wird_caps"), color = T.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(16.dp))
            }
            if (state.readIn == ReadIn.ENGLISH && verses.any { it.translation == null }) {
                Text(tr("gate.no_english"), color = T.Muted, fontSize = 13.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
            }
            verses.forEachIndexed { index, verse ->
                if (index > 0) VerseDivider()
                Column(
                    Modifier.onGloballyPositioned { verseTops[verse.id] = it.positionInParent().y.toInt() },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    VerseMark(verse.id)
                    val playing = Recitation.current == Mushaf.Ref(surah.id, verse.id)
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (playing) T.AccentTint else Color.Transparent).padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        VerseLines(verse, state.readIn, state.showArabic, state.showTransliteration, state.showMeaning)
                    }
                }
            }
            // Room for the player, so it doesn't cover the last verse.
            Spacer(Modifier.height(72.dp))
        }
        if (recitationRefs.isNotEmpty()) {
            ReadingAudioControls(
                refs = recitationRefs,
                visibleIndex = recitationRefs.indexOf(nowRef).coerceAtLeast(0),
                expanded = playerOpen,
                onExpandedChange = { playerOpen = it },
                follow = { ref -> followsRecitation = true; scrollToRecitation(ref) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        if (mushafPage != null) {
            Column(
                Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 14.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MushafThumbnail(mushafPage, mushafLines, sessionRefs, nowRef) {
                    Recitation.stop()
                    seeMushafHint()
                    showingMushaf = true
                }
                // Explained once, the first time someone sees it.
                AnimatedVisibility(!mushafHintSeen, exit = fadeOut()) { MushafHint(seeMushafHint) }
            }
        }
        }

        val label = when {
            sessionCount > 0 -> trp("done.verses_read", sessionCount)
            current.wirdId == Khatm.SEGMENT_ID -> tr("khatm.title")
            current.wirdId == Mushaf.READ_HERE_ID -> tr("khatm.juz", Mushaf.juz(Mushaf.page(current.surah.id, verses.firstOrNull()?.id ?: 1)))
            current.wirdId != null -> tr("gate.todays_wird")
            canClose -> tr("gate.reading")
            else -> tr("gate.moment")
        }
        BottomBar(
            label = label,
            trailingLabel = range,
        ) {
            SessionProgress(state.readingSessionLength)
            when {
                next != null -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SoftButton(if (next.surah.id != surah.id) tr("gate.next_surah", next.surah.title) else tr("gate.keep_reading"), Modifier.weight(1f)) {
                        leave(keepReading = true)
                    }
                    Box(Modifier.weight(1f)) {
                        PrimaryButton(tr("common.done")) { done() }
                    }
                }
                else -> PrimaryButton(if (read.isEmpty()) tr("gate.done_reading") else tr("common.done")) { done() }
            }
        }
    }
}

/**
 * Done before the end of the page: how far they read, so the record and their place match. Starts at the
 * verse they were on; "All of it" is there for anyone who read the rest on the Mushaf page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HowFarSheet(verses: List<Int>, start: Int, dismiss: () -> Unit, save: (Int) -> Unit) {
    var upTo by remember { mutableIntStateOf(start.coerceIn(verses.first(), verses.last())) }
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = T.Paper,
        contentColor = T.Ink,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 20.dp)) {
            Text(tr("howfar.title"), color = T.Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(tr("howfar.sub"), color = T.Muted, fontSize = 15.sp, lineHeight = 21.sp)
            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(T.Surface)
                    .border(1.dp, T.PaperLine, RoundedCornerShape(18.dp)).padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("howfar.up_to"), color = T.Muted, fontSize = 15.sp, modifier = Modifier.weight(1f))
                StepButton("−", tr("howfar.less"), upTo > verses.first()) { upTo -= 1 }
                Text(
                    "$upTo", color = T.Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                    modifier = Modifier.width(56.dp).semantics { contentDescription = tr("howfar.up_to_n", upTo) },
                )
                StepButton("+", tr("howfar.more"), upTo < verses.last()) { upTo += 1 }
            }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton(tr("howfar.up_to_n", upTo), Modifier.weight(1f)) { save(upTo) }
                Box(Modifier.weight(1f)) { PrimaryButton(tr("howfar.all")) { save(verses.last()) } }
            }
        }
    }
}

@Composable
private fun StepButton(symbol: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(if (enabled) T.AccentTint else T.Track)
            .clickable(enabled = enabled, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Text(symbol, color = if (enabled) T.Accent else T.Muted, fontSize = 22.sp, fontWeight = FontWeight.SemiBold) }
}

/**
 * The session's time goal: counts only while Tilawa is on screen, and never holds anyone back
 * ("Keep reading" and "Done" are there from the start).
 */
@Composable
private fun SessionProgress(length: com.tilawa.app.data.ReadingSessionLength) {
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    var spent by remember { mutableIntStateOf(0) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) { delay(1_000); spent += 1 }
        }
    }
    val remaining = (length.seconds - spent).coerceAtLeast(0)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            if (remaining == 0) tr("session.goal_reached") else tr("session.left", remaining / 60, remaining % 60),
            color = if (remaining == 0) T.Accent else T.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium,
        )
        ThinProgress(spent.toFloat() / length.seconds)
    }
}

@Composable
private fun ThinProgress(value: Float) {
    Box(Modifier.fillMaxWidth().height(2.dp).background(T.PaperLine)) {
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).height(2.dp).background(T.Accent))
    }
}

@Composable
private fun Translit(text: String, size: Int) {
    Text(text, color = T.Muted, fontFamily = SerifItalicFont, fontSize = size.sp, lineHeight = (size * 1.4).sp, textAlign = TextAlign.Center)
}

/** One verse: the text the person reads, large; the others smaller underneath. */
@Composable
internal fun VerseLines(verse: Verse, readIn: ReadIn, showArabic: Boolean, showTranslit: Boolean, showMeaning: Boolean) {
    val translation = verse.translation
    // Without a translation, an English reader still gets the Arabic.
    val main = if (readIn == ReadIn.ENGLISH && translation == null) ReadIn.ARABIC else readIn
    when (main) {
        ReadIn.ARABIC -> ArabicText(verse.text, 44, T.Ink)
        ReadIn.TRANSLITERATION -> Text(verse.transliteration, color = T.Ink, fontFamily = SerifFont, fontSize = 28.sp, lineHeight = 38.sp, textAlign = TextAlign.Center)
        ReadIn.ENGLISH -> Text(translationText(translation!!), color = T.Ink, fontFamily = SerifFont, fontSize = 23.sp, lineHeight = 32.sp, textAlign = TextAlign.Center)
    }
    if (main != ReadIn.ARABIC && showArabic) ArabicText(verse.text, if (main == ReadIn.TRANSLITERATION) 28 else 30, T.MutedStrong)
    if (main != ReadIn.TRANSLITERATION && showTranslit) Translit(verse.transliteration, if (main == ReadIn.ARABIC) 20 else 17)
    if (main != ReadIn.ENGLISH && showMeaning && translation != null) {
        Text(translationText(translation), color = T.InkSoft, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
    }
    if (translation != null && (main == ReadIn.ENGLISH || showMeaning)) Footnotes(verse.footnotes)
}

/** The "Aa" card: which text to read in, and what else to show with it. */
@Composable
private fun TextSettings(vm: MainViewModel, chooseReciter: (() -> Unit)? = null) {
    val state = vm.state
    Column(Modifier.width(300.dp).padding(horizontal = 20.dp, vertical = 10.dp)) {
        if (chooseReciter != null) {
            MenuLabel(tr("aa.recitation"))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = chooseReciter).padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ReciterAvatar(Recitation.reciter, 36.dp)
                Column(Modifier.weight(1f)) {
                    Text(Recitation.reciter.name, color = T.Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(tr("reciter.title"), color = T.Muted, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        MenuLabel(tr("aa.read_in"))
        Spacer(Modifier.height(8.dp))
        Segmented(ReadIn.entries.map { it to it.short }, state.readIn) { v -> vm.update { it.copy(readIn = v) } }
        Spacer(Modifier.height(16.dp))
        MenuLabel(tr("aa.also_show"))
        val others = ReadIn.entries.filter { it != state.readIn }
        others.forEachIndexed { i, other ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(T.PaperLine))
            when (other) {
                ReadIn.ARABIC -> MenuToggle(tr("aa.arabic"), tr("aa.arabic_detail"), state.showArabic) { v -> vm.update { it.copy(showArabic = v) } }
                ReadIn.TRANSLITERATION -> MenuToggle(tr("aa.translit"), tr("aa.translit_detail"), state.showTransliteration) { v -> vm.update { it.copy(showTransliteration = v) } }
                ReadIn.ENGLISH -> MenuToggle(tr("aa.meaning"), tr("aa.meaning_detail"), state.showMeaning) { v -> vm.update { it.copy(showMeaning = v) } }
            }
        }
    }
}

@Composable
private fun MenuLabel(text: String) {
    Text(text.uppercase(), color = T.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun MenuToggle(label: String, detail: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = if (enabled) T.Ink else T.Muted, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(detail, color = T.Muted, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = T.Accent,
                checkedBorderColor = T.Accent,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = T.Track,
                uncheckedBorderColor = T.Outline,
                disabledCheckedThumbColor = Color.White,
                disabledCheckedTrackColor = T.Accent.copy(alpha = 0.4f),
                disabledCheckedBorderColor = Color.Transparent,
            ),
            thumbContent = null,
            modifier = Modifier.scale(0.85f),
        )
    }
}

// MARK: Recall (Muraja'ah)

@Composable
private fun RecallScreen(vm: MainViewModel) {
    val state = vm.state
    val surah = vm.surah ?: return
    // Chosen per verse, so recording the review doesn't swap the verse underneath.
    var verse by remember { mutableStateOf(Stats.nextReviewVerse(surah, state)) }
    val current = verse ?: return
    // Verses reviewed in this sitting (ayah, recalled), and whether the current one is marked already.
    var reviewed by remember { mutableStateOf(listOf<Pair<Int, Boolean>>()) }
    var marked by remember(current.id) { mutableStateOf(false) }
    val stage = remember(current.id) { Stats.reviewStage(current.id, vm.state) }
    var revealed by remember(current.id) { mutableStateOf(false) }
    val canClose = vm.isManualGate

    // What "Next ayah" would show: the next one due, skipping the current one and those reviewed in this sitting.
    val skip = reviewed.map { it.first }.toSet() + current.id
    val upcoming = remember(reviewed, current.id, vm.state) {
        val hidden = vm.state.reviewItems.toMutableMap()
        skip.forEach { id -> hidden[id] = (hidden[id] ?: ReviewItem(stage = Stats.NEW_VERSE_STAGE)).copy(dueAt = Long.MAX_VALUE) }
        Stats.nextReviewVerse(surah, vm.state.copy(reviewItems = hidden))?.takeIf { it.id !in skip }
    }
    fun record(recalled: Boolean) {
        if (marked) return
        vm.recordReview(current, recalled)
        reviewed = reviewed + (current.id to recalled)
        marked = true
    }
    fun end() = vm.finishReviews(reviewed)

    BackHandler { if (canClose) vm.dismissGate() }

    val caption = when {
        marked -> tr("recall.noted")
        revealed && stage == 3 -> tr("recall.green")
        revealed -> tr("recall.full")
        stage == 0 -> tr("recall.stage0")
        stage == 1 -> tr("recall.stage1")
        stage == 2 -> tr("recall.stage2")
        else -> tr("recall.stage3")
    }

    Column(Modifier.fillMaxSize().background(T.Paper).statusBarsPadding().navigationBarsPadding()) {
        GateHeader(tr("recall.header", surah.title), if (canClose) vm::dismissGate else null)
        RecitationScope()
        RecitationError()
        LaunchedEffect(current.id) { Recitation.stop() }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VerseMark(current.id)
                if (stage == 0 || revealed) VerseRecitationButton(Mushaf.Ref(surah.id, current.id))
            }
            Text(caption, color = T.Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
            // People who don't read the Arabic script recall the transliteration instead.
            val arabic = state.readIn == ReadIn.ARABIC
            FadingVerse(if (arabic) current.words else current.transliterationWords, stage, revealed, arabic)
            if (stage == 0 && arabic && state.showTransliteration) Translit(current.transliteration, 20)
            if (stage == 0 && !arabic && state.showArabic) ArabicText(current.text, 28, T.MutedStrong)
            VerseDivider()
            Overline(if (stage == 3 && !revealed) tr("recall.means") else tr("recall.meaning"), color = T.Muted)
            Text(translationText(current.translation ?: tr("recall.ayah_of", current.id, surah.title)), color = T.InkSoft, fontFamily = SerifFont, fontSize = 20.sp, lineHeight = 28.sp, textAlign = TextAlign.Center)
            if (revealed || stage < 3) Footnotes(current.footnotes)
        }

        val barLabel = when (reviewed.size) {
            0 -> tr("recall.review")
            else -> trp("done.ayahs_reviewed", reviewed.size)
        }
        // "Next ayah" (when there's another) and "Done"; [recalled] marks the current verse first, null if marked already.
        @Composable
        fun NextOrDone(recalled: Boolean?) {
            val next = upcoming
            if (next != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SoftButton(tr("recall.next"), Modifier.weight(1f)) {
                        recalled?.let { record(it) }
                        verse = next
                    }
                    Box(Modifier.weight(1f)) { PrimaryButton(tr("common.done")) { recalled?.let { record(it) }; end() } }
                }
            } else {
                PrimaryButton(tr("common.done")) { recalled?.let { record(it) }; end() }
            }
        }
        BottomBar(label = barLabel, trailingLabel = tr("gate.range_one", current.id, surah.totalVerses)) {
            SessionProgress(state.readingSessionLength)
            when {
                marked -> NextOrDone(null)
                stage == 3 && !revealed -> PrimaryButton(tr("recall.tap_check")) { revealed = true }
                stage == 3 -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Say how it went; then offer the next ayah, or finish when there's none.
                    SoftButton(tr("recall.again_soon"), Modifier.weight(1f)) { record(false); if (upcoming == null) end() }
                    Box(Modifier.weight(1f)) { PrimaryButton(tr("recall.knew")) { record(true); if (upcoming == null) end() } }
                }
                else -> {
                    NextOrDone(!revealed)
                    if (stage > 0 && !revealed) PlainButton(tr("recall.show_full")) { revealed = true }
                }
            }
            if (Features.APP_PAUSING) Text(tr("recall.opens_anyway"), color = T.Muted, fontSize = 12.sp)
        }
    }
}

/** The verse word by word (Arabic right to left, or transliteration left to right), with words faded or hidden by stage. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FadingVerse(words: List<String>, stage: Int, revealed: Boolean, arabic: Boolean) {
    val label = when {
        revealed || stage == 0 -> words.joinToString(" ")
        stage == 2 && words.isNotEmpty() -> tr("recall.first_then", words.first())
        else -> tr("recall.this_verse")
    }
    CompositionLocalProvider(LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        FlowRow(
            Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label },
            horizontalArrangement = Arrangement.spacedBy(if (arabic) 12.dp else 8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            words.forEachIndexed { index, word ->
                // Masked words are fully hidden (a dotted line keeps their place), so they have to be recalled.
                val hidden = (stage == 1 && index % 2 == 1) || (stage == 2 && index > 0) || stage == 3
                val target = when {
                    revealed && hidden -> T.Accent
                    hidden -> Color.Transparent
                    else -> T.Ink
                }
                val color by animateColorAsState(target, label = "word")
                val underline = hidden && !revealed
                Text(
                    word,
                    color = color,
                    fontFamily = if (arabic) ReadingArabicFont else SerifFont,
                    fontSize = if (arabic) 42.sp else 28.sp,
                    lineHeight = if (arabic) 62.sp else 40.sp,
                    modifier = Modifier.drawBehind {
                        if (underline) {
                            drawLine(
                                T.Outline,
                                Offset(0f, size.height - 4.dp.toPx()),
                                Offset(size.width, size.height - 4.dp.toPx()),
                                strokeWidth = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 6.dp.toPx())),
                            )
                        }
                    },
                )
            }
        }
    }
}

// MARK: Done

@Composable
private fun DoneScreen(vm: MainViewModel, info: DoneInfo) {
    val target = vm.targetApp
    val appName = target?.let { vm.appLabel(it) }
    val ms = vm.state.lockDelay.millis
    val unlock = when {
        target == null -> tr("done.well_done")
        ms == null -> tr("done.app_open", appName)
        else -> {
            val minutes = ms / 60_000
            val span = if (minutes >= 60) trp("span.hours", (minutes / 60).toInt()) else trp("span.minutes", minutes.toInt())
            tr("done.app_open_for", appName, span)
        }
    }
    BackHandler { vm.closeDone() }

    Column(Modifier.fillMaxSize().background(T.Mist).statusBarsPadding().navigationBarsPadding()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(88.dp).clip(CircleShape).background(T.AccentTint), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Check, null, tint = T.Accent, modifier = Modifier.size(40.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text(info.headline, color = T.Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(unlock, color = T.Muted, fontSize = 16.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                val days = vm.state.streakDays
                StreakPill(trp("streak.days", days))
                InfoPill(info.chip)
            }
        }

        Card(Modifier.padding(horizontal = 24.dp), radius = 20.dp) {
            Overline(info.cardLabel)
            Spacer(Modifier.height(8.dp))
            if (info.cardTextIsArabic) ArabicText(info.cardText, 22, T.InkSoft)
            else Text(translationText(info.cardText), color = T.InkSoft, fontSize = 16.sp, lineHeight = 23.sp)
            Spacer(Modifier.height(8.dp))
            Text(info.cardRef, color = T.Muted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(24.dp))
        Box(Modifier.padding(horizontal = 24.dp)) {
            PrimaryButton(if (appName != null) tr("done.continue_to", appName) else tr("common.done")) { vm.closeDone() }
        }
        Spacer(Modifier.height(24.dp))
    }
}
