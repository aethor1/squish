package com.aethor1.squish

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
fun rememberPhoto(photo: DayPhoto, size: Int): ImageBitmap? {
    val context = LocalContext.current
    return produceState<ImageBitmap?>(null, photo, size) {
        value = Photos.bitmap(context, photo, size)?.asImageBitmap()
    }.value
}

@Composable
fun PhotoTile(photos: List<DayPhoto>, skin: Skin, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    val label = when (photos.size) {
        0 -> "Attach photos from this day"
        1 -> "1 photo from this day"
        else -> "${photos.size} photos from this day"
    }
    Box(modifier.size(58.dp).clip(shape).clickable(onClick = onClick).semantics { contentDescription = label }) {
        Box(Modifier.size(58.dp).background(Color(skin.blankSide), shape))
        Box(Modifier.size(58.dp, 51.dp).clip(shape).background(Color(skin.blank)), Alignment.Center) {
            val picture = photos.lastOrNull()?.let { rememberPhoto(it, 256) }
            if (picture != null) {
                Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Canvas(Modifier.size(20.dp)) {
                    val thick = 3.2.dp.toPx()
                    drawLine(Color(skin.quiet), Offset(center.x, 0f), Offset(center.x, size.height), thick, StrokeCap.Round)
                    drawLine(Color(skin.quiet), Offset(0f, center.y), Offset(size.width, center.y), thick, StrokeCap.Round)
                }
            }
        }
        if (photos.size > 1) {
            Text(
                "${photos.size}",
                Modifier
                    .align(Alignment.BottomEnd)
                    .offset((-4).dp, (-10).dp)
                    .background(Color(skin.mat), CircleShape)
                    .padding(horizontal = 7.dp),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoSheet(date: LocalDate, photos: List<DayPhoto>, skin: Skin, onChanged: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var access by remember { mutableStateOf(Photos.access(context)) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf<Int?>(null) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        access = Photos.access(context)
        if (access == PhotoAccess.None) notice = "Allow photos for Squish in Android settings to see what you took each day. You can still attach photos without it."
        onChanged()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true
            val missed = uris.size - Photos.attach(context, date, uris)
            busy = false
            if (missed > 0) {
                val count = if (missed == 1) "1 photo" else "$missed photos"
                notice = "$count didn't attach. Photos backed up to Google Photos need an internet connection to download."
            }
            onChanged()
        }
    }

    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(true), containerColor = Color(skin.mat)) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 20.dp), Arrangement.spacedBy(14.dp)) {
            Text(date.format(longDate), style = MaterialTheme.typography.headlineSmall)
            Text(
                "Attach photos from this day, even ones that are only in Google Photos. They stay on your phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(skin.quiet),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(
                    { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !busy,
                ) { Text(if (busy) "Attaching" else "Attach photos") }
                if (access != PhotoAccess.All) {
                    OutlinedButton({ permission.launch(Photos.permissions) }) {
                        Text(if (access == PhotoAccess.None) "Show photos I took" else "Allow more photos")
                    }
                }
            }
            if (photos.isEmpty() && !busy) {
                Text(if (access == PhotoAccess.All) "No photos from this day on your phone." else "Nothing here yet.")
            }
            LazyVerticalGrid(
                GridCells.Fixed(3),
                Modifier.heightIn(max = 420.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(photos, key = { _, photo -> photo.uri.toString() }) { i, photo ->
                    Box(
                        Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(skin.blank))
                            .clickable { open = i }
                            .semantics { contentDescription = "Photo ${i + 1} of ${photos.size}" },
                    ) {
                        rememberPhoto(photo, 384)?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    }
                }
            }
        }
    }

    open?.let { first ->
        if (photos.isEmpty()) {
            open = null
        } else {
            PhotoViewer(photos, first, { open = null }) { photo ->
                scope.launch {
                    Photos.remove(photo)
                    onChanged()
                }
            }
        }
    }
    notice?.let { Notice(it) { notice = null } }
}

@Composable
private fun PhotoViewer(photos: List<DayPhoto>, first: Int, onClose: () -> Unit, onRemove: (DayPhoto) -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val pager = rememberPagerState(first.coerceIn(photos.indices)) { photos.size }
        val current = photos.getOrNull(pager.currentPage)
        var sure by remember(current) { mutableStateOf(false) }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), key = { photos.getOrNull(it)?.uri?.toString() ?: it }) { page ->
                val photo = photos.getOrNull(page) ?: return@HorizontalPager
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    val picture = rememberPhoto(photo, 2048)
                    if (picture == null) {
                        CircularProgressIndicator(color = Color.White)
                    } else {
                        Image(picture, "Photo ${page + 1} of ${photos.size}", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically,
            ) {
                TextButton(onClose) { Text("Close", color = Color.White) }
                Text("${pager.currentPage + 1} of ${photos.size}", Modifier.padding(end = 16.dp), color = Color.White)
            }
            if (current?.attached != null) {
                TextButton(
                    { if (sure) onRemove(current) else sure = true },
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp),
                ) { Text(if (sure) "Tap again to remove it from Squish" else "Remove", color = Color.White) }
            }
        }
    }
}
