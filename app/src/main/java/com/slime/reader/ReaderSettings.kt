package com.slime.reader

import android.content.Context

class ReaderSettings(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("slime_reader_settings", Context.MODE_PRIVATE)

    var darkTheme: Boolean
        get() = preferences.getBoolean("dark_theme", false)
        set(value) { preferences.edit().putBoolean("dark_theme", value).apply() }

    var gridLayout: Boolean
        get() = preferences.getBoolean("grid_layout", true)
        set(value) { preferences.edit().putBoolean("grid_layout", value).apply() }

    var txtFontSize: Int
        get() = preferences.getInt("txt_font_size", 18).coerceIn(12, 32)
        set(value) { preferences.edit().putInt("txt_font_size", value.coerceIn(12, 32)).apply() }
}
