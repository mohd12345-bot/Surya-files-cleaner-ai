package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.ProtectedFolderEntity
import com.example.data.local.ScanReportEntity
import com.example.data.local.UserPreferences
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.BeforeAfterReport
import com.example.data.model.CleanupCategoryType
import com.example.data.model.DeviceStorageInfo
import com.example.data.model.DuplicateGroup
import com.example.data.model.FileCategory
import com.example.data.model.ScanProgressState
import com.example.data.model.ScannedFileItem
import com.example.data.model.SimilarPhotoGroup
import com.example.data.scanner.DeviceScanEngine
import com.example.data.scanner.FullScanResult
import com.example.data.scanner.StorageStatsProvider
import com.example.data.worker.ScheduledScanWorker
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CleanerUiState(
    val storageInfo: DeviceStorageInfo = DeviceStorageInfo(),
    val scanProgress: ScanProgressState = ScanProgressState(),
    val hasCompletedScan: Boolean = false,
    val duplicateGroups: List<DuplicateGroup> = emptyList(),
    val similarPhotoGroups: List<SimilarPhotoGroup> = emptyList(),
    val junkFiles: List<ScannedFileItem> = emptyList(),
    val largeVideos: List<ScannedFileItem> = emptyList(),
    val screenshots: List<ScannedFileItem> = emptyList(),
    val downloads: List<ScannedFileItem> = emptyList(),
    val documents: List<ScannedFileItem> = emptyList(),
    val audioFiles: List<ScannedFileItem> = emptyList(),
    val allScannedFiles: List<ScannedFileItem> = emptyList(),
    val selectedDuplicateUris: Set<String> = emptySet(),
    val selectedSimilarUris: Set<String> = emptySet(),
    val selectedJunkUris: Set<String> = emptySet(),
    val selectedCategoryUris: Set<String> = emptySet(),
    val pickedPhotoUris: Set<String> = emptySet(),
    val latestReport: BeforeAfterReport? = null,
    val statusMessage: String? = null
) {
    val totalRecoverableBytes: Long
        get() {
            val dupBytes = duplicateGroups.sumOf { it.recoverableBytes }
            val junkBytes = junkFiles.sumOf { it.sizeBytes }
            return dupBytes + junkBytes
        }

    fun itemsForCategory(category: CleanupCategoryType): List<ScannedFileItem> {
        return when (category) {
            CleanupCategoryType.JUNK_FILES -> junkFiles
            CleanupCategoryType.LARGE_VIDEOS -> largeVideos
            CleanupCategoryType.SCREENSHOTS -> screenshots
            CleanupCategoryType.DOWNLOADS -> downloads
            CleanupCategoryType.DOCUMENTS -> documents
            CleanupCategoryType.AUDIO -> audioFiles
            else -> emptyList()
        }
    }
}

class CleanerViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val dao = db.cleanerDao()
    val prefsRepository = UserPreferencesRepository(application)
    private val storageStatsProvider = StorageStatsProvider(application)
    private val scanEngine = DeviceScanEngine(application, dao)

    private val _uiState = MutableStateFlow(CleanerUiState())
    val uiState: StateFlow<CleanerUiState> = _uiState.asStateFlow()

    val userPreferences: StateFlow<UserPreferences> = prefsRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val protectedFolders: StateFlow<List<ProtectedFolderEntity>> = dao.getProtectedFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentReports: StateFlow<List<BeforeAfterReport>> = dao.getRecentReports()
        .map { entities ->
            entities.map {
                BeforeAfterReport(
                    id = it.id,
                    timestamp = it.timestamp,
                    beforeUsedBytes = it.beforeUsedBytes,
                    afterUsedBytes = it.afterUsedBytes,
                    freedBytes = it.freedBytes,
                    filesCleanedCount = it.filesCleanedCount,
                    summaryLabel = it.summaryLabel
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var scanJob: Job? = null

    init {
        refreshStorageStats()
    }

    fun refreshStorageStats() {
        val base = storageStatsProvider.getRealStorageInfo()
        _uiState.update { state ->
            state.copy(
                storageInfo = base.copy(
                    scannedPhotosBytes = state.allScannedFiles
                        .filter { it.category == FileCategory.PHOTOS }.sumOf { it.sizeBytes },
                    scannedVideosBytes = state.allScannedFiles
                        .filter { it.category == FileCategory.VIDEOS }.sumOf { it.sizeBytes },
                    scannedAudioBytes = state.audioFiles.sumOf { it.sizeBytes },
                    scannedDocsBytes = state.documents.sumOf { it.sizeBytes },
                    scannedDownloadsBytes = state.downloads.sumOf { it.sizeBytes },
                    scannedJunkBytes = state.junkFiles.sumOf { it.sizeBytes }
                )
            )
        }
    }

    fun onSafFolderAuthorized(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            getApplication<Application>().contentResolver.takePersistableUriPermission(uri, flags)
        }
        viewModelScope.launch {
            prefsRepository.addAuthorizedFolder(uri.toString())
            startFullScan(extraFolders = setOf(uri.toString()))
        }
    }

    fun removeAuthorizedFolder(uriString: String) {
        viewModelScope.launch {
            prefsRepository.removeAuthorizedFolder(uriString)
        }
    }

    fun onPhotosPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val newStrings = uris.map { it.toString() }.toSet()
        _uiState.update { it.copy(pickedPhotoUris = it.pickedPhotoUris + newStrings) }
        startFullScan()
    }

    fun startFullScan(extraFolders: Set<String> = emptySet()) {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            val prefs = userPreferences.value
            val folders = prefs.authorizedFolderUris + extraFolders
            val picked = _uiState.value.pickedPhotoUris

            try {
                val result: FullScanResult = scanEngine.runFullScan(
                    authorizedFolderUris = folders,
                    extraPickedPhotoUris = picked,
                    favoriteUris = prefs.favoriteFileUris,
                    onProgress = { progress ->
                        _uiState.update { it.copy(scanProgress = progress) }
                    }
                )

                // Exact duplicates: preselect redundant copies while ALWAYS keeping best original unselected
                val preselectedDups = result.duplicateGroups.flatMap { group ->
                    group.items.filter { it.uriString != group.bestItemUri }.map { it.uriString }
                }.toSet()

                // Similar photos: NEVER auto-select — require user review before deletion
                val preselectedJunk = result.junkFiles.map { it.uriString }.toSet()

                prefsRepository.updateLastScanTimestamp(System.currentTimeMillis())

                _uiState.update { state ->
                    state.copy(
                        hasCompletedScan = true,
                        duplicateGroups = result.duplicateGroups,
                        similarPhotoGroups = result.similarPhotoGroups,
                        junkFiles = result.junkFiles,
                        largeVideos = result.largeVideos,
                        screenshots = result.screenshots,
                        downloads = result.downloads,
                        documents = result.documents,
                        audioFiles = result.audioFiles,
                        allScannedFiles = result.allFiles,
                        selectedDuplicateUris = preselectedDups,
                        selectedSimilarUris = emptySet(),
                        selectedJunkUris = preselectedJunk,
                        selectedCategoryUris = emptySet(),
                        scanProgress = ScanProgressState(isScanning = false, progressFraction = 1f)
                    )
                }
                refreshStorageStats()
            } catch (_: kotlinx.coroutines.CancellationException) {
                _uiState.update {
                    it.copy(
                        scanProgress = ScanProgressState(isScanning = false),
                        statusMessage = "Scan canceled"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        scanProgress = ScanProgressState(isScanning = false),
                        statusMessage = "Scan issue: ${e.message}"
                    )
                }
            }
        }
    }

    fun cancelScan() {
        scanJob?.cancel()
        _uiState.update { it.copy(scanProgress = ScanProgressState(isScanning = false)) }
    }

    // --- Duplicate & Similar Selection Controls ---

    fun toggleDuplicateSelection(uri: String) {
        _uiState.update { state ->
            val current = state.selectedDuplicateUris
            val next = if (uri in current) current - uri else current + uri
            state.copy(selectedDuplicateUris = next)
        }
    }

    fun selectAllDuplicatesKeepBest() {
        val redundant = _uiState.value.duplicateGroups.flatMap { group ->
            group.items.filter { it.uriString != group.bestItemUri }.map { it.uriString }
        }.toSet()
        _uiState.update { it.copy(selectedDuplicateUris = redundant) }
    }

    fun deselectAllDuplicates() {
        _uiState.update { it.copy(selectedDuplicateUris = emptySet()) }
    }

    fun toggleSimilarSelection(uri: String) {
        _uiState.update { state ->
            val current = state.selectedSimilarUris
            val next = if (uri in current) current - uri else current + uri
            state.copy(selectedSimilarUris = next)
        }
    }

    fun selectAllSimilarKeepBest() {
        val candidates = _uiState.value.similarPhotoGroups.flatMap { group ->
            group.items.filter { it.uriString != group.bestItemUri }.map { it.uriString }
        }.toSet()
        _uiState.update { it.copy(selectedSimilarUris = candidates) }
    }

    fun deselectAllSimilar() {
        _uiState.update { it.copy(selectedSimilarUris = emptySet()) }
    }

    fun toggleJunkSelection(uri: String) {
        _uiState.update { state ->
            val current = state.selectedJunkUris
            val next = if (uri in current) current - uri else current + uri
            state.copy(selectedJunkUris = next)
        }
    }

    fun selectAllJunk(select: Boolean) {
        val next = if (select) _uiState.value.junkFiles.map { it.uriString }.toSet() else emptySet()
        _uiState.update { it.copy(selectedJunkUris = next) }
    }

    fun toggleCategoryItemSelection(uri: String) {
        _uiState.update { state ->
            val current = state.selectedCategoryUris
            val next = if (uri in current) current - uri else current + uri
            state.copy(selectedCategoryUris = next)
        }
    }

    fun clearCategorySelection() {
        _uiState.update { it.copy(selectedCategoryUris = emptySet()) }
    }

    fun toggleFavorite(uri: String) {
        viewModelScope.launch {
            prefsRepository.toggleFavoriteFile(uri)
        }
    }

    /**
     * Executes confirmed cleanup with before/after storage reporting saved to Room.
     */
    fun confirmCleanItems(
        items: List<ScannedFileItem>,
        moveToTrash: Boolean,
        summaryLabel: String
    ) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val beforeUsed = storageStatsProvider.getRealStorageInfo().usedBytes
            val (cleanedCount, freedBytes) = scanEngine.cleanItems(items, moveToTrash)
            val afterUsed = storageStatsProvider.getRealStorageInfo().usedBytes
            val report = BeforeAfterReport(
                timestamp = System.currentTimeMillis(),
                beforeUsedBytes = beforeUsed,
                afterUsedBytes = afterUsed,
                freedBytes = freedBytes,
                filesCleanedCount = cleanedCount,
                summaryLabel = summaryLabel
            )
            if (cleanedCount > 0) {
                dao.insertReport(
                    ScanReportEntity(
                        timestamp = report.timestamp,
                        beforeUsedBytes = report.beforeUsedBytes,
                        afterUsedBytes = report.afterUsedBytes,
                        freedBytes = report.freedBytes,
                        filesCleanedCount = report.filesCleanedCount,
                        summaryLabel = report.summaryLabel
                    )
                )
            }
            _uiState.update {
                it.copy(
                    latestReport = report,
                    statusMessage = if (cleanedCount > 0) {
                        if (moveToTrash) "Moved $cleanedCount file(s) to Recycle Bin"
                        else "Cleaned $cleanedCount file(s)"
                    } else {
                        "No directly deletable files were modified. Grant folder access via SAF for external files."
                    }
                )
            }
            startFullScan()
        }
    }

    fun dismissLatestReport() {
        _uiState.update { it.copy(latestReport = null) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    // --- Preferences & Protected Folders ---

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepository.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setDynamicColor(enabled) }
    }

    fun setLanguage(code: String) {
        viewModelScope.launch { prefsRepository.setLanguageCode(code) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setNotificationsEnabled(enabled)
            ScheduledScanWorker.schedule(getApplication(), enabled)
        }
    }

    fun addProtectedFolder(uriOrPath: String, displayName: String) {
        viewModelScope.launch {
            dao.insertProtectedFolder(
                ProtectedFolderEntity(
                    uriOrPath = uriOrPath,
                    displayName = displayName,
                    addedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun removeProtectedFolder(uriOrPath: String) {
        viewModelScope.launch { dao.removeProtectedFolder(uriOrPath) }
    }

    fun activateSubscription(planLabel: String, isTrial: Boolean) {
        viewModelScope.launch {
            prefsRepository.setSubscription(isPremium = true, plan = planLabel, trialActive = isTrial)
            _uiState.update { it.copy(statusMessage = "Activated $planLabel") }
        }
    }

    fun restorePurchases() {
        viewModelScope.launch {
            val current = userPreferences.value
            _uiState.update {
                it.copy(
                    statusMessage = if (current.isPremium) {
                        "Subscription active: ${current.subscriptionPlan}"
                    } else {
                        "No prior Play Store subscription found on this device."
                    }
                )
            }
        }
    }

    fun cancelSubscriptionLocally() {
        viewModelScope.launch {
            prefsRepository.setSubscription(isPremium = false, plan = "Free", trialActive = false)
            _uiState.update { it.copy(statusMessage = "Switched back to Free plan") }
        }
    }
}
