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

    // Whether page turns by tap or volume button slide (true) or jump (false).
    var animate by mutableStateOf(true)
        private set
    // How much of each side of the screen counts as a tap area, in percent.
    var tapWidth by mutableStateOf(30)
        private set
    // Reader brightness from 0.05 to 1, or -1 to follow the system.
    var brightness by mutableStateOf(-1f)
        private set
    var lockRotation by mutableStateOf(false)
        private set
    // True keeps the book's own layout (best for vertical Japanese); false lets the spacing sliders apply.
    var bookStyles by mutableStateOf(true)
        private set

    // Vertical text scrolls sideways. When true, it settles on whole pages after a swipe.
    var snapPages by mutableStateOf(true)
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
        animate = saved.getBoolean("animate", true)
        tapWidth = saved.getInt("tap_width", 30)
        brightness = saved.getFloat("brightness", -1f)
        lockRotation = saved.getBoolean("lock_rotation", false)
        bookStyles = saved.getBoolean("book_styles", true)
        snapPages = saved.getBoolean("snap_pages", true)
    }

    fun chooseTapZones(value: Boolean) { tapZones = value; preferences?.edit()?.putBoolean("tap_zones", value)?.apply() }
    fun chooseReverseTaps(value: Boolean) { reverseTaps = value; preferences?.edit()?.putBoolean("reverse_taps", value)?.apply() }
    fun chooseVolumeKeys(value: Boolean) { volumeKeys = value; preferences?.edit()?.putBoolean("volume_keys", value)?.apply() }
    fun chooseAnimate(value: Boolean) { animate = value; preferences?.edit()?.putBoolean("animate", value)?.apply() }
    fun chooseTapWidth(value: Int) { tapWidth = value; preferences?.edit()?.putInt("tap_width", value)?.apply() }
    fun chooseBrightness(value: Float) { brightness = value; preferences?.edit()?.putFloat("brightness", value)?.apply() }
    fun chooseLockRotation(value: Boolean) { lockRotation = value; preferences?.edit()?.putBoolean("lock_rotation", value)?.apply() }
    fun chooseSnapPages(value: Boolean) { snapPages = value; preferences?.edit()?.putBoolean("snap_pages", value)?.apply() }
    fun chooseBookStyles(value: Boolean) { bookStyles = value; preferences?.edit()?.putBoolean("book_styles", value)?.apply() }

    fun chooseMangaMode(value: String) { mangaMode = value; preferences?.edit()?.putString("manga_mode", value)?.apply() }

    // Which side of the screen a tap is on: -1 for the left third, 1 for the right third, 0 otherwise.
    fun tapSide(x: Float, width: Float): Int = when {
        width <= 0f -> 0
        x < width * tapWidth / 100f -> -1
        x > width * (100 - tapWidth) / 100f -> 1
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

// While a reader is open, applies the reader's brightness and rotation lock, then puts both back.
@Composable
fun ApplyReaderScreenSettings() {
    val context = androidx.compose.ui.platform.LocalContext.current
    DisposableEffect(PageTurn.brightness, PageTurn.lockRotation) {
        val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
            .filterIsInstance<android.app.Activity>().firstOrNull()
        activity?.window?.let { window ->
            val attributes = window.attributes
            attributes.screenBrightness = if (PageTurn.brightness < 0f) android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else PageTurn.brightness
            window.attributes = attributes
        }
        activity?.requestedOrientation = if (PageTurn.lockRotation) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LOCKED
            else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDispose {
            activity?.window?.let { window ->
                val attributes = window.attributes
                attributes.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = attributes
            }
            activity?.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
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
        title = { Text("Page turning and screen") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SwitchRow("Tap the screen edges", "Books and PDFs. Tap the left or right side to turn the page.", PageTurn.tapZones) { PageTurn.chooseTapZones(it) }
                SwitchRow("Swap the tap sides", "Left goes forward and right goes back.", PageTurn.reverseTaps) { PageTurn.chooseReverseTaps(it) }
                SwitchRow("Volume buttons", "Volume down is the next page, volume up is the previous page.", PageTurn.volumeKeys) { PageTurn.chooseVolumeKeys(it) }
                SwitchRow("Animate page turns", "Slide when turning by tap or volume button. Swiping always follows your finger.", PageTurn.animate) { PageTurn.chooseAnimate(it) }
                SwitchRow("Snap vertical text to pages", "After a swipe, vertical Japanese text settles on a whole page.", PageTurn.snapPages) { PageTurn.chooseSnapPages(it) }
                Text("Size of the tap areas", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("Narrow" to 20, "Normal" to 30, "Wide" to 40).forEach { (label, percent) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = PageTurn.tapWidth == percent, onClick = { PageTurn.chooseTapWidth(percent) })
                            Text(label)
                        }
                    }
                }
                Text("Screen while reading", style = MaterialTheme.typography.titleSmall)
                SwitchRow("Use system brightness", "Turn off to set the brightness just for reading.", PageTurn.brightness < 0f) {
                    PageTurn.chooseBrightness(if (it) -1f else 0.6f)
                }
                if (PageTurn.brightness >= 0f) {
                    androidx.compose.material3.Slider(
                        value = PageTurn.brightness,
                        onValueChange = { PageTurn.chooseBrightness(it) },
                        valueRange = 0.05f..1f
                    )
                }
                SwitchRow("Lock rotation", "Keep the screen in its current orientation while reading.", PageTurn.lockRotation) { PageTurn.chooseLockRotation(it) }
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
