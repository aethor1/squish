package com.aethor1.squish

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.IOException
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun recapLines(recap: Recap): List<String> = listOfNotNull(
    "${recap.days.size} days, mostly ${Mood.entries[recap.topMood].word}",
    recap.streak?.let { "${it.length} good days in a row" },
    recap.bestMonth?.let { "Best month: ${it.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}" },
)

@Composable
fun RecapScreen(recap: Recap, calm: Boolean, skin: Skin, onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var at by rememberSaveable { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }
    var story by remember { mutableStateOf(Story(letter(recap), step = Step.Writing)) }
    val photos by produceState(emptyList<Pair<LocalDate, DayPhoto>>(), recap) { value = bestPhotos(context, recap) }
    val press = remember { Animatable(0f) }
    LaunchedEffect(recap) { story = StoryWriter.write(recap) }

    val scenes = remember(recap, photos) { script(recap, photos.map { it.first }.toSet()) }
    val scene = scenes[at.coerceIn(scenes.indices)]
    val back by animateColorAsState(scene.color?.let { Color(skin.face(it.toFloat())) } ?: Color(skin.mat), tween(320), label = "back")
    val ink = if (scene.color == null) Color(skin.text) else Color(INK)
    val face by animateFloatAsState(scene.face.toFloat(), spring(0.6f, 240f), label = "face")

    fun talk(strength: Float) {
        if (!calm) scope.launch {
            press.snapTo(strength)
            press.animateTo(0f, spring(0.24f, 340f))
        }
    }

    fun go(step: Int) {
        val next = at + step
        if (next < 0) return
        if (next > scenes.lastIndex) {
            onClose()
            return
        }
        at = next
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        talk(1f)
    }

    fun share() {
        scope.launch {
            try {
                val intent = withContext(Dispatchers.IO) {
                    sharePicture(context, drawPicture(context, skin, recap.year, recap.days, recap.title, recapLines(recap)), recap.year)
                }
                context.startActivity(intent)
            } catch (error: IOException) {
                notice = "The picture didn't save. Free up some storage and try again."
            }
        }
    }

    BackHandler { if (at > 0) go(-1) else onClose() }

    Box(
        Modifier
            .fillMaxSize()
            .background(back)
            .pointerInput(scenes.size) { detectTapGestures { go(if (it.x < size.width * 0.3f) -1 else 1) } }
            .semantics {
                onClick("Next") {
                    go(1)
                    true
                }
            },
        Alignment.TopCenter,
    ) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 24.dp).widthIn(max = 560.dp).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(5.dp)) {
                scenes.forEachIndexed { i, _ ->
                    Box(
                        Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp))
                            .background(ink.copy(alpha = if (i <= at) 1f else 0.25f)),
                    )
                }
            }
            TextButton(onClose, Modifier.align(Alignment.End)) { Text("Close", color = ink) }
            AnimatedContent(
                at.coerceIn(scenes.indices),
                Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val way = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(spring(0.7f, 420f)) { it / 3 * way } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 4 * way } + fadeOut(tween(90)))
                },
                label = "scene",
            ) { index ->
                SceneView(
                    scenes[index.coerceIn(scenes.indices)], recap, photos, story, calm, skin,
                    onTalk = { talk(0.4f) },
                    onShare = ::share,
                    onDownload = {
                        story = story.copy(step = Step.Downloading)
                        scope.launch { story = StoryWriter.download(recap) }
                    },
                )
            }
            Face(
                if (scene.color == null) recap.topMood.toFloat() else null,
                face,
                { press.value },
                if (scene.color == null) skin else Skin.Day,
                Modifier.fillMaxWidth().padding(vertical = 14.dp).height(if (scene.show == Show.Nothing) 150.dp else 112.dp),
            )
        }
    }
    notice?.let { Notice(it) { notice = null } }
}

@Composable
private fun SceneView(
    scene: Scene,
    recap: Recap,
    photos: List<Pair<LocalDate, DayPhoto>>,
    story: Story,
    calm: Boolean,
    skin: Skin,
    onTalk: () -> Unit,
    onShare: () -> Unit,
    onDownload: () -> Unit,
) {
    val color = if (scene.color == null) Color(skin.text) else Color(INK)
    var said by rememberSaveable(scene.title) { mutableIntStateOf(if (calm) 9 else 0) }
    val beats = scene.lines.size + (if (scene.note != null) 1 else 0)
    LaunchedEffect(scene.title) {
        while (said <= beats) {
            delay(if (said == 0) 650 else 1250)
            said++
            if (said <= beats) onTalk()
        }
    }
    val scrolls = scene.show == Show.Nothing || scene.show == Show.Letter
    Column(
        if (scrolls) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxSize(),
        Arrangement.spacedBy(14.dp),
    ) {
        val long = scene.title.length > 34
        Text(
            scene.title,
            style = MaterialTheme.typography.headlineLarge.copy(fontSize = if (long) 34.sp else 42.sp, lineHeight = if (long) 38.sp else 45.sp),
            color = color,
        )
        var beat = 0
        scene.note?.let { date -> Beat(said > beat++) { NoteSlip(date, recap.days.getValue(date)) } }
        scene.lines.forEach { line ->
            val mine = beat++
            Beat(said > mine) { Text(line, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 21.sp, lineHeight = 29.sp), color = color) }
        }
        val rest = if (scrolls) Modifier.fillMaxWidth() else Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)
        when (scene.show) {
            Show.Nothing -> {}
            Show.Board -> BoardReveal(recap, calm, skin, rest)
            Show.Moods -> {
                val counts = Mood.entries.map { mood -> recap.days.values.count { it.mood == mood.ordinal } }
                Towers(counts.map { it.toFloat() }, counts.indices.toList(), counts.map { "$it" }, Skin.Day, rest)
            }
            Show.Weekdays -> Towers(
                recap.weekdays.map { it?.plus(1f) ?: 0f },
                recap.weekdays.map { it?.roundToInt() },
                listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"),
                Skin.Day,
                rest,
            )
            Show.Days -> Run(recap, scene.from ?: recap.days.keys.first(), scene.length, rest)
            Show.OneDay -> {
                val context = LocalContext.current
                val photo by produceState<DayPhoto?>(null, scene.from) { value = scene.from?.let { Photos.on(context, it).firstOrNull() } }
                Box(rest) { photo?.let { Collage(listOf(scene.from!! to it), skin, Modifier.fillMaxSize()) } }
            }
            Show.Photos -> {
                val kept = dayToKeep(recap, photos.map { it.first }.toSet())
                Collage(spread(photos.filter { it.first != kept }, 4), skin, rest)
            }
            Show.Letter -> LetterText(story, calm, rest, onDownload)
            Show.Ending -> Column(rest, Arrangement.spacedBy(16.dp)) {
                Button(onShare, colors = ButtonDefaults.buttonColors(Color(INK), Color.White)) { Text("Share your ${recap.year}") }
                BoardReveal(
                    recap, calm, Skin.Day,
                    Modifier.weight(1f).fillMaxWidth().background(Color(Skin.Day.mat), RoundedCornerShape(24.dp)).padding(14.dp),
                )
            }
        }
    }
}

@Composable
private fun Beat(visible: Boolean, content: @Composable () -> Unit) {
    val shown by animateFloatAsState(if (visible) 1f else 0f, spring(0.6f, 260f), label = "beat")
    Box(
        Modifier.graphicsLayer {
            alpha = shown.coerceIn(0f, 1f)
            translationY = (1f - shown) * 26.dp.toPx()
        },
    ) { content() }
}

@Composable
private fun NoteSlip(date: LocalDate, day: Day) {
    Column(
        Modifier.fillMaxWidth().rotate(-1.4f).background(Color(Skin.Day.blankSide), RoundedCornerShape(22.dp)).padding(bottom = 7.dp)
            .background(Color(Skin.Day.blank), RoundedCornerShape(22.dp)).padding(horizontal = 20.dp, vertical = 16.dp),
        Arrangement.spacedBy(6.dp),
    ) {
        Text(
            "${date.format(monthDay)}, ${Mood.entries[day.mood].word}",
            style = MaterialTheme.typography.labelLarge,
            color = Color(Skin.Day.quiet),
        )
        Text(day.note, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 23.sp, lineHeight = 30.sp), color = Color(INK))
    }
}

@Composable
private fun BoardReveal(recap: Recap, calm: Boolean, skin: Skin, modifier: Modifier) {
    val shown = remember { Animatable(if (calm) 1f else 0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(1800, easing = LinearEasing)) }
    val painter = remember(skin) { TilePainter(skin) }
    val dates = remember(recap) { recap.days.keys.toList() }
    Canvas(modifier) {
        val visible = dates.take((dates.size * shown.value).roundToInt()).associateWith { recap.days.getValue(it) }
        drawIntoCanvas { painter.board(it.nativeCanvas, BoardLayout(size.width, size.height, 3.dp.toPx()), recap.year, visible, null) }
    }
}

@Composable
private fun Towers(values: List<Float>, moods: List<Int?>, labels: List<String>, skin: Skin, modifier: Modifier) {
    val painter = remember(skin) { TilePainter(skin) }
    val grown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grown.animateTo(1f, spring(0.55f, 90f)) }
    Column(modifier) {
        Canvas(Modifier.weight(1f).fillMaxWidth()) {
            val gap = 5.dp.toPx()
            val width = (size.width - gap * (values.size - 1)) / values.size
            val high = 15.dp.toPx()
            val most = ((size.height + gap) / (high + gap)).toInt().coerceIn(1, 14)
            val top = values.max().coerceAtLeast(0.01f)
            values.forEachIndexed { i, value ->
                val tiles = if (value <= 0f) 0 else (value / top * most * grown.value).roundToInt().coerceIn(1, most)
                repeat(tiles) { level ->
                    val y = size.height - high - level * (high + gap)
                    drawIntoCanvas {
                        it.nativeCanvas.apply {
                            painter.tile(this, i * (width + gap) - 1.5f, y - 1.5f, width + 3f, high + 3f, null)
                            painter.tile(this, i * (width + gap), y, width, high, moods[i])
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(5.dp)) {
            labels.forEach {
                Text(it, Modifier.weight(1f), Color(INK), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun Run(recap: Recap, from: LocalDate, length: Int, modifier: Modifier) {
    val painter = remember { TilePainter(Skin.Day) }
    val grown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grown.animateTo(1f, tween(900)) }
    Canvas(modifier) {
        val gap = 6.dp.toPx()
        val columns = 7
        val width = (size.width - gap * (columns - 1)) / columns
        val rows = (length + columns - 1) / columns
        val height = minOf(30.dp.toPx(), (size.height - gap * (rows - 1)) / rows)
        repeat((length * grown.value).roundToInt()) { i ->
            val x = i % columns * (width + gap)
            val y = i / columns * (height + gap)
            drawIntoCanvas {
                painter.tile(it.nativeCanvas, x - 2f, y - 2f, width + 4f, height + 4f, null)
                painter.tile(it.nativeCanvas, x, y, width, height, recap.days[from.plusDays(i.toLong())]?.mood)
            }
        }
    }
}

@Composable
private fun Collage(photos: List<Pair<LocalDate, DayPhoto>>, skin: Skin, modifier: Modifier) {
    Column(modifier, Arrangement.spacedBy(10.dp)) {
        photos.chunked(2).forEach { row ->
            Row(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) {
                row.forEach { (date, photo) ->
                    Box(Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(24.dp)).background(Color(skin.blank))) {
                        rememberPhoto(photo, 900)?.let {
                            Image(it, "Photo from ${date.format(monthDay)}", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                        Text(
                            date.format(monthDay),
                            Modifier.align(Alignment.BottomStart).padding(10.dp)
                                .background(Color(INK), RoundedCornerShape(10.dp)).padding(horizontal = 9.dp, vertical = 2.dp),
                            Color.White,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LetterText(story: Story, calm: Boolean, modifier: Modifier, onDownload: () -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    if (story.step == Step.Writing) {
        Text("Hold on, I'm finding the right words.", modifier, quiet)
        return
    }
    val parts = remember(story.text) { story.text.split(Regex("\\n+")).filter { it.isNotBlank() } }
    var shown by remember(story.text) { mutableIntStateOf(if (calm) parts.size else 0) }
    LaunchedEffect(story.text) {
        while (shown < parts.size) {
            delay(if (shown == 0) 300 else 1100)
            shown++
        }
    }
    Column(modifier.padding(bottom = 12.dp), Arrangement.spacedBy(16.dp)) {
        parts.forEachIndexed { i, part ->
            Beat(shown > i) { Text(part, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp, lineHeight = 29.sp)) }
        }
        val small = MaterialTheme.typography.bodyMedium
        when {
            story.byAi -> Text("Written on your phone by Gemini Nano, from your notes. It can get things wrong.", style = small, color = quiet)
            story.step == Step.NeedsDownload -> {
                Text("Your phone can write a more personal letter from your notes. They stay on your phone, but Google's on-device AI has to download first.", style = small, color = quiet)
                Button(onDownload) { Text("Download and rewrite it") }
            }
            story.step == Step.Downloading -> Text("Your phone is getting its AI ready. This can take a few minutes.", style = small, color = quiet)
        }
    }
}
