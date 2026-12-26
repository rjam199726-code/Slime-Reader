package com.slime.reader

import android.content.Context

class ReaderSettings(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("slime_reader_settings", Context.MODE_PRIVATE)

    var darkTheme: Boolean
        get() = preferences.getBoolean("dark_theme", false)
        set(value) { preferences.edit().putBoolean("dark_theme", value).apply() }

    var themeColor: String
        get() = preferences.getString("theme_color", "rose") ?: "rose"
        set(value) { preferences.edit().putString("theme_color", value).apply() }

    var gridLayout: Boolean
        get() = preferences.getBoolean("grid_layout", true)
        set(value) { preferences.edit().putBoolean("grid_layout", value).apply() }

    // shelfId null means "All books". Each shelf keeps its own sort choice and manual order.
    fun getSortOrder(shelfId: Long?): String =
        preferences.getString(if (shelfId == null) "sort_order" else "sort_order_$shelfId", null) ?: "Recently added"

    fun setSortOrder(shelfId: Long?, value: String) {
        preferences.edit().putString(if (shelfId == null) "sort_order" else "sort_order_$shelfId", value).apply()
    }

    var homeIconsOnly: Boolean
        get() = preferences.getBoolean("home_icons_only", false)
        set(value) { preferences.edit().putBoolean("home_icons_only", value).apply() }

    fun getStatusFilter(shelfId: Long?): String =
        preferences.getString("status_filter_${shelfId ?: "all"}", null) ?: "All statuses"

    fun setStatusFilter(shelfId: Long?, value: String) {
        preferences.edit().putString("status_filter_${shelfId ?: "all"}", value).apply()
    }

    fun getShelfOrder(shelfId: Long): List<Long>? =
        preferences.getString("shelf_order_$shelfId", null)?.split(",")?.mapNotNull { it.toLongOrNull() }

    fun setShelfOrder(shelfId: Long, bookIds: List<Long>) {
        preferences.edit().putString("shelf_order_$shelfId", bookIds.joinToString(",")).apply()
    }

    var txtFontSize: Int
        get() = preferences.getInt("txt_font_size", 18).coerceIn(12, 32)
        set(value) { preferences.edit().putInt("txt_font_size", value.coerceIn(12, 32)).apply() }

    var txtFontFamily: String
        get() = preferences.getString("txt_font_family", "serif") ?: "serif"
        set(value) { preferences.edit().putString("txt_font_family", value).apply() }

    var txtCanvas: String
        get() = preferences.getString("txt_canvas", "paper") ?: "paper"
        set(value) { preferences.edit().putString("txt_canvas", value).apply() }

    var txtLineSpacing: Int
        get() = preferences.getInt("txt_line_spacing", 165).coerceIn(130, 220)
        set(value) { preferences.edit().putInt("txt_line_spacing", value.coerceIn(130, 220)).apply() }

    var txtAlignment: String
        get() = preferences.getString("txt_alignment", "start") ?: "start"
        set(value) { preferences.edit().putString("txt_alignment", value).apply() }
    var epubFontSize: Float
        get() = preferences.getFloat("epub_font_size", 1.0f).coerceIn(0.7f, 1.8f)
        set(value) { preferences.edit().putFloat("epub_font_size", value.coerceIn(0.7f, 1.8f)).apply() }

    var epubFontFamily: String
        get() = preferences.getString("epub_font_family", "serif") ?: "serif"
        set(value) { preferences.edit().putString("epub_font_family", value).apply() }

    var epubTheme: String
        get() = preferences.getString("epub_theme", "light") ?: "light"
        set(value) { preferences.edit().putString("epub_theme", value).apply() }

    var epubLineHeight: Float
        get() = preferences.getFloat("epub_line_height", 1.4f).coerceIn(1.0f, 2.2f)
        set(value) { preferences.edit().putFloat("epub_line_height", value.coerceIn(1.0f, 2.2f)).apply() }

    var epubMargins: Float
        get() = preferences.getFloat("epub_margins", 1.0f).coerceIn(0.5f, 2.0f)
        set(value) { preferences.edit().putFloat("epub_margins", value.coerceIn(0.5f, 2.0f)).apply() }

    var epubAlignment: String
        get() = preferences.getString("epub_alignment", "start") ?: "start"
        set(value) { preferences.edit().putString("epub_alignment", value).apply() }

    // "pages" turns the book page by page; "scroll" shows each chapter as one continuous strip.
    var epubPageLayout: String
        get() = preferences.getString("epub_page_layout", "pages") ?: "pages"
        set(value) { preferences.edit().putString("epub_page_layout", value).apply() }

    var epubVerticalText: String
        get() = preferences.getString("epub_vertical_text", "auto") ?: "auto"
        set(value) { preferences.edit().putString("epub_vertical_text", value).apply() }

}
