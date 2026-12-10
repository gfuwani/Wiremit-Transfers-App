package com.wiremit.transfers

import com.wiremit.transfers.data.CustomerDto
import com.wiremit.transfers.data.RecipientDto
import com.wiremit.transfers.data.TransferDataSource
import com.wiremit.transfers.data.TransferDto
import com.wiremit.transfers.domain.FeeCalculator
import com.wiremit.transfers.ui.TransferViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class TransferViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun loads_customers_creates_transfer_and_cancels_pending_transfer() = runTest {
        val fakeRepo = FakeTransferDataSource()
        val vm = TransferViewModel(fakeRepo)

        vm.loadInitialData()
        advanceUntilIdle()

        assertEquals(true, vm.uiState.value.isHealthy)
        assertEquals("Tendai Moyo", vm.uiState.value.selectedCustomer?.fullName)
        assertEquals(1, vm.uiState.value.transfers.size)

        var createdOk = false
        vm.createTransfer(
            recipientId = 1L,
            amount = BigDecimal("100.00"),
            onSuccess = { createdOk = true },
            onError = {}
        )
        advanceUntilIdle()

        assertTrue(createdOk)
        assertEquals(2, vm.uiState.value.transfers.size)
        val created = vm.uiState.value.transfers.first()
        assertEquals("PENDING", created.status)
        assertEquals(BigDecimal("3.00"), created.fee)

        vm.cancelTransfer(created.id)
        advanceUntilIdle()

        val cancelled = vm.uiState.value.transfers.first { it.id == created.id }
        assertEquals("CANCELLED", cancelled.status)
    }

    private class FakeTransferDataSource : TransferDataSource {
        private var url = "http://10.0.2.2:8080/"
        private val customers = listOf(
            CustomerDto(1L, "Tendai Moyo", "tendai@example.com", "+263771000001")
        )
        private val recipients = listOf(
            RecipientDto(1L, 1L, "Nyasha Moyo", "+263771900101", "Zimbabwe")
        )
        private val transfers = mutableListOf(
            TransferDto(
                id = 1L,
                customerId = 1L,
                customerName = "Tendai Moyo",
                recipientId = 1L,
                recipientName = "Nyasha Moyo",
                amount = BigDecimal("50.00"),
                fee = BigDecimal("2.00"),
                total = BigDecimal("52.00"),
                status = "PAID",
                createdAt = "2026-12-08T10:00:00Z"
            )
        )

        override suspend fun checkHealth(): Result<Boolean> = Result.success(true)
        override suspend fun listCustomers(): Result<List<CustomerDto>> = Result.success(customers)
        override suspend fun listRecipients(customerId: Long): Result<List<RecipientDto>> =
            Result.success(recipients.filter { it.customerId == customerId })

        override suspend fun listTransfers(customerId: Long, statusFilter: String?): Result<List<TransferDto>> =
            Result.success(
                transfers
                    .filter { it.customerId == customerId && (statusFilter == null || it.status == statusFilter) }
                    .sortedByDescending { it.id }
            )

        override suspend fun getTransfer(transferId: Long): Result<TransferDto> =
            transfers.firstOrNull { it.id == transferId }?.let { Result.success(it) }
                ?: Result.failure(Exception("Not found"))

        override suspend fun createTransfer(
            customerId: Long,
            recipientId: Long,
            amount: BigDecimal
        ): Result<TransferDto> {
            val fee = FeeCalculator.calculateFee(amount)
            val total = amount.add(fee)
            val dto = TransferDto(
                id = (transfers.maxOfOrNull { it.id } ?: 0L) + 1L,
                customerId = customerId,
                customerName = "Tendai Moyo",
                recipientId = recipientId,
                recipientName = "Nyasha Moyo",
                amount = amount.setScale(2),
                fee = fee,
                total = total,
                status = "PENDING",
                createdAt = "2026-12-08T12:00:00Z"
            )
            transfers.add(dto)
            return Result.success(dto)
        }

        override suspend fun cancelTransfer(transferId: Long): Result<TransferDto> {
            val idx = transfers.indexOfFirst { it.id == transferId }
            if (idx < 0) return Result.failure(Exception("Not found"))
            val current = transfers[idx]
            if (current.status != "PENDING") return Result.failure(Exception("Not PENDING"))
            val updated = current.copy(status = "CANCELLED")
            transfers[idx] = updated
            return Result.success(updated)
        }

        override fun updateBaseUrl(newUrl: String) { url = newUrl }
        override fun currentBaseUrl(): String = url
    }
}
