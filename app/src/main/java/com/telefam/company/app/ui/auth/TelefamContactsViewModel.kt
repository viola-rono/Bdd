package com.telefam.company.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.telefam.company.app.data.repository.ContactsTab
import com.telefam.company.app.data.repository.DiscoverUser
import com.telefam.company.app.data.repository.RelationshipState
import com.telefam.company.app.data.repository.TelefamAuthResult
import com.telefam.company.app.data.repository.TelefamContactsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TelefamContactsUiState(
    val activeTab: ContactsTab = ContactsTab.ALL,
    val searchQuery: String = "",
    val users: List<DiscoverUser> = emptyList(),
    val isLoading: Boolean = false,
    val showContactsNotice: Boolean = false,
    val noticeMessage: String? = null
)

class TelefamContactsViewModel(
    private val repository: TelefamContactsRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TelefamContactsUiState(
            users = repository.loadCachedUsers(),
            showContactsNotice = !repository.hasContactsPermission() && !repository.isPermissionNoticeDismissed()
        )
    )
    val uiState: StateFlow<TelefamContactsUiState> = _uiState.asStateFlow()

    private var fetchJob: Job? = null
    private var noticeJob: Job? = null

    fun onPaneVisible() {
        val hasPerm = repository.hasContactsPermission()
        val cachedFiltered = repository.filterLocally(
            repository.loadCachedUsers(),
            _uiState.value.activeTab,
            _uiState.value.searchQuery
        )
        _uiState.update {
            it.copy(
                users = cachedFiltered,
                showContactsNotice = !hasPerm && !repository.isPermissionNoticeDismissed()
            )
        }
        if (hasPerm) {
            repository.syncHashedDeviceContactsInBackground()
        }
        refreshContacts(showSkeleton = cachedFiltered.isEmpty())
    }

    fun selectTab(tab: ContactsTab) {
        val cachedFiltered = repository.filterLocally(
            repository.loadCachedUsers(),
            tab,
            _uiState.value.searchQuery
        )
        _uiState.update { it.copy(activeTab = tab, users = cachedFiltered) }
        refreshContacts(showSkeleton = cachedFiltered.isEmpty())
    }

    fun onSearchQueryChanged(query: String) {
        val cachedFiltered = repository.filterLocally(
            repository.loadCachedUsers(),
            _uiState.value.activeTab,
            query
        )
        _uiState.update { it.copy(searchQuery = query, users = cachedFiltered) }
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            delay(250L)
            loadFromBackend(showSkeleton = _uiState.value.users.isEmpty())
        }
    }

    fun refreshContacts(showSkeleton: Boolean = true) {
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            loadFromBackend(showSkeleton = showSkeleton)
        }
    }

    private suspend fun loadFromBackend(showSkeleton: Boolean) {
        val tab = _uiState.value.activeTab
        val query = _uiState.value.searchQuery
        if (showSkeleton) {
            _uiState.update { it.copy(isLoading = true) }
        }
        when (val res = repository.fetchDiscoverUsers(tab, query)) {
            is TelefamAuthResult.Success -> {
                _uiState.update {
                    it.copy(
                        users = repository.filterLocally(res.data, tab, query),
                        isLoading = false
                    )
                }
            }
            is TelefamAuthResult.Failure -> {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun toggleFollow(user: DiscoverUser) {
        val optimisticNext = when (user.relationshipState) {
            RelationshipState.NONE -> RelationshipState.FOLLOWING
            RelationshipState.FOLLOW_BACK -> RelationshipState.FRIENDS
            RelationshipState.FOLLOWING -> RelationshipState.NONE
            RelationshipState.FRIENDS -> RelationshipState.FOLLOW_BACK
        }
        _uiState.update { state ->
            state.copy(
                users = state.users.map {
                    if (it.userId == user.userId) it.copy(relationshipState = optimisticNext) else it
                }
            )
        }
        viewModelScope.launch {
            val outcome = repository.toggleFollowOfflineFirst(user)
            _uiState.update { state ->
                state.copy(
                    users = state.users.map {
                        if (it.userId == user.userId) it.copy(relationshipState = outcome.resolvedState) else it
                    }
                )
            }
            if (outcome.rateLimited) {
                showTemporaryNotice("Too many requests. Please wait before trying again.")
            }
        }
    }

    private fun showTemporaryNotice(message: String) {
        noticeJob?.cancel()
        _uiState.update { it.copy(noticeMessage = message) }
        noticeJob = viewModelScope.launch {
            delay(2200L)
            _uiState.update { it.copy(noticeMessage = null) }
        }
    }

    fun onContactsPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(showContactsNotice = false) }
        if (granted) {
            repository.syncHashedDeviceContactsInBackground()
            refreshContacts(showSkeleton = _uiState.value.users.isEmpty())
        } else {
            repository.dismissPermissionNotice()
        }
    }

    fun dismissContactsNotice() {
        repository.dismissPermissionNotice()
        _uiState.update { it.copy(showContactsNotice = false) }
    }

    class Factory(private val repository: TelefamContactsRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TelefamContactsViewModel(repository) as T
        }
    }
}
