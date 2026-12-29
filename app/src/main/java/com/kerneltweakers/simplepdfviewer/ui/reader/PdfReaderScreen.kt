package com.kerneltweakers.simplepdfviewer.ui.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.ColorMatrixColorFilter
import android.graphics.RectF
import android.graphics.RenderEffect
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.OrientationEventListener
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.ScreenLockLandscape
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.pdf.ExperimentalPdfApi
import androidx.pdf.Highlight
import androidx.pdf.PdfDocument
import androidx.pdf.PdfPoint
import androidx.pdf.PdfRect
import androidx.pdf.SandboxedPdfLoader
import androidx.pdf.compose.PdfViewer
import androidx.pdf.compose.rememberPdfViewerState
import com.kerneltweakers.simplepdfviewer.ui.components.EmptyStateView
import com.kerneltweakers.simplepdfviewer.ui.components.ExpressiveLoadingBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val MIN_ZOOM = 0.5f
private const val MAX_ZOOM = 5.0f
private const val ZOOM_STEP = 0.5f

private const val ACTIVE_MATCH_HIGHLIGHT_COLOR = 0x99FF9800.toInt()
private const val OTHER_MATCH_HIGHLIGHT_COLOR = 0x66FFEB3B.toInt()

// Hue-preserving soft dark charcoal matrix:
// Maps white (#FFFFFF) -> #181818, black (#000000) -> #E8E8E8, while keeping hues intact
private val NIGHT_MODE_COLOR_MATRIX = floatArrayOf(
    0.2719f, -0.5438f, -0.5438f, 0f, 232f,
    -0.5438f, 0.2719f, -0.5438f, 0f, 232f,
    -0.5438f, -0.5438f, 0.2719f, 0f, 232f,
    0f, 0f, 0f, 1f, 0f,
)

private data class PdfSearchMatch(
    val pageNum: Int,
    val bounds: List<RectF>,
)

private enum class ReaderRotationMode {
    Auto,
    SmartFlipLandscape,
    SmartFlipPortrait,
    Locked,
}

@OptIn(ExperimentalPdfApi::class)
@Composable
fun PdfReaderScreen(
    uri: Uri,
    title: String,
    initialPage: Int,
    isNightMode: Boolean,
    onToggleNightMode: () -> Unit,
    onProgressChanged: (currentPage: Int, totalPages: Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val coroutineScope = rememberCoroutineScope()
    val pdfLoader = remember(context) { SandboxedPdfLoader(context) }
    val pdfViewerState = rememberPdfViewerState()

    var pdfDocument by remember(uri) { mutableStateOf<PdfDocument?>(null) }
    var loadError by remember(uri) { mutableStateOf<String?>(null) }
    var isLoading by remember(uri) { mutableStateOf(true) }
    var restoredInitialPage by rememberSaveable(uri.toString()) { mutableStateOf(false) }

    var controlsVisible by rememberSaveable { mutableStateOf(true) }
    var showGoToPageDialog by remember { mutableStateOf(false) }
    var trackedZoom by rememberSaveable { mutableFloatStateOf(1.0f) }
    var rotationMode by rememberSaveable { mutableStateOf(ReaderRotationMode.Auto) }

    var isSearchActive by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchMatches by remember { mutableStateOf<List<PdfSearchMatch>>(emptyList()) }
    var activeMatchIndex by remember { mutableIntStateOf(0) }
    var isSearching by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    fun closeSearch() {
        isSearchActive = false
        searchQuery = ""
        searchMatches = emptyList()
        activeMatchIndex = 0
        isSearching = false
        pdfViewerState.setHighlights(emptyList())
        keyboardController?.hide()
    }

    BackHandler(enabled = isSearchActive) {
        closeSearch()
    }

    // Run PDF text search via androidx.pdf PdfDocument.searchDocument
    LaunchedEffect(isSearchActive, searchQuery, pdfDocument) {
        val doc = pdfDocument
        val trimmed = searchQuery.trim()
        if (!isSearchActive || doc == null || trimmed.isEmpty() || doc.pageCount <= 0) {
            searchMatches = emptyList()
            activeMatchIndex = 0
            isSearching = false
            pdfViewerState.setHighlights(emptyList())
            return@LaunchedEffect
        }

        isSearching = true
        delay(220L)
        val matches = withContext(Dispatchers.IO) {
            runCatching {
                val results = doc.searchDocument(trimmed, 0 until doc.pageCount)
                val collected = mutableListOf<PdfSearchMatch>()
                for (i in 0 until results.size()) {
                    val pageNum = results.keyAt(i)
                    val pageBounds = results.valueAt(i).orEmpty()
                    for (match in pageBounds) {
                        collected.add(PdfSearchMatch(pageNum = pageNum, bounds = match.bounds))
                    }
                }
                collected.sortedBy { it.pageNum }
            }.getOrDefault(emptyList())
        }

        searchMatches = matches
        isSearching = false
        if (matches.isNotEmpty()) {
            val currentPage = pdfViewerState.firstVisiblePage
            val firstUpcoming = matches.indexOfFirst { it.pageNum >= currentPage }
            activeMatchIndex = if (firstUpcoming >= 0) firstUpcoming else 0
        } else {
            activeMatchIndex = 0
            pdfViewerState.setHighlights(emptyList())
        }
    }

    // Highlight all matches and scroll directly to the active match
    LaunchedEffect(searchMatches, activeMatchIndex, isSearchActive) {
        if (!isSearchActive || searchMatches.isEmpty()) {
            pdfViewerState.setHighlights(emptyList())
            return@LaunchedEffect
        }
        val clampedIndex = activeMatchIndex.coerceIn(0, searchMatches.lastIndex)
        val highlights = buildList {
            searchMatches.forEachIndexed { idx, match ->
                val color = if (idx == clampedIndex) {
                    ACTIVE_MATCH_HIGHLIGHT_COLOR
                } else {
                    OTHER_MATCH_HIGHLIGHT_COLOR
                }
                match.bounds.forEach { rect ->
                    add(Highlight(PdfRect(match.pageNum, rect), color))
                }
            }
        }
        pdfViewerState.setHighlights(highlights)

        val target = searchMatches[clampedIndex]
        val firstRect = target.bounds.firstOrNull()
        if (firstRect != null) {
            pdfViewerState.scrollToPosition(
                PdfPoint(target.pageNum, firstRect.centerX(), firstRect.centerY())
            )
        } else {
            pdfViewerState.scrollToPage(target.pageNum)
        }
    }

    // Apply requested orientation whenever rotationMode changes
    LaunchedEffect(rotationMode, activity) {
        activity?.requestedOrientation = when (rotationMode) {
            ReaderRotationMode.Auto -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ReaderRotationMode.SmartFlipLandscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            ReaderRotationMode.SmartFlipPortrait -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            ReaderRotationMode.Locked -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
        }
    }

    // While in SmartFlip, release back to system auto-rotate once physical phone matches
    DisposableEffect(rotationMode, context) {
        val isSmartFlip = rotationMode == ReaderRotationMode.SmartFlipLandscape ||
            rotationMode == ReaderRotationMode.SmartFlipPortrait
        if (!isSmartFlip) {
            onDispose { }
        } else {
            val listener = object : OrientationEventListener(context) {
                override fun onOrientationChanged(orientation: Int) {
                    if (orientation == ORIENTATION_UNKNOWN) return
                    val systemAutoRotateOn = Settings.System.getInt(
                        context.contentResolver,
                        Settings.System.ACCELEROMETER_ROTATION,
                        0,
                    ) == 1
                    if (!systemAutoRotateOn) return

                    val deviceIsLandscape = orientation in 60..120 || orientation in 240..300
                    val deviceIsPortrait = orientation <= 30 || orientation >= 330

                    if (rotationMode == ReaderRotationMode.SmartFlipLandscape && deviceIsLandscape) {
                        rotationMode = ReaderRotationMode.Auto
                    } else if (rotationMode == ReaderRotationMode.SmartFlipPortrait && deviceIsPortrait) {
                        rotationMode = ReaderRotationMode.Auto
                    }
                }
            }
            if (listener.canDetectOrientation()) {
                listener.enable()
            }
            onDispose {
                listener.disable()
            }
        }
    }

    // Sync system bars (immersive full-screen) with controlsVisible / search mode
    LaunchedEffect(controlsVisible, isSearchActive, activity, view) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (controlsVisible || isSearchActive) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Restore system bars and orientation when leaving reader
    DisposableEffect(activity, view) {
        onDispose {
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(act.window, view)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Load PDF document asynchronously
    LaunchedEffect(uri) {
        isLoading = true
        loadError = null
        try {
            val loaded = withContext(Dispatchers.IO) {
                pdfLoader.openDocument(uri)
            }
            pdfDocument = loaded
        } catch (t: Throwable) {
            loadError = t.localizedMessage ?: "Unable to open PDF"
            pdfDocument = null
        } finally {
            isLoading = false
        }
    }

    // Close PDF document when leaving
    DisposableEffect(pdfDocument) {
        val doc = pdfDocument
        onDispose {
            runCatching { doc?.close() }
        }
    }

    // Restore last-read page once document is ready
    LaunchedEffect(pdfDocument, restoredInitialPage) {
        val doc = pdfDocument ?: return@LaunchedEffect
        if (!restoredInitialPage && initialPage > 0 && initialPage < doc.pageCount) {
            pdfViewerState.scrollToPage(initialPage)
            restoredInitialPage = true
        }
    }

    // Persist reading progress whenever the visible page changes
    LaunchedEffect(pdfDocument, pdfViewerState) {
        val doc = pdfDocument ?: return@LaunchedEffect
        snapshotFlow { pdfViewerState.firstVisiblePage }
            .distinctUntilChanged()
            .collect { page ->
                if (page >= 0 && doc.pageCount > 0) {
                    onProgressChanged(page, doc.pageCount)
                }
            }
    }

    val totalPages = pdfDocument?.pageCount ?: 0
    val currentPageIndex = pdfViewerState.firstVisiblePage.coerceIn(
        minimumValue = 0,
        maximumValue = (totalPages - 1).coerceAtLeast(0),
    )
    val currentPageNumber = if (totalPages > 0) currentPageIndex + 1 else 0

    if (showGoToPageDialog && totalPages > 0) {
        GoToPageDialog(
            currentPage = currentPageNumber,
            totalPages = totalPages,
            onDismiss = { showGoToPageDialog = false },
            onConfirm = { targetPage ->
                showGoToPageDialog = false
                coroutineScope.launch {
                    pdfViewerState.scrollToPage((targetPage - 1).coerceIn(0, totalPages - 1))
                }
            },
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                if (isNightMode) Color(0xFF121212) else MaterialTheme.colorScheme.surfaceContainerLowest
            ),
    ) {
        when {
            isLoading -> {
                ExpressiveLoadingBox(modifier = Modifier.fillMaxSize())
            }

            loadError != null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    EmptyStateView(
                        icon = Icons.Rounded.ErrorOutline,
                        title = "Couldn't open PDF",
                        actionLabel = "Back",
                        onAction = onBack,
                    )
                }
            }

            pdfDocument != null -> {
                // Observe single taps without consuming scroll/pinch/double-tap gestures
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            val touchSlop = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial,
                                )
                                val downPos = down.position
                                val downTime = down.uptimeMillis
                                var isTap = true

                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount > 1) {
                                        isTap = false
                                    }
                                    if (event.changes.any { (it.position - downPos).getDistance() > touchSlop }) {
                                        isTap = false
                                    }
                                    if (pressedCount == 0) {
                                        val upTime = event.changes.firstOrNull()?.uptimeMillis ?: downTime
                                        if (isTap && (upTime - downTime) < 280L) {
                                            if (isSearchActive) {
                                                keyboardController?.hide()
                                            } else {
                                                controlsVisible = !controlsVisible
                                            }
                                        }
                                        break
                                    }
                                }
                            }
                        },
                ) {
                    val pdfModifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (!isNightMode) {
                                Modifier
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                val effect = remember {
                                    RenderEffect.createColorFilterEffect(
                                        ColorMatrixColorFilter(NIGHT_MODE_COLOR_MATRIX)
                                    ).asComposeRenderEffect()
                                }
                                Modifier.graphicsLayer {
                                    renderEffect = effect
                                }
                            } else {
                                val nightPaint = remember {
                                    Paint().apply {
                                        colorFilter = ColorFilter.colorMatrix(
                                            ColorMatrix(NIGHT_MODE_COLOR_MATRIX)
                                        )
                                    }
                                }
                                Modifier.drawWithContent {
                                    drawContext.canvas.saveLayer(
                                        Rect(Offset.Zero, size),
                                        nightPaint,
                                    )
                                    drawContent()
                                    drawContext.canvas.restore()
                                }
                            }
                        )

                    PdfViewer(
                        pdfDocument = pdfDocument,
                        state = pdfViewerState,
                        minZoom = MIN_ZOOM,
                        maxZoom = MAX_ZOOM,
                        modifier = pdfModifier,
                    )
                }
            }
        }

        // Top Floating Bar (Normal mode OR full-width Search Bar)
        AnimatedVisibility(
            visible = controlsVisible || isSearchActive,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                tonalElevation = 4.dp,
                shadowElevation = 4.dp,
            ) {
                AnimatedContent(
                    targetState = isSearchActive,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "reader_top_bar",
                ) { searching ->
                    if (searching) {
                        LaunchedEffect(Unit) {
                            searchFocusRequester.requestFocus()
                            keyboardController?.show()
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = { closeSearch() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Close search",
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search in PDF",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(
                                        imeAction = ImeAction.Search,
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onSearch = {
                                            keyboardController?.hide()
                                            if (searchMatches.isNotEmpty()) {
                                                activeMatchIndex = (activeMatchIndex + 1) % searchMatches.size
                                            }
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(searchFocusRequester),
                                )
                            }

                            if (isSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp)
                                        .size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else if (searchQuery.isNotBlank()) {
                                Text(
                                    text = if (searchMatches.isEmpty()) {
                                        "0/0"
                                    } else {
                                        "${activeMatchIndex + 1}/${searchMatches.size}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                )
                            }

                            if (searchMatches.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        keyboardController?.hide()
                                        activeMatchIndex = if (activeMatchIndex <= 0) {
                                            searchMatches.lastIndex
                                        } else {
                                            activeMatchIndex - 1
                                        }
                                    },
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowUp,
                                        contentDescription = "Previous match",
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        keyboardController?.hide()
                                        activeMatchIndex = (activeMatchIndex + 1) % searchMatches.size
                                    },
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Next match",
                                    )
                                }
                            } else if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                )
                            }

                            Text(
                                text = title.removeSuffix(".pdf").removeSuffix(".PDF"),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )

                            if (pdfDocument != null) {
                                IconButton(
                                    onClick = { isSearchActive = true },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = "Search in PDF",
                                    )
                                }
                            }

                            if (totalPages > 0) {
                                Surface(
                                    onClick = { showGoToPageDialog = true },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.padding(end = 6.dp),
                                ) {
                                    Text(
                                        text = "$currentPageNumber / $totalPages",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Floating Controls (hidden during search mode or full-screen mode)
        AnimatedVisibility(
            visible = controlsVisible && !isSearchActive && pdfDocument != null,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = {
                            val nextZoom = (trackedZoom - ZOOM_STEP).coerceIn(MIN_ZOOM, MAX_ZOOM)
                            trackedZoom = nextZoom
                            coroutineScope.launch {
                                pdfViewerState.zoomScroll { zoomTo(nextZoom) }
                            }
                        },
                        enabled = trackedZoom > MIN_ZOOM,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ZoomOut,
                            contentDescription = "Zoom out",
                        )
                    }

                    Surface(
                        onClick = {
                            trackedZoom = 1.0f
                            coroutineScope.launch {
                                pdfViewerState.zoomScroll { zoomTo(1.0f) }
                            }
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = "${(trackedZoom * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }

                    IconButton(
                        onClick = {
                            val nextZoom = (trackedZoom + ZOOM_STEP).coerceIn(MIN_ZOOM, MAX_ZOOM)
                            trackedZoom = nextZoom
                            coroutineScope.launch {
                                pdfViewerState.zoomScroll { zoomTo(nextZoom) }
                            }
                        },
                        enabled = trackedZoom < MAX_ZOOM,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ZoomIn,
                            contentDescription = "Zoom in",
                        )
                    }

                    Spacer(modifier = Modifier.width(2.dp))

                    val isLocked = rotationMode == ReaderRotationMode.Locked
                    val isSmartFlipped = rotationMode == ReaderRotationMode.SmartFlipLandscape ||
                        rotationMode == ReaderRotationMode.SmartFlipPortrait
                    val currentIsLandscape by rememberUpdatedState(isLandscape)
                    val currentIsSmartFlipped by rememberUpdatedState(isSmartFlipped)
                    var pendingRotateTapJob by remember { mutableStateOf<Job?>(null) }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = if (isLocked) "Unlock rotation" else "Rotate screen",
                                onClick = {
                                    if (isLocked) {
                                        pendingRotateTapJob?.cancel()
                                        pendingRotateTapJob = null
                                        rotationMode = ReaderRotationMode.Auto
                                    } else if (pendingRotateTapJob?.isActive == true) {
                                        pendingRotateTapJob?.cancel()
                                        pendingRotateTapJob = null
                                        rotationMode = ReaderRotationMode.Locked
                                    } else {
                                        pendingRotateTapJob = coroutineScope.launch {
                                            delay(380L)
                                            rotationMode = if (currentIsSmartFlipped) {
                                                ReaderRotationMode.Auto
                                            } else if (currentIsLandscape) {
                                                ReaderRotationMode.SmartFlipPortrait
                                            } else {
                                                ReaderRotationMode.SmartFlipLandscape
                                            }
                                            pendingRotateTapJob = null
                                        }
                                    }
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = when {
                                isLocked && isLandscape -> Icons.Rounded.ScreenLockLandscape
                                isLocked -> Icons.Rounded.ScreenLockPortrait
                                else -> Icons.Rounded.ScreenRotation
                            },
                            contentDescription = if (isLocked) {
                                "Unlock rotation"
                            } else {
                                "Rotate screen"
                            },
                            tint = if (isLocked || isSmartFlipped) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }

                    IconButton(onClick = onToggleNightMode) {
                        Icon(
                            imageVector = if (isNightMode) {
                                Icons.Rounded.LightMode
                            } else {
                                Icons.Rounded.DarkMode
                            },
                            contentDescription = if (isNightMode) {
                                "Disable night mode"
                            } else {
                                "Enable night mode"
                            },
                            tint = if (isNightMode) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GoToPageDialog(
    currentPage: Int,
    totalPages: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var pageInput by remember { mutableStateOf(currentPage.toString()) }
    val parsedPage = pageInput.trim().toIntOrNull()
    val isValid = parsedPage != null && parsedPage in 1..totalPages

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Go to page") },
        text = {
            OutlinedTextField(
                value = pageInput,
                onValueChange = { input ->
                    if (input.all { it.isDigit() } && input.length <= 6) {
                        pageInput = input
                    }
                },
                label = { Text("1 – $totalPages") },
                singleLine = true,
                isError = pageInput.isNotEmpty() && !isValid,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(
                    onGo = {
                        if (isValid) {
                            onConfirm(parsedPage)
                        }
                    }
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { if (isValid) onConfirm(parsedPage) },
                enabled = isValid,
                shape = CircleShape,
            ) {
                Text("Go")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
