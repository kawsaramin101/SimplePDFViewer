package com.kerneltweakers.simplepdfviewer.data.local

import android.content.Context
import android.content.SharedPreferences

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("simple_pdf_prefs", Context.MODE_PRIVATE)

    fun getLastTabIndex(): Int = prefs.getInt(KEY_LAST_TAB, 0)

    fun setLastTabIndex(index: Int) {
        prefs.edit().putInt(KEY_LAST_TAB, index).apply()
    }

    fun getLastActivePdfUri(): String? = prefs.getString(KEY_LAST_ACTIVE_PDF_URI, null)

    fun setLastActivePdfUri(uri: String?) {
        prefs.edit().apply {
            if (uri == null) remove(KEY_LAST_ACTIVE_PDF_URI) else putString(KEY_LAST_ACTIVE_PDF_URI, uri)
        }.apply()
    }

    fun isNightMode(): Boolean = prefs.getBoolean(KEY_NIGHT_MODE, false)

    fun setNightMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NIGHT_MODE, enabled).apply()
    }

    companion object {
        private const val KEY_LAST_TAB = "last_tab_index"
        private const val KEY_LAST_ACTIVE_PDF_URI = "last_active_pdf_uri"
        private const val KEY_NIGHT_MODE = "reader_night_mode"
    }
}
