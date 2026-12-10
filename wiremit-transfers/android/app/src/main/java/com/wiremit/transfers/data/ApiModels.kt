package com.wiremit.transfers.data

import java.math.BigDecimal

data class CustomerDto(
    val id: Long,
    val fullName: String,
    val email: String,
    val phone: String
)

data class RecipientDto(
    val id: Long,
    val customerId: Long,
    val fullName: String,
    val phoneOrAccount: String,
    val country: String
)

data class TransferDto(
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

data class CreateTransferBody(
    val customerId: Long,
    val recipientId: Long,
    val amount: BigDecimal
)

data class CreateCustomerBody(
    val fullName: String,
    val email: String,
    val phone: String
)

data class CreateRecipientBody(
    val fullName: String,
    val phoneOrAccount: String,
    val country: String
)

data class HealthDto(
    val status: String,
    val message: String? = null
)

data class ErrorDto(
    val error: String? = null
)