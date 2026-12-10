package com.wiremit.domain

import java.math.BigDecimal

enum class TransferStatus {
    PENDING, PAID, FAILED, CANCELLED;

    companion object {
        fun fromStringOrNull(value: String): TransferStatus? =
            entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
    }
}

data class CreateTransferRequest(
    val customerId: Long? = null,
    val recipientId: Long? = null,
    val amount: BigDecimal? = null
)

data class CreateCustomerRequest(
    val fullName: String? = null,
    val email: String? = null,
    val phone: String? = null
)

data class CreateRecipientRequest(
    val fullName: String? = null,
    val phoneOrAccount: String? = null,
    val country: String? = null
)

data class TransferResponse(
    val id: Long,
    val customerId: Long,
    val customerName: String,
    val recipientId: Long,
    val recipientName: String,
    val amount: BigDecimal,
    val fee: BigDecimal,
    val total: BigDecimal,
    val status: String,
    val createdAt: String
)

data class CustomerResponse(
    val id: Long,
    val fullName: String,
    val email: String,
    val phone: String
)

data class RecipientResponse(
    val id: Long,
    val customerId: Long,
    val fullName: String,
    val phoneOrAccount: String,
    val country: String
)

data class HealthResponse(
    val status: String,
    val message: String? = null
)

data class ErrorResponse(
    val error: String
)