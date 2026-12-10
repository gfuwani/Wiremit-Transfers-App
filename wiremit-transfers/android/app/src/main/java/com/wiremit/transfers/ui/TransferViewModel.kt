package com.wiremit.transfers.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.wiremit.transfers.data.CustomerDto
import com.wiremit.transfers.data.RecipientDto
import com.wiremit.transfers.data.RetrofitTransferRepository
import com.wiremit.transfers.data.TransferDataSource
import com.wiremit.transfers.data.TransferDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset

data class TransfersUiState(
    val isHealthy: Boolean? = null,
    val isLoading: Boolean = false,
    val customers: List<CustomerDto> = emptyList(),
    val selectedCustomer: CustomerDto? = null,
    val recipients: List<RecipientDto> = emptyList(),
    val transfers: List<TransferDto> = emptyList(),
    val selectedStatusFilter: String? = null,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val inspectedTransfer: TransferDto? = null
) {
    val summary: Summary
        get() {
            val monthStart = YearMonth.now()
                .atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant()
            var sum = BigDecimal.ZERO
            var count = 0
            var pending = 0
            for (t in transfers) {
                val instant = runCatching { Instant.parse(t.createdAt) }.getOrNull() ?: continue
                if (!instant.isBefore(monthStart)) {
                    sum = sum.add(t.total)
                    count++
                }
                if (t.status == "PENDING") pending++
            }
            return Summary(sum, count, pending)
        }

    data class Summary(
        val totalThisMonth: BigDecimal,
        val transferCountThisMonth: Int,
        val pendingCount: Int
    )
}

class TransferViewModel(
    private val repository: TransferDataSource = RetrofitTransferRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(TransfersUiState())
    val uiState: StateFlow<TransfersUiState> = _uiState.asStateFlow()

    fun currentBaseUrl(): String = repository.currentBaseUrl()

    fun updateBaseUrl(url: String) {
        repository.updateBaseUrl(url)
        loadInitialData()
    }

    fun loadInitialData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val healthy = repository.checkHealth().getOrDefault(false)
            _uiState.update { it.copy(isHealthy = healthy) }

            repository.listCustomers()
                .onSuccess { customers ->
                    val active = _uiState.value.selectedCustomer
                        ?.let { prev -> customers.firstOrNull { it.id == prev.id } }
                        ?: customers.firstOrNull()
                    _uiState.update {
                        it.copy(customers = customers, selectedCustomer = active, isLoading = false)
                    }
                    if (active != null) loadCustomerData(active.id, _uiState.value.selectedStatusFilter)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isHealthy = false,
                            errorMessage = err.message ?: "Failed to load customers"
                        )
                    }
                }
        }
    }

    fun selectCustomer(customer: CustomerDto) {
        _uiState.update { it.copy(selectedCustomer = customer, errorMessage = null) }
        viewModelScope.launch {
            loadCustomerData(customer.id, _uiState.value.selectedStatusFilter)
        }
    }

    fun setStatusFilter(status: String?) {
        _uiState.update { it.copy(selectedStatusFilter = status, errorMessage = null) }
        val customerId = _uiState.value.selectedCustomer?.id ?: return
        viewModelScope.launch { loadTransfersOnly(customerId, status) }
    }

    fun refresh() {
        val customerId = _uiState.value.selectedCustomer?.id
        if (customerId == null) { loadInitialData(); return }
        viewModelScope.launch {
            val healthy = repository.checkHealth().getOrDefault(false)
            _uiState.update { it.copy(isHealthy = healthy) }
            loadCustomerData(customerId, _uiState.value.selectedStatusFilter)
        }
    }

    fun inspectTransfer(transferId: Long) {
        viewModelScope.launch {
            repository.getTransfer(transferId)
                .onSuccess { dto -> _uiState.update { it.copy(inspectedTransfer = dto) } }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Could not load transfer") }
                }
        }
    }

    fun clearInspectedTransfer() { _uiState.update { it.copy(inspectedTransfer = null) } }

    fun clearError() { _uiState.update { it.copy(errorMessage = null) } }

    fun createCustomer(
        fullName: String,
        email: String,
        phone: String,
        onSuccess: (CustomerDto) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            repository.createCustomer(fullName, email, phone)
                .onSuccess { created ->
                    _uiState.update { state ->
                        state.copy(
                            customers = (state.customers + created).sortedBy { it.id },
                            selectedCustomer = created,
                            snackbarMessage = "Added ${created.fullName}"
                        )
                    }
                    onSuccess(created)
                    loadCustomerData(created.id, null)
                }
                .onFailure { err -> onError(err.message ?: "Failed to create customer") }
        }
    }

    fun createRecipient(
        fullName: String,
        phoneOrAccount: String,
        country: String,
        onSuccess: (RecipientDto) -> Unit,
        onError: (String) -> Unit
    ) {
        val customerId = _uiState.value.selectedCustomer?.id ?: run {
            onError("Select a customer first"); return
        }
        viewModelScope.launch {
            repository.createRecipient(customerId, fullName, phoneOrAccount, country)
                .onSuccess { created ->
                    _uiState.update { state ->
                        state.copy(
                            recipients = state.recipients + created,
                            snackbarMessage = "Added ${created.fullName}"
                        )
                    }
                    onSuccess(created)
                }
                .onFailure { err -> onError(err.message ?: "Failed to add recipient") }
        }
    }

    fun createTransfer(
        recipientId: Long,
        amount: BigDecimal,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val customerId = _uiState.value.selectedCustomer?.id ?: run {
            onError("No customer selected"); return
        }
        viewModelScope.launch {
            repository.createTransfer(customerId, recipientId, amount)
                .onSuccess { created ->
                    _uiState.update {
                        it.copy(snackbarMessage = "Transfer #${created.id} created (Total $${created.total.setScale(2)})")
                    }
                    loadTransfersOnly(customerId, _uiState.value.selectedStatusFilter)
                    onSuccess()
                }
                .onFailure { err -> onError(err.message ?: "Failed to create transfer") }
        }
    }

    fun cancelTransfer(transferId: Long) {
        val customerId = _uiState.value.selectedCustomer?.id ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            repository.cancelTransfer(transferId)
                .onSuccess {
                    _uiState.update { it.copy(snackbarMessage = "Transfer #$transferId cancelled") }
                    loadTransfersOnly(customerId, _uiState.value.selectedStatusFilter)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Failed to cancel transfer"
                        )
                    }
                }
        }
    }

    fun consumeSnackbar() { _uiState.update { it.copy(snackbarMessage = null) } }

    private suspend fun loadCustomerData(customerId: Long, statusFilter: String?) {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        val recipients = repository.listRecipients(customerId).getOrDefault(emptyList())
        repository.listTransfers(customerId, statusFilter)
            .onSuccess { transfers ->
                _uiState.update {
                    it.copy(isLoading = false, recipients = recipients, transfers = transfers)
                }
            }
            .onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        recipients = recipients,
                        errorMessage = err.message ?: "Failed to load transfers"
                    )
                }
            }
    }

    private suspend fun loadTransfersOnly(customerId: Long, statusFilter: String?) {
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        repository.listTransfers(customerId, statusFilter)
            .onSuccess { transfers ->
                _uiState.update { it.copy(isLoading = false, transfers = transfers) }
            }
            .onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = err.message ?: "Failed to load transfers")
                }
            }
    }

    class Factory(private val repository: TransferDataSource) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            TransferViewModel(repository) as T
    }
}