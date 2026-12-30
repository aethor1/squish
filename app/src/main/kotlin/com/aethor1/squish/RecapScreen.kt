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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class Page(
    val mood: Int?,
    val title: String,
    val text: String,
    val scrolls: Boolean = false,
    val content: @Composable (Modifier) -> Unit,
)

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
    var story by remember { mutableStateOf<Story>(Story.Writing) }
    val photos by produceState(emptyList<Pair<LocalDate, DayPhoto>>(), recap) { value = bestPhotos(context, recap) }
    val press = remember { Animatable(0f) }
    LaunchedEffect(recap) { story = StoryWriter.write(recap) }

    val pages = remember(recap, photos, story, skin) {
        buildList {
            add(Page(null, "Your ${recap.year}", "${recap.days.size} days squished") { BoardReveal(recap, calm, skin, it) })
            add(
                Page(recap.topMood, "Mostly ${Mood.entries[recap.topMood].word}", "${recap.topMoodDays} of your ${recap.days.size} days") {
                    val counts = Mood.entries.map { mood -> recap.days.values.count { day -> day.mood == mood.ordinal } }
                    Towers(counts.map { count -> count.toFloat() }, counts.indices.toList(), counts.map { count -> "$count" }, skin, it)
                },
            )
            recap.streak?.let { streak ->
                add(
                    Page(6, "${streak.length} good days in a row", "${streak.from.format(monthDay)} to ${streak.to.format(monthDay)}") {
                        Run(recap, streak, skin, it)
                    },
                )
            }
            if (recap.bestMonth != null && recap.toughMonth != null) {
                fun name(month: java.time.Month) = month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                add(
                    Page(4, "${name(recap.bestMonth)} was your best month", "${name(recap.toughMonth)} was the toughest") {
                        Towers(
                            recap.months.map { month -> month?.plus(1f) ?: 0f },
                            recap.months.map { month -> month?.roundToInt() },
                            "JFMAMJJASOND".map { letter -> "$letter" },
                            skin,
                            it,
                        )
                    },
                )
            }
            recap.bestWeekday?.let { weekday ->
                val name = weekday.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                add(Page(5, "${name}s treated you best", "Your happiest day of the week") {})
            }
            recap.comeback?.let { back ->
                add(Page(2, "You came back", "A rough patch started ${back.from.format(monthDay)}. By ${back.to.format(monthDay)}, good weeks were back.") {})
            }
            if (photos.isNotEmpty()) add(Page(3, "Some of your best days", "In photos") { Collage(photos, skin, it) })
            add(
                Page(null, "Your year in short", "", true) {
                    StoryText(story, it) {
                        story = Story.Downloading
                        scope.launch { story = StoryWriter.download(recap) }
                    }
                },
            )
            add(
                Page(recap.topMood, recap.title, recapLines(recap).joinToString("\n")) {
                    Box(it, Alignment.TopStart) {
                        Button(
                            {
                                scope.launch {
                                    try {
                                        val intent = withContext(Dispatchers.IO) {
                                            sharePicture(context, drawRecap(context, skin, recap, recapLines(recap)), recap.year)
                                        }
                                        context.startActivity(intent)
                                    } catch (error: IOException) {
                                        notice = "The picture didn't save. Free up some storage and try again."
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(Color(INK), Color.White),
                        ) { Text("Share your ${recap.year}") }
                    }
                },
            )
        }
    }
    val page = pages[at.coerceIn(pages.indices)]
    val back by animateColorAsState(page.mood?.let { Color(skin.face(it.toFloat())) } ?: Color(skin.mat), tween(260), label = "back")
    val ink = if (page.mood == null) Color(skin.text) else Color(INK)
    val hostMood by animateFloatAsState((page.mood ?: recap.topMood).toFloat(), spring(0.6f, 300f), label = "host")

    fun go(step: Int) {
        val next = at + step
        if (next < 0) return
        if (next > pages.lastIndex) {
            onClose()
            return
        }
        at = next
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        if (!calm) scope.launch {
            press.snapTo(1f)
            press.animateTo(0f, spring(0.24f, 340f))
        }
    }

    BackHandler { if (at > 0) go(-1) else onClose() }

    Box(
        Modifier
            .fillMaxSize()
            .background(back)
            .pointerInput(pages.size) { detectTapGestures { go(if (it.x < size.width * 0.3f) -1 else 1) } }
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
                pages.forEachIndexed { i, _ ->
                    Box(
                        Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp))
                            .background(ink.copy(alpha = if (i <= at) 1f else 0.25f)),
                    )
                }
            }
            TextButton(onClose, Modifier.align(Alignment.End)) { Text("Close", color = ink) }
            AnimatedContent(
                at.coerceIn(pages.indices),
                Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val way = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(spring(0.7f, 420f)) { it / 3 * way } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 4 * way } + fadeOut(tween(90)))
                },
                label = "page",
            ) { index ->
                val shown = pages[index.coerceIn(pages.indices)]
                val color = if (shown.mood == null) Color(skin.text) else Color(INK)
                Column(if (shown.scrolls) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier.fillMaxSize()) {
                    Text(shown.title, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 42.sp, lineHeight = 44.sp), color = color)
                    Spacer(Modifier.height(10.dp))
                    if (shown.text.isNotEmpty()) Text(shown.text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp, lineHeight = 27.sp), color = color)
                    Spacer(Modifier.height(22.dp))
                    shown.content(if (shown.scrolls) Modifier.fillMaxWidth() else Modifier.weight(1f).fillMaxWidth())
                }
            }
            Face(hostMood, press.value, skin, Modifier.fillMaxWidth().padding(vertical = 14.dp).height(if (at == 0) 96.dp else 124.dp))
        }
    }
    notice?.let { Notice(it) { notice = null } }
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
private fun Run(recap: Recap, streak: Stretch, skin: Skin, modifier: Modifier) {
    val painter = remember(skin) { TilePainter(skin) }
    val grown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grown.animateTo(1f, tween(900)) }
    Canvas(modifier) {
        val gap = 6.dp.toPx()
        val columns = 7
        val width = (size.width - gap * (columns - 1)) / columns
        val rows = (streak.length + columns - 1) / columns
        val height = minOf(30.dp.toPx(), (size.height - gap * (rows - 1)) / rows)
        repeat((streak.length * grown.value).roundToInt()) { i ->
            val x = i % columns * (width + gap)
            val y = i / columns * (height + gap)
            drawIntoCanvas {
                painter.tile(it.nativeCanvas, x - 2f, y - 2f, width + 4f, height + 4f, null)
                painter.tile(it.nativeCanvas, x, y, width, height, recap.days[streak.from.plusDays(i.toLong())]?.mood)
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
private fun StoryText(story: Story, modifier: Modifier, onDownload: () -> Unit) {
    val small = MaterialTheme.typography.bodyMedium
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier, Arrangement.spacedBy(16.dp)) {
        when (story) {
            Story.Writing -> Text("Reading your notes", color = quiet)
            Story.Downloading -> Text("Getting your phone's AI ready. This can take a few minutes, and you can keep going.", color = quiet)
            Story.NeedsDownload -> {
                Text("Your phone can write this page from your notes. Nothing leaves your phone, but it needs to download Google's on-device AI first.")
                Button(onDownload) { Text("Download and write it") }
            }
            is Story.Written -> {
                Text(story.text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 23.sp, lineHeight = 32.sp))
                if (story.byAi) Text("Written on your phone by Gemini Nano. It can get things wrong.", style = small, color = quiet)
            }
        }
    }
}
