package com.kerneltweakers.simplepdfviewer.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kerneltweakers.simplepdfviewer.data.model.PdfDocumentItem
import com.kerneltweakers.simplepdfviewer.ui.MainViewModel
import com.kerneltweakers.simplepdfviewer.ui.device.DevicePdfsScreen
import com.kerneltweakers.simplepdfviewer.ui.home.HomeScreen
import com.kerneltweakers.simplepdfviewer.ui.reader.PdfReaderScreen
import com.kerneltweakers.simplepdfviewer.ui.recent.RecentScreen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

enum class BottomTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    Home("Home", Icons.Rounded.Home, Icons.Outlined.Home),
    Recent("Recent", Icons.Rounded.History, Icons.Outlined.History),
    Device("On This Device", Icons.Rounded.PhoneAndroid, Icons.Outlined.PhoneAndroid),
}

private const val ROUTE_TABS = "tabs"
private const val ROUTE_READER = "reader?uri={uri}&title={title}&page={page}"

private fun readerRoute(uri: String, title: String, initialPage: Int): String {
    return "reader?uri=${Uri.encode(uri)}&title=${Uri.encode(title)}&page=$initialPage"
}

@Composable
fun SimplePdfApp(
    viewModel: MainViewModel,
    incomingPdfUri: Uri?,
    onIncomingPdfConsumed: () -> Unit,
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val coroutineScope = rememberCoroutineScope()

    val recents by viewModel.recents.collectAsStateWithLifecycle()
    val devicePdfs by viewModel.filteredDevicePdfs.collectAsStateWithLifecycle()
    val isLoadingDevicePdfs by viewModel.isLoadingDevicePdfs.collectAsStateWithLifecycle()
    val deviceSearchQuery by viewModel.deviceSearchQuery.collectAsStateWithLifecycle()
    val deviceSortOrder by viewModel.deviceSortOrder.collectAsStateWithLifecycle()
    val isNightMode by viewModel.isNightMode.collectAsStateWithLifecycle()

    val initialTabIndex = viewModel.getLastTabIndex().coerceIn(0, BottomTab.entries.lastIndex)
    val pagerState = rememberPagerState(initialPage = initialTabIndex) { BottomTab.entries.size }

    var hasAutoOpenedLastPdf by rememberSaveable { mutableStateOf(false) }

    // Persist last opened tab whenever user swipes or taps a tab
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                viewModel.setLastTabIndex(page)
            }
    }

    fun openDocumentItem(item: PdfDocumentItem) {
        val uri = Uri.parse(item.uri)
        viewModel.recordOpenedPdf(uri, item.displayName)
        viewModel.setLastActivePdfUri(item.uri)
        navController.navigate(
            readerRoute(
                uri = item.uri,
                title = item.displayName,
                initialPage = item.lastPage,
            )
        ) {
            launchSingleTop = true
        }
    }

    fun openUriDirectly(uri: Uri) {
        coroutineScope.launch {
            val existing = viewModel.getRecentByUri(uri.toString())
            val meta = viewModel.resolveMetadata(uri)
            viewModel.recordOpenedPdf(uri, meta.displayName)
            viewModel.setLastActivePdfUri(uri.toString())
            navController.navigate(
                readerRoute(
                    uri = uri.toString(),
                    title = meta.displayName,
                    initialPage = existing?.lastPage ?: 0,
                )
            ) {
                launchSingleTop = true
            }
        }
    }

    // Reopen the last active PDF on restart ONLY if a PDF was open when the app closed
    LaunchedEffect(Unit) {
        if (!hasAutoOpenedLastPdf) {
            hasAutoOpenedLastPdf = true
            if (incomingPdfUri == null) {
                val activeUri = viewModel.getLastActivePdfUri()
                if (activeUri != null) {
                    val saved = viewModel.getRecentByUri(activeUri)
                    val title = saved?.displayName ?: viewModel.resolveMetadata(Uri.parse(activeUri)).displayName
                    val page = saved?.lastPage ?: 0
                    navController.navigate(
                        readerRoute(
                            uri = activeUri,
                            title = title,
                            initialPage = page,
                        )
                    ) {
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    // Handle external ACTION_VIEW PDF intents
    LaunchedEffect(incomingPdfUri) {
        if (incomingPdfUri != null) {
            hasAutoOpenedLastPdf = true
            openUriDirectly(incomingPdfUri)
            onIncomingPdfConsumed()
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            openUriDirectly(uri)
        }
    }

    val openFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            viewModel.refreshDevicePdfs()
        }
    }

    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val isReaderRoute = currentBackStackEntry?.destination?.route?.startsWith("reader") == true

    // Clear last active PDF when the user navigates back from the reader to a tab
    var wasInReader by remember { mutableStateOf(false) }
    LaunchedEffect(isReaderRoute) {
        if (isReaderRoute) {
            wasInReader = true
        } else if (wasInReader) {
            wasInReader = false
            viewModel.setLastActivePdfUri(null)
        }
    }

    Scaffold(
        bottomBar = {
            if (!isReaderRoute) {
                NavigationBar {
                    BottomTab.entries.forEachIndexed { index, tab ->
                        val selected = pagerState.currentPage == index
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(index)
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label,
                                )
                            },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = ROUTE_TABS,
            enterTransition = { fadeIn() },
            exitTransition = { fadeOut() },
            modifier = Modifier.fillMaxSize(),
        ) {
            composable(ROUTE_TABS) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) { page ->
                    when (BottomTab.entries[page]) {
                        BottomTab.Home -> HomeScreen(
                            onOpenPicker = { openDocumentLauncher.launch(arrayOf("application/pdf")) },
                            onGoToRecents = {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(BottomTab.Recent.ordinal)
                                }
                            },
                        )

                        BottomTab.Recent -> RecentScreen(
                            recents = recents,
                            onOpenPdf = ::openDocumentItem,
                            onRemoveRecent = viewModel::removeRecent,
                            onClearAll = viewModel::clearRecents,
                            onPickPdf = { openDocumentLauncher.launch(arrayOf("application/pdf")) },
                        )

                        BottomTab.Device -> DevicePdfsScreen(
                            pdfs = devicePdfs,
                            isLoading = isLoadingDevicePdfs,
                            searchQuery = deviceSearchQuery,
                            sortOrder = deviceSortOrder,
                            onSearchQueryChange = viewModel::onDeviceSearchQueryChange,
                            onSortOrderChange = viewModel::onDeviceSortOrderChange,
                            onRefresh = viewModel::refreshDevicePdfs,
                            onOpenPdf = ::openDocumentItem,
                            onAddFolder = { openFolderLauncher.launch(null) },
                        )
                    }
                }
            }

            composable(
                route = ROUTE_READER,
                arguments = listOf(
                    navArgument("uri") { type = NavType.StringType },
                    navArgument("title") {
                        type = NavType.StringType
                        defaultValue = "Document.pdf"
                    },
                    navArgument("page") {
                        type = NavType.IntType
                        defaultValue = 0
                    },
                ),
            ) { backStackEntry ->
                val uriArg = backStackEntry.arguments?.getString("uri") ?: return@composable
                val titleArg = backStackEntry.arguments?.getString("title") ?: "Document.pdf"
                val pageArg = backStackEntry.arguments?.getInt("page") ?: 0

                PdfReaderScreen(
                    uri = Uri.parse(uriArg),
                    title = titleArg,
                    initialPage = pageArg,
                    isNightMode = isNightMode,
                    onToggleNightMode = viewModel::toggleNightMode,
                    onProgressChanged = { currentPage, totalPages ->
                        viewModel.updateReadingProgress(
                            uri = uriArg,
                            lastPage = currentPage,
                            pageCount = totalPages,
                        )
                    },
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}
