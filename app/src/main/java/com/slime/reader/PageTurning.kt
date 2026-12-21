package com.slime.reader

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// Page-turning choices shared by every reader. Changes apply immediately and are remembered.
object PageTurn {
    private var preferences: android.content.SharedPreferences? = null

    var tapZones by mutableStateOf(false)
        private set
    var reverseTaps by mutableStateOf(false)
        private set
    var volumeKeys by mutableStateOf(false)
        private set
    // "scroll" (long strip), "ltr" (page by page, left to right) or "rtl" (page by page, right to left)
    var mangaMode by mutableStateOf("scroll")
        private set

    // The open reader sets this so the volume buttons can turn its pages. True means forward.
    var keyHandler: ((Boolean) -> Unit)? = null

    fun init(context: Context) {
        val saved = context.getSharedPreferences("page_turning", Context.MODE_PRIVATE)
        preferences = saved
        tapZones = saved.getBoolean("tap_zones", false)
        reverseTaps = saved.getBoolean("reverse_taps", false)
        volumeKeys = saved.getBoolean("volume_keys", false)
        mangaMode = saved.getString("manga_mode", "scroll") ?: "scroll"
    }

    fun chooseTapZones(value: Boolean) { tapZones = value; preferences?.edit()?.putBoolean("tap_zones", value)?.apply() }
    fun chooseReverseTaps(value: Boolean) { reverseTaps = value; preferences?.edit()?.putBoolean("reverse_taps", value)?.apply() }
    fun chooseVolumeKeys(value: Boolean) { volumeKeys = value; preferences?.edit()?.putBoolean("volume_keys", value)?.apply() }
    fun chooseMangaMode(value: String) { mangaMode = value; preferences?.edit()?.putString("manga_mode", value)?.apply() }

    // Which side of the screen a tap is on: -1 for the left third, 1 for the right third, 0 otherwise.
    fun tapSide(x: Float, width: Float): Int = when {
        width <= 0f -> 0
        x < width * 0.3f -> -1
        x > width * 0.7f -> 1
        else -> 0
    }
}

// While this is on screen, the volume buttons turn pages (if the option is on).
@Composable
fun VolumeKeyPaging(turn: (forward: Boolean) -> Unit) {
    val latest = rememberUpdatedState(turn)
    DisposableEffect(Unit) {
        PageTurn.keyHandler = { forward -> latest.value(forward) }
        onDispose { PageTurn.keyHandler = null }
    }
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onSelect)
        Text(label, Modifier.padding(end = 8.dp))
    }
}

@Composable
private fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun PageTurnDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Page turning") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SwitchRow("Tap the screen edges", "Books and PDFs. Tap the left or right side to turn the page.", PageTurn.tapZones) { PageTurn.chooseTapZones(it) }
                SwitchRow("Swap the tap sides", "Left goes forward and right goes back.", PageTurn.reverseTaps) { PageTurn.chooseReverseTaps(it) }
                SwitchRow("Volume buttons", "Volume down is the next page, volume up is the previous page.", PageTurn.volumeKeys) { PageTurn.chooseVolumeKeys(it) }
                Text("Manga reading style", style = MaterialTheme.typography.titleSmall)
                ChoiceRow("Scroll down (long strip)", PageTurn.mangaMode == "scroll") { PageTurn.chooseMangaMode("scroll") }
                ChoiceRow("Page by page, left to right", PageTurn.mangaMode == "ltr") { PageTurn.chooseMangaMode("ltr") }
                ChoiceRow("Page by page, right to left", PageTurn.mangaMode == "rtl") { PageTurn.chooseMangaMode("rtl") }
                Text(
                    "In page-by-page manga, tap the left or right side or swipe to turn the page.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}
