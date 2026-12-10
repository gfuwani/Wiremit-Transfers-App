package com.wiremit.routes

import com.wiremit.domain.CreateCustomerRequest
import com.wiremit.domain.CreateRecipientRequest
import com.wiremit.domain.CreateTransferRequest
import com.wiremit.domain.ErrorResponse
import com.wiremit.domain.FeeCalculator
import com.wiremit.domain.TransferStatus
import com.wiremit.repository.CancelTransferResult
import com.wiremit.repository.DuplicateCustomerEmailException
import com.wiremit.repository.TransferRepository
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import java.math.RoundingMode

private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")

fun Route.transferRoutes(repository: TransferRepository) {

    post("/transfers") {
        val request = call.receive<CreateTransferRequest>()

        val customerId = request.customerId
        if (customerId == null || customerId <= 0) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("customerId must be a positive integer"))
            return@post
        }

        val recipientId = request.recipientId
        if (recipientId == null || recipientId <= 0) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("recipientId must be a positive integer"))
            return@post
        }

        val rawAmount = request.amount
        if (rawAmount == null) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("amount is required"))
            return@post
        }

        try {
            FeeCalculator.validateAmount(rawAmount)
        } catch (ex: IllegalArgumentException) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse(ex.message ?: "Invalid amount"))
            return@post
        }

        if (!repository.customerExists(customerId)) {
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse("Customer with id $customerId does not exist")
            )
            return@post
        }

        if (!repository.recipientBelongsToCustomer(recipientId, customerId)) {
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse("Recipient $recipientId does not exist or does not belong to customer $customerId")
            )
            return@post
        }

        val amount = rawAmount.setScale(2, RoundingMode.HALF_UP)
        val fee = FeeCalculator.calculateFee(amount)
        val total = amount.add(fee).setScale(2, RoundingMode.HALF_UP)

        val created = repository.createTransfer(
            customerId = customerId,
            recipientId = recipientId,
            amount = amount,
            fee = fee,
            total = total
        )
        call.respond(HttpStatusCode.Created, created)
    }

    get("/transfers/{id}") {
        val id = call.parameters["id"]?.toLongOrNull()
        if (id == null || id <= 0) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid transfer id"))
            return@get
        }
        val transfer = repository.findTransferById(id)
        if (transfer == null) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("Transfer $id not found"))
            return@get
        }
        call.respond(HttpStatusCode.OK, transfer)
    }

    patch("/transfers/{id}/cancel") {
        val id = call.parameters["id"]?.toLongOrNull()
        if (id == null || id <= 0) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid transfer id"))
            return@patch
        }
        when (val result = repository.cancelTransfer(id)) {
            is CancelTransferResult.Cancelled -> call.respond(HttpStatusCode.OK, result.transfer)
            is CancelTransferResult.NotFound ->
                call.respond(HttpStatusCode.NotFound, ErrorResponse("Transfer $id not found"))
            is CancelTransferResult.NotPending ->
                call.respond(
                    HttpStatusCode.Conflict,
                    ErrorResponse("Transfer $id cannot be cancelled because its status is ${result.currentStatus}")
                )
        }
    }

    get("/customers/{id}/transfers") {
        val customerId = call.parameters["id"]?.toLongOrNull()
        if (customerId == null || customerId <= 0) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid customer id"))
            return@get
        }
        if (!repository.customerExists(customerId)) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("Customer $customerId not found"))
            return@get
        }

        val statusParam = call.request.queryParameters["status"]?.takeIf { it.isNotBlank() }
        val statusFilter = if (statusParam != null) {
            TransferStatus.fromStringOrNull(statusParam) ?: run {
                call.respond(
                    HttpStatusCode.BadRequest,
                    ErrorResponse(
                        "Invalid status '$statusParam'. Allowed values: ${TransferStatus.entries.joinToString()}"
                    )
                )
                return@get
            }
        } else null

        val transfers = repository.listCustomerTransfers(customerId, statusFilter)
        call.respond(HttpStatusCode.OK, transfers)
    }

    // --- New: create a customer ---
    post("/customers") {
        val request = call.receive<CreateCustomerRequest>()

        val fullName = request.fullName?.trim().orEmpty()
        val email = request.email?.trim()?.lowercase().orEmpty()
        val phone = request.phone?.trim().orEmpty()

        if (fullName.isBlank() || email.isBlank() || phone.isBlank()) {
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse("fullName, email and phone are all required")
            )
            return@post
        }
        if (!EMAIL_REGEX.matches(email)) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("Email is not a valid address"))
            return@post
        }

        try {
            val created = repository.createCustomer(fullName, email, phone)
            call.respond(HttpStatusCode.Created, created)
        } catch (e: DuplicateCustomerEmailException) {
            call.respond(
                HttpStatusCode.Conflict,
                ErrorResponse("A customer with email ${e.email} already exists")
            )
        }
    }

    // --- New: add a recipient to a customer ---
    post("/customers/{id}/recipients") {
        val customerId = call.parameters["id"]?.toLongOrNull()
        if (customerId == null || customerId <= 0) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid customer id"))
            return@post
        }
        if (!repository.customerExists(customerId)) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("Customer $customerId not found"))
            return@post
        }

        val request = call.receive<CreateRecipientRequest>()
        val fullName = request.fullName?.trim().orEmpty()
        val phoneOrAccount = request.phoneOrAccount?.trim().orEmpty()
        val country = request.country?.trim()?.takeIf { it.isNotBlank() } ?: "Zimbabwe"

        if (fullName.isBlank() || phoneOrAccount.isBlank()) {
            call.respond(
                HttpStatusCode.BadRequest,
                ErrorResponse("fullName and phoneOrAccount are required")
            )
            return@post
        }

        val created = repository.createRecipient(customerId, fullName, phoneOrAccount, country)
        call.respond(HttpStatusCode.Created, created)
    }

    get("/customers") {
        call.respond(HttpStatusCode.OK, repository.listCustomers())
    }

    get("/customers/{id}/recipients") {
        val customerId = call.parameters["id"]?.toLongOrNull()
        if (customerId == null || customerId <= 0) {
            call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid customer id"))
            return@get
        }
        if (!repository.customerExists(customerId)) {
            call.respond(HttpStatusCode.NotFound, ErrorResponse("Customer $customerId not found"))
            return@get
        }
        call.respond(HttpStatusCode.OK, repository.listRecipientsForCustomer(customerId))
    }
}