package com.slime.reader

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

// Names must match the activity-alias entries in AndroidManifest.xml.
private const val OPEN_BOOK = "IconOpenBook"
private const val SMALL_BOOK = "IconSmallBook"

private fun alias(context: Context, name: String) =
    ComponentName(context.packageName, "com.slime.reader.$name")

private fun selectIcon(context: Context, chosen: String) {
    // Enable the new launcher entry first so there is never a moment with none.
    val other = if (chosen == OPEN_BOOK) SMALL_BOOK else OPEN_BOOK
    listOf(
        chosen to PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
        other to PackageManager.COMPONENT_ENABLED_STATE_DISABLED
    ).forEach { (name, state) ->
        context.packageManager.setComponentEnabledSetting(
            alias(context, name), state, PackageManager.DONT_KILL_APP
        )
    }
}

@Composable
fun AppIconDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var selected by remember {
        val state = context.packageManager.getComponentEnabledSetting(alias(context, SMALL_BOOK))
        mutableStateOf(if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) SMALL_BOOK else OPEN_BOOK)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("App icon") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                listOf(
                    Triple(OPEN_BOOK, R.drawable.ic_slime_reader_foreground, "Half-moon glasses"),
                    Triple(SMALL_BOOK, R.drawable.ic_slime_reader_alt_foreground, "Round glasses")
                ).forEach { (name, drawable, label) ->
                    val shape = RoundedCornerShape(22.dp)
                    Image(
                        painterResource(drawable), label,
                        Modifier.size(104.dp).clip(shape).background(Color(0xFF2A1220))
                            .border(
                                if (selected == name) 4.dp else 0.dp,
                                if (selected == name) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape
                            )
                            .clickable { selectIcon(context, name); selected = name }
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}
