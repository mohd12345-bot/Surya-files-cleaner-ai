package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.files.FileManagerRepository
import com.example.data.files.ManagedFileNode
import com.example.data.local.AppDatabase
import com.example.data.local.TrashRecordEntity
import com.example.data.model.FileCategory
import com.example.data.model.FileSortOption
import com.example.data.model.SmsCategory
import com.example.data.model.SmsMessagePreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class FileManagerUiState(
    val currentTitle: String = "My Files",
    val isBrowsingSaf: Boolean = false,
    val currentLocalDir: File? = null,
    val currentSafTreeUri: String? = null,
    val breadcrumbPath: String = "App Workspace",
    val nodes: List<ManagedFileNode> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: FileCategory = FileCategory.ALL,
    val sortOption: FileSortOption = FileSortOption.NAME_ASC,
    val clipboardNode: ManagedFileNode? = null,
    val clipboardIsMove: Boolean = false,
    val smsBackupMessages: List<SmsMessagePreview> = emptyList(),
    val selectedSmsCategory: SmsCategory? = null,
    val statusMessage: String? = null
) {
    val displayedNodes: List<ManagedFileNode>
        get() {
            val filtered = nodes.filter { node ->
                val matchesSearch = searchQuery.isBlank() ||
                    node.name.contains(searchQuery, ignoreCase = true)
                val matchesCat = selectedCategory == FileCategory.ALL ||
                    node.isDirectory || node.category == selectedCategory
                matchesSearch && matchesCat
            }
            return when (sortOption) {
                FileSortOption.NAME_ASC -> filtered.sortedWith(
                    compareByDescending<ManagedFileNode> { it.isDirectory }.thenBy { it.name.lowercase() }
                )
                FileSortOption.SIZE_DESC -> filtered.sortedWith(
                    compareByDescending<ManagedFileNode> { it.isDirectory }.thenByDescending { it.sizeBytes }
                )
                FileSortOption.DATE_DESC -> filtered.sortedWith(
                    compareByDescending<ManagedFileNode> { it.isDirectory }.thenByDescending { it.lastModified }
                )
            }
        }
}

class FileManagerViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = FileManagerRepository(
        application,
        AppDatabase.getInstance(application).cleanerDao()
    )

    private val _uiState = MutableStateFlow(FileManagerUiState())
    val uiState: StateFlow<FileManagerUiState> = _uiState.asStateFlow()

    val trashRecords: StateFlow<List<TrashRecordEntity>> = repository.trashRecordsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val localBackStack = ArrayDeque<File>()
    private val safBackStack = ArrayDeque<Pair<DocumentFile, String>>()

    init {
        openLocalDirectory(repository.workspaceRoot, pushToStack = false)
    }

    fun openLocalWorkspaceRoot() {
        localBackStack.clear()
        safBackStack.clear()
        openLocalDirectory(repository.workspaceRoot, pushToStack = false)
    }

    fun openLocalDirectory(dir: File, pushToStack: Boolean = true) {
        viewModelScope.launch {
            if (pushToStack) {
                _uiState.value.currentLocalDir?.let { localBackStack.addLast(it) }
            }
            val list = repository.listLocalDirectory(dir)
            val rel = dir.absolutePath.removePrefix(repository.workspaceRoot.absolutePath)
                .ifBlank { "/My Files" }
            _uiState.update {
                it.copy(
                    isBrowsingSaf = false,
                    currentLocalDir = dir,
                    currentSafTreeUri = null,
                    currentTitle = dir.name,
                    breadcrumbPath = "Workspace$rel",
                    nodes = list
                )
            }
        }
    }

    fun openSafTree(treeUriString: String) {
        viewModelScope.launch {
            val uri = Uri.parse(treeUriString)
            val doc = DocumentFile.fromTreeUri(getApplication(), uri) ?: return@launch
            safBackStack.clear()
            val label = doc.name ?: "Authorized Storage"
            val list = repository.listSafDocumentChildren(doc, label)
            _uiState.update {
                it.copy(
                    isBrowsingSaf = true,
                    currentSafTreeUri = treeUriString,
                    currentTitle = label,
                    breadcrumbPath = label,
                    nodes = list
                )
            }
        }
    }

    fun openNodeDirectory(node: ManagedFileNode) {
        if (!node.isDirectory) return
        if (node.localFilePath != null) {
            openLocalDirectory(File(node.localFilePath))
        } else if (node.documentUri != null) {
            viewModelScope.launch {
                val doc = DocumentFile.fromTreeUri(getApplication(), Uri.parse(node.documentUri))
                    ?: DocumentFile.fromSingleUri(getApplication(), Uri.parse(node.documentUri))
                    ?: return@launch
                val label = "${_uiState.value.breadcrumbPath}/${node.name}"
                val list = repository.listSafDocumentChildren(doc, label)
                _uiState.update {
                    it.copy(
                        currentTitle = node.name,
                        breadcrumbPath = label,
                        nodes = list
                    )
                }
            }
        }
    }

    fun canNavigateUp(): Boolean {
        val cur = _uiState.value.currentLocalDir
        return (!_uiState.value.isBrowsingSaf && cur != null && cur != repository.workspaceRoot) ||
            _uiState.value.isBrowsingSaf
    }

    fun navigateUp() {
        if (_uiState.value.isBrowsingSaf) {
            openLocalWorkspaceRoot()
            return
        }
        val prev = localBackStack.removeLastOrNull() ?: repository.workspaceRoot
        openLocalDirectory(prev, pushToStack = false)
    }

    fun updateSearch(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectCategory(category: FileCategory) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun selectSort(option: FileSortOption) {
        _uiState.update { it.copy(sortOption = option) }
    }

    fun createNewFolder(name: String) {
        val dir = _uiState.value.currentLocalDir ?: repository.workspaceRoot
        viewModelScope.launch {
            repository.createFolder(dir, name)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Created folder '$name'") }
                    refreshCurrentDirectory()
                }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }

    fun renameNode(node: ManagedFileNode, newName: String) {
        viewModelScope.launch {
            repository.renameNode(node, newName)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Renamed to $newName") }
                    refreshCurrentDirectory()
                }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }

    fun stageClipboard(node: ManagedFileNode, isMove: Boolean) {
        _uiState.update {
            it.copy(
                clipboardNode = node,
                clipboardIsMove = isMove,
                statusMessage = if (isMove) "Ready to move '${node.name}' — navigate & tap Paste"
                else "Copied '${node.name}' — navigate & tap Paste"
            )
        }
    }

    fun pasteClipboardHere() {
        val node = _uiState.value.clipboardNode ?: return
        val destDir = _uiState.value.currentLocalDir ?: repository.workspaceRoot
        val isMove = _uiState.value.clipboardIsMove
        viewModelScope.launch {
            repository.copyOrMoveToLocalFolder(node, destDir, isMove)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            clipboardNode = null,
                            statusMessage = if (isMove) "Moved '${node.name}'" else "Copied '${node.name}'"
                        )
                    }
                    refreshCurrentDirectory()
                }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }

    fun compressNode(node: ManagedFileNode) {
        val outDir = _uiState.value.currentLocalDir ?: File(repository.workspaceRoot, "Archives")
        viewModelScope.launch {
            repository.compressToZip(node, outDir)
                .onSuccess { zip ->
                    _uiState.update { it.copy(statusMessage = "Compressed to ${zip.name}") }
                    refreshCurrentDirectory()
                }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }

    fun extractZipNode(node: ManagedFileNode) {
        val outDir = _uiState.value.currentLocalDir ?: repository.workspaceRoot
        viewModelScope.launch {
            repository.extractZip(node, outDir)
                .onSuccess { folder ->
                    _uiState.update { it.copy(statusMessage = "Extracted to ${folder.name}") }
                    refreshCurrentDirectory()
                }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }

    fun moveToRecycleBin(node: ManagedFileNode) {
        viewModelScope.launch {
            repository.moveToRecycleBin(node)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Moved '${node.name}' to Recycle Bin") }
                    refreshCurrentDirectory()
                }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }

    fun restoreTrashItem(record: TrashRecordEntity) {
        viewModelScope.launch {
            repository.restoreTrashRecord(record)
                .onSuccess { restored ->
                    _uiState.update { it.copy(statusMessage = "Restored to Workspace/Restored/${restored.name}") }
                    refreshCurrentDirectory()
                }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }

    fun permanentlyDeleteTrashItem(record: TrashRecordEntity) {
        viewModelScope.launch {
            repository.permanentlyDeleteTrashRecord(record)
            _uiState.update { it.copy(statusMessage = "Permanently removed ${record.originalName}") }
        }
    }

    fun emptyRecycleBin() {
        viewModelScope.launch {
            repository.emptyRecycleBin()
            _uiState.update { it.copy(statusMessage = "Recycle Bin emptied") }
        }
    }

    fun buildShareIntent(node: ManagedFileNode): Intent? = repository.buildShareIntent(node)

    fun importSmsBackupXml(uri: Uri) {
        viewModelScope.launch {
            repository.parseSmsBackupXml(uri)
                .onSuccess { list ->
                    _uiState.update {
                        it.copy(
                            smsBackupMessages = list,
                            statusMessage = "Analyzed ${list.size} SMS messages locally"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = "Could not parse XML backup: ${err.message}") }
                }
        }
    }

    fun selectSmsCategory(category: SmsCategory?) {
        _uiState.update { it.copy(selectedSmsCategory = category) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun refreshCurrentDirectory() {
        val state = _uiState.value
        if (state.isBrowsingSaf && state.currentSafTreeUri != null) {
            openSafTree(state.currentSafTreeUri)
        } else {
            openLocalDirectory(state.currentLocalDir ?: repository.workspaceRoot, pushToStack = false)
        }
    }
}
