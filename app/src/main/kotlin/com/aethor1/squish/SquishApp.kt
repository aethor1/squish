package com.aethor1.squish

import android.Manifest
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

private fun cut(weight: Int) =
    Font(R.font.bricolage, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val Bricolage = FontFamily(cut(500), cut(700), cut(800))

val longDate = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.ENGLISH)
private val shortDate = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH)

fun recapSeason(today: LocalDate, year: Int) =
    (today.monthValue == 12 && today.dayOfMonth >= 20 && year == today.year) || (today.monthValue == 1 && year == today.year - 1)

fun describe(date: LocalDate, day: Day?): String {
    val mood = day?.let { Mood.entries[it.mood].word } ?: "Not colored yet"
    val note = day?.note?.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
    return "${date.format(longDate)}. $mood.$note"
}

@Composable
fun SquishTheme(skin: Skin, content: @Composable () -> Unit) {
    val base = if (skin === Skin.Night) darkColorScheme() else lightColorScheme()
    val text = Color(skin.text)
    val colors = base.copy(
        primary = text,
        onPrimary = Color(skin.mat),
        surface = Color(skin.mat),
        onSurface = text,
        onSurfaceVariant = Color(skin.quiet),
        surfaceContainerLow = Color(skin.mat),
        surfaceContainerHigh = Color(skin.mat),
        surfaceContainerHighest = Color(skin.blankSide),
        outline = Color(skin.quiet),
    )
    val type = MaterialTheme.typography
    val words = TextStyle(fontFamily = Bricolage, fontWeight = FontWeight(500), fontSize = 17.sp, lineHeight = 23.sp)
    MaterialTheme(
        colorScheme = colors,
        typography = type.copy(
            headlineLarge = words.copy(fontWeight = FontWeight(800), fontSize = 34.sp, lineHeight = 38.sp),
            headlineSmall = words.copy(fontWeight = FontWeight(800), fontSize = 27.sp, lineHeight = 32.sp),
            bodyLarge = words,
            bodyMedium = words.copy(fontSize = 15.sp, lineHeight = 20.sp),
            labelLarge = words.copy(fontWeight = FontWeight(700), fontSize = 15.sp, lineHeight = 20.sp),
        ),
    ) {
        CompositionLocalProvider(LocalContentColor provides text, content = content)
    }
}

@Composable
fun SquishApp(store: DayStore) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val skin = if (isSystemInDarkTheme()) Skin.Night else Skin.Day
    val calm = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val days by store.days.collectAsStateWithLifecycle()
    val problem by store.problem.collectAsStateWithLifecycle()

    var today by rememberSaveable { mutableStateOf(squishDay(LocalDateTime.now())) }
    var selectedDay by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    val selected = LocalDate.ofEpochDay(selectedDay)
    var sliding by remember { mutableStateOf<Int?>(null) }
    var splash by remember { mutableStateOf<Splash?>(null) }
    var hint by remember { mutableStateOf<String?>(null) }
    var undoable by remember { mutableStateOf<Pair<LocalDate, Day>?>(null) }
    var noteVersion by remember { mutableIntStateOf(0) }
    var menu by rememberSaveable { mutableStateOf(false) }
    var shownUntil by remember { mutableStateOf<LocalDate?>(null) }
    var playing by remember { mutableStateOf<Job?>(null) }
    var album by rememberSaveable { mutableStateOf(false) }
    var recapYear by rememberSaveable { mutableStateOf<Int?>(null) }
    var photoVersion by remember { mutableIntStateOf(0) }
    var photosOf by remember { mutableStateOf(0L) }
    val photos by produceState(emptyList<DayPhoto>(), selectedDay, photoVersion) {
        if (value.isNotEmpty() && photosOf != selectedDay) value = emptyList()
        delay(90)
        value = Photos.on(context, selected)
        photosOf = selectedDay
    }

    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    fun refreshToday() {
        val now = squishDay(LocalDateTime.now())
        if (now != today) {
            if (selectedDay == today.toEpochDay() || selectedDay > now.toEpochDay()) selectedDay = now.toEpochDay()
            today = now
        }
    }
    fun refreshPhotos() = scope.launch {
        photoVersion++
        if (Photos.automatic(context)) {
            Photos.fillInDates(context)
            photoVersion++
        }
    }
    LifecycleResumeEffect(Unit) {
        refreshToday()
        val dates = refreshPhotos()
        onPauseOrDispose { dates.cancel() }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(20_000)
            refreshToday()
        }
    }
    LaunchedEffect(hint) {
        if (hint != null) {
            delay(2600)
            hint = null
        }
    }

    fun stopPlaying() {
        playing?.cancel()
        playing = null
        shownUntil = null
    }

    fun select(date: LocalDate) {
        if (date < FIRST_DAY || date > today) return
        stopPlaying()
        focus.clearFocus()
        hint = null
        undoable = null
        selectedDay = date.toEpochDay()
    }

    fun play() {
        val colored = store.days.value.keys.filter { it.year == selected.year }.sorted()
        if (colored.isEmpty()) {
            hint = "Nothing to play yet"
            return
        }
        stopPlaying()
        playing = scope.launch {
            shownUntil = colored.first().minusDays(1)
            delay(400)
            val beat = (7000L / colored.size).coerceIn(18, 220)
            for (date in colored) {
                shownUntil = date
                delay(beat)
            }
            delay(500)
            shownUntil = null
            splash = Splash(colored.last(), 0.7f)
        }
    }

    fun openRecap(year: Int) {
        stopPlaying()
        focus.clearFocus()
        val left = RECAP_NEEDS - store.days.value.keys.count { it.year == year }
        if (left > 0) hint = "Color $left more ${if (left == 1) "day" else "days"} first" else recapYear = year
    }

    BackHandler(shownUntil != null) { stopPlaying() }

    SquishTheme(skin) {
        val board: @Composable (Modifier) -> Unit = { modifier ->
            YearBoard(
                year = selected.year,
                days = days,
                today = today,
                selected = selected,
                shownUntil = shownUntil,
                splash = splash,
                calm = calm,
                skin = skin,
                onSelect = ::select,
                onTooEarly = { hint = "That day hasn't happened yet" },
                modifier = modifier,
            )
        }
        val header: @Composable () -> Unit = {
            Header(
                year = selected.year,
                canGoBack = selected.year > FIRST_DAY.year,
                canGoForward = selected.year < today.year,
                onYear = { year -> select(if (year == today.year) today else LocalDate.of(year, 12, 31)) },
                onToday = if (selected != today) ({ select(today) }) else null,
                onRecap = if (recapSeason(today, selected.year)) ({ openRecap(selected.year) }) else null,
                onMenu = { menu = true },
            )
        }
        val panel: @Composable (Dp) -> Unit = { tileHeight ->
            val shown = shownUntil ?: selected
            val day = days[shown]
            val title = when {
                sliding != null -> Mood.entries[sliding!!].word
                hint != null -> hint.orEmpty()
                day != null -> Mood.entries[day.mood].word
                shown == today -> "How was today?"
                else -> "How was this day?"
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    var tight by remember(shown) { mutableStateOf(false) }
                    Text(
                        shown.format(if (tight) shortDate else longDate),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(skin.quiet),
                        maxLines = 1,
                        onTextLayout = { if (it.hasVisualOverflow) tight = true },
                    )
                }
                if (shownUntil == null) PhotoTile(photos, skin, { album = true })
            }
            MoodTile(
                mood = day?.mood,
                label = "How was ${selected.format(longDate)}",
                calm = calm,
                skin = skin,
                onSlide = {
                    if (it != null) {
                        stopPlaying()
                        focus.clearFocus()
                    }
                    sliding = it
                },
                onMood = { mood ->
                    if (shownUntil != null) {
                        stopPlaying()
                        return@MoodTile
                    }
                    val before = store.days.value[selected]
                    store.setMood(selected, mood)
                    if (Reminder.shouldAsk(context)) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    undoable = before?.takeIf { it.mood != mood }?.let { selected to it }
                    hint = null
                    splash = Splash(selected)
                },
                modifier = Modifier.fillMaxWidth().height(tileHeight),
            )
            val playingNow = shownUntil != null
            val undo = undoable?.takeIf { it.first == selected && !playingNow }?.second
            Note(
                key = if (playingNow) Unit else selected to noteVersion,
                start = if (playingNow) "" else day?.note.orEmpty(),
                enabled = day != null && !playingNow,
                hint = when {
                    playingNow -> "Playing ${selected.year}"
                    day != null -> "A few words about why"
                    store.draft(selected) != null -> "Pick a color to save your note"
                    else -> "Squish the tile to color this day"
                },
                skin = skin,
                onNote = { text ->
                    store.days.value[selected]?.let {
                        if (it.note != text) {
                            store.set(selected, it.copy(note = text))
                            undoable = null
                        }
                    }
                },
                action = if (playingNow) "Stop" else if (undo != null) "Undo" else if (day != null) "Clear" else null,
                onAction = {
                    if (playingNow) {
                        stopPlaying()
                    } else if (undo != null) {
                        store.set(selected, undo)
                        undoable = null
                        splash = Splash(selected)
                    } else {
                        undoable = store.days.value[selected]?.let { selected to it }
                        store.set(selected, null)
                        focus.clearFocus()
                    }
                    noteVersion++
                },
            )
        }

        val density = LocalDensity.current
        val ime = WindowInsets.ime
        val bars = WindowInsets.navigationBars
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(skin.mat))
                .offset { IntOffset(0, -(ime.getBottom(density) - bars.getBottom(density)).coerceAtLeast(0)) }
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                .padding(horizontal = 20.dp),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                if (maxWidth > maxHeight) {
                    val tall = maxHeight > 400.dp
                    Row(Modifier.fillMaxSize().padding(vertical = 8.dp), Arrangement.spacedBy(28.dp)) {
                        board(Modifier.weight(1.5f).fillMaxHeight())
                        Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.SpaceBetween) {
                            header()
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { panel(if (tall) 132.dp else 88.dp) }
                        }
                    }
                } else {
                    Column(
                        Modifier.fillMaxHeight().widthIn(max = 560.dp).align(Alignment.Center).padding(bottom = 12.dp),
                        Arrangement.spacedBy(8.dp),
                    ) {
                        header()
                        board(Modifier.fillMaxWidth().weight(1f))
                        panel(132.dp)
                    }
                }
            }
        }

        Box(Modifier.fillMaxWidth().background(Color(skin.mat)).windowInsetsTopHeight(WindowInsets.statusBars))

        if (menu) {
            Menu(
                store = store,
                skin = skin,
                year = selected.year,
                today = today,
                onPlay = ::play,
                onRecap = { openRecap(selected.year) },
                onLoaded = {
                    undoable = null
                    noteVersion++
                    splash = Splash(selected)
                },
                onPhotos = { refreshPhotos() },
                onClose = { menu = false },
            )
        }
        if (album) PhotoSheet(selected, photos, skin, { photoVersion++ }, { album = false })
        recapYear?.let { year ->
            val recap = remember(year, days) { Recap.of(year, days) }
            if (recap == null) recapYear = null else RecapScreen(recap, calm, skin) { recapYear = null }
        }
        problem?.let { Notice(it, store::dismissProblem) }
    }
}

@Composable
private fun Header(year: Int, canGoBack: Boolean, canGoForward: Boolean, onYear: (Int) -> Unit, onToday: (() -> Unit)?, onRecap: (() -> Unit)?, onMenu: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("$year", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(6.dp))
        Arrow("Year before", -1f, canGoBack) { onYear(year - 1) }
        Arrow("Year after", 1f, canGoForward) { onYear(year + 1) }
        Spacer(Modifier.weight(1f))
        if (onToday != null) {
            TextButton(onToday) { Text("Today") }
        } else if (onRecap != null) {
            TextButton(onRecap) { Text("Recap") }
        }
        val color = MaterialTheme.colorScheme.onSurface
        IconButton(onMenu, Modifier.semantics { contentDescription = "Menu" }) {
            Canvas(Modifier.size(24.dp)) {
                for (i in -1..1) drawCircle(color, 2.4.dp.toPx(), Offset(size.width / 2 + i * 8.dp.toPx(), size.height / 2))
            }
        }
    }
}

@Composable
private fun Arrow(name: String, direction: Float, enabled: Boolean, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.25f)
    IconButton(onClick, Modifier.semantics { contentDescription = name }, enabled) {
        Canvas(Modifier.size(24.dp)) {
            val reach = 3.5.dp.toPx() * direction
            val chevron = Path().apply {
                moveTo(center.x - reach, center.y - 7.dp.toPx())
                lineTo(center.x + reach, center.y)
                lineTo(center.x - reach, center.y + 7.dp.toPx())
            }
            drawPath(chevron, color, style = Stroke(3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
private fun Note(
    key: Any,
    start: String,
    enabled: Boolean,
    hint: String,
    skin: Skin,
    onNote: (String) -> Unit,
    action: String?,
    onAction: () -> Unit,
) {
    val focus = LocalFocusManager.current
    val field = remember(key) { TextFieldState(start) }
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.drop(1).collect { onNote(it) }
    }
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(start, typing) {
        if (!typing && field.text.toString() != start) field.setTextAndPlaceCursorAtEnd(start)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(skin.blank), RoundedCornerShape(18.dp))
            .heightIn(min = 72.dp)
            .padding(start = 18.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            state = field,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 10.dp)
                .onFocusChanged { typing = it.isFocused }
                .semantics { if (field.text.isEmpty()) contentDescription = "Note for this day" },
            enabled = enabled,
            inputTransformation = InputTransformation.maxLength(NOTE_LIMIT),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color(skin.text)),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            onKeyboardAction = { focus.clearFocus() },
            lineLimits = TextFieldLineLimits.MultiLine(1, 2),
            cursorBrush = SolidColor(Color(skin.text)),
            decorator = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (field.text.isEmpty()) {
                        Text(
                            hint,
                            color = Color(skin.quiet),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
        if (action != null) TextButton(onAction) { Text(action) }
    }
}
