package com.kerneltweakers.simplepdfviewer.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kerneltweakers.simplepdfviewer.data.local.AppPreferences
import com.kerneltweakers.simplepdfviewer.data.model.PdfDocumentItem
import com.kerneltweakers.simplepdfviewer.data.repository.PdfRepository
import com.kerneltweakers.simplepdfviewer.util.Formatters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

enum class DeviceSortOrder(val label: String) {
    Newest("Newest"),
    Oldest("Oldest"),
    NameAsc("Name"),
}

class MainViewModel(
    private val repository: PdfRepository,
    private val preferences: AppPreferences,
) : ViewModel() {

    val recents: StateFlow<List<PdfDocumentItem>> = repository.observeRecents()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val _devicePdfs = MutableStateFlow<List<PdfDocumentItem>>(emptyList())
    val devicePdfs: StateFlow<List<PdfDocumentItem>> = _devicePdfs.asStateFlow()

    private val _isLoadingDevicePdfs = MutableStateFlow(false)
    val isLoadingDevicePdfs: StateFlow<Boolean> = _isLoadingDevicePdfs.asStateFlow()

    private val _deviceSearchQuery = MutableStateFlow("")
    val deviceSearchQuery: StateFlow<String> = _deviceSearchQuery.asStateFlow()

    private val _deviceSortOrder = MutableStateFlow(DeviceSortOrder.Newest)
    val deviceSortOrder: StateFlow<DeviceSortOrder> = _deviceSortOrder.asStateFlow()

    private val _isNightMode = MutableStateFlow(preferences.isNightMode())
    val isNightMode: StateFlow<Boolean> = _isNightMode.asStateFlow()

    val filteredDevicePdfs: StateFlow<List<PdfDocumentItem>> = combine(
        _devicePdfs,
        _deviceSearchQuery,
        _deviceSortOrder,
    ) { pdfs, query, sortOrder ->
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            pdfs
        } else {
            pdfs.filter {
                it.displayName.contains(trimmed, ignoreCase = true) ||
                    (it.relativePath?.contains(trimmed, ignoreCase = true) == true)
            }
        }
        when (sortOrder) {
            DeviceSortOrder.Newest -> Formatters.sortPdfsNewestFirst(filtered)
            DeviceSortOrder.Oldest -> filtered.sortedWith(
                compareBy<PdfDocumentItem> { it.lastModifiedMillis }
                    .thenBy { it.displayName.lowercase(Locale.ROOT) }
            )
            DeviceSortOrder.NameAsc -> filtered.sortedBy { it.displayName.lowercase(Locale.ROOT) }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    init {
        refreshDevicePdfs()
    }

    fun getLastTabIndex(): Int = preferences.getLastTabIndex()

    fun setLastTabIndex(index: Int) {
        preferences.setLastTabIndex(index)
    }

    fun getLastActivePdfUri(): String? = preferences.getLastActivePdfUri()

    fun setLastActivePdfUri(uri: String?) {
        preferences.setLastActivePdfUri(uri)
    }

    fun toggleNightMode() {
        val next = !_isNightMode.value
        _isNightMode.value = next
        preferences.setNightMode(next)
    }

    suspend fun getMostRecentPdf(): PdfDocumentItem? {
        return repository.getMostRecentPdf()
    }

    fun refreshDevicePdfs() {
        viewModelScope.launch {
            _isLoadingDevicePdfs.value = true
            try {
                _devicePdfs.value = repository.loadDevicePdfs()
            } finally {
                _isLoadingDevicePdfs.value = false
            }
        }
    }

    fun onDeviceSearchQueryChange(query: String) {
        _deviceSearchQuery.value = query
    }

    fun onDeviceSortOrderChange(order: DeviceSortOrder) {
        _deviceSortOrder.value = order
    }

    fun recordOpenedPdf(uri: Uri, fallbackName: String? = null) {
        viewModelScope.launch {
            repository.recordOpenedPdf(uri, fallbackName)
        }
    }

    fun updateReadingProgress(uri: String, lastPage: Int, pageCount: Int) {
        viewModelScope.launch {
            repository.updateReadingProgress(uri, lastPage, pageCount)
        }
    }

    fun removeRecent(uri: String) {
        viewModelScope.launch {
            repository.removeRecent(uri)
        }
    }

    fun clearRecents() {
        viewModelScope.launch {
            repository.clearRecents()
        }
    }

    suspend fun getRecentByUri(uri: String): PdfDocumentItem? {
        return repository.getRecentByUri(uri)
    }

    fun resolveMetadata(uri: Uri): PdfDocumentItem {
        return repository.resolveMetadata(uri)
    }

    class Factory(
        private val repository: PdfRepository,
        private val preferences: AppPreferences,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository, preferences) as T
        }
    }
}
