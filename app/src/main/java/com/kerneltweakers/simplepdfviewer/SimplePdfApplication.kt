package com.kerneltweakers.simplepdfviewer

import android.app.Application
import com.kerneltweakers.simplepdfviewer.data.local.AppDatabase
import com.kerneltweakers.simplepdfviewer.data.local.AppPreferences
import com.kerneltweakers.simplepdfviewer.data.repository.PdfRepository

class SimplePdfApplication : Application() {

    val database: AppDatabase by lazy {
        AppDatabase.getInstance(this)
    }

    val preferences: AppPreferences by lazy {
        AppPreferences(this)
    }

    val pdfRepository: PdfRepository by lazy {
        PdfRepository(
            context = this,
            recentPdfDao = database.recentPdfDao(),
        )
    }
}
