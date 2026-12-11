package com.fidluc.moneymanager.feature.settings

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fidluc.moneymanager.core.data.portability.ArchiveLoadedData
import com.fidluc.moneymanager.core.data.portability.ArchiveTransactionRow
import com.fidluc.moneymanager.core.data.portability.FiscalYearArchiveEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

@Immutable
data class AuditArchiveStatusUiState(
    val isLoading: Boolean = true,
    val needsPassword: Boolean = false,
    val errorMessage: String? = null
)

@OptIn(FlowPreview::class)
class AuditArchiveViewModel(
    private val appContext: Context,
    private val uriString: String
) : ViewModel() {

    private val _statusState = MutableStateFlow(AuditArchiveStatusUiState(isLoading = true))
    val statusState: StateFlow<AuditArchiveStatusUiState> = _statusState.asStateFlow()

    private val _archiveData = MutableStateFlow<ArchiveLoadedData?>(null)
    val archiveData: StateFlow<ArchiveLoadedData?> = _archiveData.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _userMessage = MutableStateFlow<String?>(null)
    val userMessage: StateFlow<String?> = _userMessage.asStateFlow()

    val filteredTransactions: StateFlow<List<ArchiveTransactionRow>> = combine(
        _archiveData,
        _searchQuery.debounce(250L.milliseconds).distinctUntilChanged()
    ) { data, query ->
        val all = data?.transactions ?: emptyList()
        val q = query.trim()
        if (q.isBlank()) all
        else all.filter {
            it.description.contains(q, ignoreCase = true) ||
                    it.routingLabel.contains(q, ignoreCase = true)
        }
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    init {
        loadArchive(password = null)
    }

    fun loadArchive(password: String?) {
        viewModelScope.launch {
            _statusState.value = AuditArchiveStatusUiState(isLoading = true)
            try {
                val uri = uriString.toUri()
                val inputStream = appContext.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Cannot open selected archive file.")
                val loaded = inputStream.use { stream ->
                    FiscalYearArchiveEngine.loadArchiveForReadOnlyView(
                        context = appContext,
                        inputStream = stream,
                        password = password
                    )
                }
                _archiveData.value = loaded
                _statusState.value = AuditArchiveStatusUiState(isLoading = false)
            } catch (e: Exception) {
                if (e.message == "ENCRYPTED_PASSWORD_REQUIRED") {
                    _statusState.value = AuditArchiveStatusUiState(
                        isLoading = false,
                        needsPassword = true
                    )
                } else {
                    _statusState.value = AuditArchiveStatusUiState(
                        isLoading = false,
                        needsPassword = password != null,
                        errorMessage = e.message ?: "Failed to open archive."
                    )
                }
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun exportCsv(destinationUri: Uri) {
        val data = _archiveData.value ?: return
        viewModelScope.launch {
            try {
                val out = appContext.contentResolver.openOutputStream(destinationUri)
                    ?: throw IllegalStateException("Unable to open CSV destination.")
                out.use { stream ->
                    FiscalYearArchiveEngine.exportLoadedArchiveToCsv(data, stream)
                }
                _userMessage.value = "Archive exported to CSV."
            } catch (e: Exception) {
                _userMessage.value = e.message ?: "CSV export failed."
            }
        }
    }

    fun clearMessage() {
        _userMessage.value = null
    }

    override fun onCleared() {
        FiscalYearArchiveEngine.cleanupReadOnlyTempFiles(appContext)
    }

    companion object {
        fun Factory(appContext: Context, uriString: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    AuditArchiveViewModel(
                        appContext = appContext.applicationContext,
                        uriString = uriString
                    )
                }
            }
    }
}
