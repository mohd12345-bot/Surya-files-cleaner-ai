package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.gmail.GmailRepository
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.EmailCategory
import com.example.data.model.EmailItem
import com.example.data.model.GmailAccountState
import com.example.data.model.SenderEmailGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GmailUiState(
    val accountState: GmailAccountState = GmailAccountState(),
    val allEmails: List<EmailItem> = emptyList(),
    val selectedCategory: EmailCategory = EmailCategory.ALL,
    val groupBySender: Boolean = false,
    val selectedEmailIds: Set<String> = emptySet(),
    val statusMessage: String? = null
) {
    val filteredEmails: List<EmailItem>
        get() = if (selectedCategory == EmailCategory.ALL) {
            allEmails
        } else {
            allEmails.filter { it.category == selectedCategory }
        }
}

class GmailViewModel(application: Application) : AndroidViewModel(application) {
    private val prefsRepo = UserPreferencesRepository(application)
    private val gmailRepository = GmailRepository(prefsRepo)

    private val _uiState = MutableStateFlow(
        GmailUiState(
            accountState = GmailAccountState(
                isOAuthClientConfigured = gmailRepository.isOAuthConfigured()
            )
        )
    )
    val uiState: StateFlow<GmailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                val connected = prefs.gmailAccessToken.isNotBlank()
                _uiState.update { state ->
                    state.copy(
                        accountState = state.accountState.copy(
                            isConnected = connected,
                            emailAddress = prefs.gmailEmail,
                            isOAuthClientConfigured = gmailRepository.isOAuthConfigured()
                        )
                    )
                }
            }
        }
    }

    fun buildOAuthUri(): Uri? = gmailRepository.buildAuthorizationUri()

    fun handleOAuthCallback(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(accountState = it.accountState.copy(isLoading = true, errorMessage = null)) }
            gmailRepository.handleOAuthRedirect(uri)
                .onSuccess { email ->
                    _uiState.update {
                        it.copy(
                            accountState = it.accountState.copy(isConnected = true, emailAddress = email, isLoading = false),
                            statusMessage = "Connected $email"
                        )
                    }
                    refreshEmails()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            accountState = it.accountState.copy(isLoading = false, errorMessage = err.message)
                        )
                    }
                }
        }
    }

    fun refreshEmails() {
        viewModelScope.launch {
            val token = prefsRepo.preferencesFlow.first().gmailAccessToken
            if (token.isBlank()) return@launch
            _uiState.update { it.copy(accountState = it.accountState.copy(isLoading = true, errorMessage = null)) }
            gmailRepository.fetchCleanupEmails(token)
                .onSuccess { emails ->
                    _uiState.update {
                        it.copy(
                            accountState = it.accountState.copy(isLoading = false),
                            allEmails = emails,
                            selectedEmailIds = emptySet()
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            accountState = it.accountState.copy(isLoading = false, errorMessage = err.message)
                        )
                    }
                }
        }
    }

    fun getSenderGroups(): List<SenderEmailGroup> = gmailRepository.groupBySender(_uiState.value.filteredEmails)

    fun selectCategory(category: EmailCategory) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun toggleGroupBySender() {
        _uiState.update { it.copy(groupBySender = !it.groupBySender) }
    }

    fun toggleEmailSelection(id: String) {
        _uiState.update { state ->
            val next = if (id in state.selectedEmailIds) state.selectedEmailIds - id else state.selectedEmailIds + id
            state.copy(selectedEmailIds = next)
        }
    }

    fun selectAllFiltered() {
        val ids = _uiState.value.filteredEmails.map { it.id }.toSet()
        _uiState.update { it.copy(selectedEmailIds = ids) }
    }

    fun keepSelected() {
        _uiState.update { it.copy(selectedEmailIds = emptySet(), statusMessage = "Kept selected emails") }
    }

    fun archiveSelected() {
        val ids = _uiState.value.selectedEmailIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val token = prefsRepo.preferencesFlow.first().gmailAccessToken
            gmailRepository.archiveMessages(token, ids).onSuccess { count ->
                _uiState.update { state ->
                    state.copy(
                        allEmails = state.allEmails.filterNot { it.id in ids },
                        selectedEmailIds = emptySet(),
                        statusMessage = "Archived $count email(s)"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Archive failed: ${err.message}") }
            }
        }
    }

    fun trashSelected() {
        val ids = _uiState.value.selectedEmailIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val token = prefsRepo.preferencesFlow.first().gmailAccessToken
            gmailRepository.trashMessages(token, ids).onSuccess { count ->
                _uiState.update { state ->
                    state.copy(
                        allEmails = state.allEmails.filterNot { it.id in ids },
                        selectedEmailIds = emptySet(),
                        statusMessage = "Moved $count email(s) to Gmail Trash"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Move to Trash failed: ${err.message}") }
            }
        }
    }

    fun disconnect() {
        viewModelScope.launch {
            val token = prefsRepo.preferencesFlow.first().gmailAccessToken
            gmailRepository.disconnectAccount(token)
            _uiState.update {
                it.copy(
                    allEmails = emptyList(),
                    selectedEmailIds = emptySet(),
                    statusMessage = "Gmail account disconnected and token revoked"
                )
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }
}
