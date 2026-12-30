package com.aethor1.squish

import android.Manifest
import android.app.TimePickerDialog
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val NOTIFICATIONS_OFF = "Allow notifications for Squish in Android settings to get reminders."
private const val PHOTOS_OFF = "Allow photos for Squish in Android settings to attach them automatically."
private const val BACKUP_LIMIT = 8 * 1024 * 1024

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Menu(
    store: DayStore,
    skin: Skin,
    year: Int,
    today: LocalDate,
    onPlay: () -> Unit,
    onRecap: () -> Unit,
    onLoaded: () -> Unit,
    onPhotos: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current by store.days.collectAsStateWithLifecycle()
    var reminder by remember { mutableStateOf(Reminder.time(context).takeIf { Reminder.canNotify(context) }) }
    var notice by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf<Map<LocalDate, Day>?>(null) }

    fun remind(time: LocalTime?) {
        Reminder.set(context, time)
        reminder = time
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) remind(LocalTime.of(21, 0)) else notice = NOTIFICATIONS_OFF
    }
    var automatic by remember { mutableStateOf(Photos.automatic(context) && Photos.access(context) != PhotoAccess.None) }

    fun attachAutomatically(on: Boolean) {
        Photos.setAutomatic(context, on)
        automatic = on
        onPhotos()
    }

    val photoPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (Photos.access(context) == PhotoAccess.None) notice = PHOTOS_OFF else attachAutomatically(true)
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            notice = withContext(Dispatchers.IO) {
                try {
                    val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
                    out.use { it.write(encodeDays(store.days.value).encodeToByteArray()) }
                    "Backup saved. It includes your notes but not photos, so keep it somewhere private."
                } catch (error: Exception) {
                    "The backup didn't save. Try a different folder."
                }
            }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val days = withContext(Dispatchers.IO) {
                try {
                    val input = context.contentResolver.openInputStream(uri) ?: throw IOException()
                    val bytes = input.use { stream ->
                        val buffer = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(64 * 1024)
                        while (true) {
                            val count = stream.read(chunk)
                            if (count < 0) break
                            buffer.write(chunk, 0, count)
                            require(buffer.size() <= BACKUP_LIMIT)
                        }
                        buffer.toByteArray()
                    }
                    decodeDays(bytes.decodeToString()).filterKeys { it in FIRST_DAY..today }
                } catch (error: Exception) {
                    null
                }
            }
            when {
                days == null -> notice = "That file isn't a Squish backup."
                days.isEmpty() -> notice = "That backup has no colored days in it."
                else -> loaded = days
            }
        }
    }

    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(true), containerColor = Color(skin.mat)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
            Item("See your $year recap") {
                onClose()
                onRecap()
            }
            Item("Play $year") {
                onClose()
                onPlay()
            }
            Item("Share $year as a picture") {
                scope.launch {
                    try {
                        val intent = withContext(Dispatchers.IO) {
                            sharePicture(context, drawPicture(context, skin, year, store.days.value), year)
                        }
                        context.startActivity(intent)
                        onClose()
                    } catch (error: IOException) {
                        notice = "The picture didn't save. Free up some storage and try again."
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Nightly reminder", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                reminder?.let { time ->
                    val clock = DateFormat.is24HourFormat(context)
                    val pattern = DateTimeFormatter.ofPattern(if (clock) "HH:mm" else "h:mm a", Locale.ENGLISH)
                    TextButton({
                        TimePickerDialog(
                            context,
                            { _, hour, minute -> remind(LocalTime.of(hour, minute)) },
                            time.hour,
                            time.minute,
                            clock,
                        ).show()
                    }) { Text(time.format(pattern)) }
                }
                Switch(
                    checked = reminder != null,
                    onCheckedChange = { on ->
                        when {
                            !on -> remind(null)
                            Reminder.canNotify(context) -> remind(LocalTime.of(21, 0))
                            Build.VERSION.SDK_INT >= 33 -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else -> notice = NOTIFICATIONS_OFF
                        }
                    },
                    modifier = Modifier.semantics { contentDescription = "Nightly reminder" },
                )
            }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Attach photos automatically", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = automatic,
                    onCheckedChange = { on ->
                        if (on && Photos.access(context) == PhotoAccess.None) photoPermission.launch(Photos.permissions) else attachAutomatically(on)
                    },
                    modifier = Modifier.semantics { contentDescription = "Attach photos automatically" },
                )
            }
            Item("Save a backup") { save.launch("squish-backup-$today.json") }
            Item("Load a backup") { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
        }
    }

    loaded?.let { days ->
        val clashes = days.count { (date, day) -> current[date].let { it != null && it != day } }
        val count = if (days.size == 1) "1 day" else "${days.size} days"
        AlertDialog(
            onDismissRequest = { loaded = null },
            title = { Text("Load $count?") },
            text = {
                Text(
                    if (clashes == 0) "Nothing already on your board will change."
                    else "This replaces ${if (clashes == 1) "1 day" else "$clashes days"} already on your board.",
                )
            },
            confirmButton = {
                TextButton({
                    store.merge(days)
                    loaded = null
                    onLoaded()
                    onClose()
                }) { Text("Load") }
            },
            dismissButton = { TextButton({ loaded = null }) { Text("Cancel") } },
        )
    }
    notice?.let { Notice(it) { notice = null } }
}

@Composable
private fun Item(label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 60.dp).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { Text(label, style = MaterialTheme.typography.bodyLarge) }
}

@Composable
fun Notice(message: String, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        text = { Text(message, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { TextButton(onClose) { Text("OK") } },
    )
}
