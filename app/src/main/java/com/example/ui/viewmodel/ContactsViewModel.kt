package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.contacts.ContactCleanerRepository
import com.example.data.local.AppDatabase
import com.example.data.model.ContactBackupSummary
import com.example.data.model.DuplicateContactGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ContactsUiState(
    val isScanning: Boolean = false,
    val totalContactsScanned: Int = 0,
    val duplicateGroups: List<DuplicateContactGroup> = emptyList(),
    val selectedGroupIds: Set<String> = emptySet(),
    val primaryOverrides: Map<String, Long> = emptyMap(),
    val statusMessage: String? = null
)

class ContactsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ContactCleanerRepository(
        application,
        AppDatabase.getInstance(application).cleanerDao()
    )

    private val _uiState = MutableStateFlow(ContactsUiState())
    val uiState: StateFlow<ContactsUiState> = _uiState.asStateFlow()

    val backups: StateFlow<List<ContactBackupSummary>> = repository.backupsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun scanContacts() {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, statusMessage = null) }
            runCatching {
                repository.scanDuplicateContacts()
            }.onSuccess { (total, groups) ->
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        totalContactsScanned = total,
                        duplicateGroups = groups,
                        selectedGroupIds = groups.map { g -> g.groupId }.toSet(),
                        primaryOverrides = groups.associate { g -> g.groupId to g.primaryContactId }
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isScanning = false, statusMessage = "Could not read contacts: ${err.message}")
                }
            }
        }
    }

    fun toggleGroupSelection(groupId: String) {
        _uiState.update { state ->
            val next = if (groupId in state.selectedGroupIds) {
                state.selectedGroupIds - groupId
            } else {
                state.selectedGroupIds + groupId
            }
            state.copy(selectedGroupIds = next)
        }
    }

    fun setPrimaryContact(groupId: String, contactId: Long) {
        _uiState.update { state ->
            state.copy(primaryOverrides = state.primaryOverrides + (groupId to contactId))
        }
    }

    fun confirmMergeSelected() {
        val state = _uiState.value
        val targets = state.duplicateGroups.filter { it.groupId in state.selectedGroupIds }
        if (targets.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true) }
            var mergedContacts = 0
            for (group in targets) {
                val primaryId = state.primaryOverrides[group.groupId] ?: group.primaryContactId
                repository.backupAndMergeGroup(group, primaryId).onSuccess { count ->
                    mergedContacts += count
                }
            }
            _uiState.update {
                it.copy(
                    isScanning = false,
                    statusMessage = "Backed up and merged $mergedContacts duplicate contact(s)."
                )
            }
            scanContacts()
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
