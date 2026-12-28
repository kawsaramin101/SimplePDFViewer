package com.kerneltweakers.simplepdfviewer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kerneltweakers.simplepdfviewer.ui.MainViewModel
import com.kerneltweakers.simplepdfviewer.ui.navigation.SimplePdfApp
import com.kerneltweakers.simplepdfviewer.ui.theme.SimplePdfTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val app = application as SimplePdfApplication
        MainViewModel.Factory(app.pdfRepository, app.preferences)
    }

    private var incomingPdfUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            SimplePdfTheme {
                SimplePdfApp(
                    viewModel = viewModel,
                    incomingPdfUri = incomingPdfUri,
                    onIncomingPdfConsumed = { incomingPdfUri = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri ->
                incomingPdfUri = uri
            }
        }
    }
}
