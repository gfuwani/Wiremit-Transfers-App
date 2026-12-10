package com.wiremit.transfers.data

import com.google.gson.Gson
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.math.BigDecimal
import java.util.concurrent.TimeUnit

interface TransferDataSource {
    suspend fun checkHealth(): Result<Boolean>
    suspend fun listCustomers(): Result<List<CustomerDto>>
    suspend fun createCustomer(fullName: String, email: String, phone: String): Result<CustomerDto>
    suspend fun listRecipients(customerId: Long): Result<List<RecipientDto>>
    suspend fun createRecipient(
        customerId: Long,
        fullName: String,
        phoneOrAccount: String,
        country: String
    ): Result<RecipientDto>
    suspend fun listTransfers(customerId: Long, statusFilter: String?): Result<List<TransferDto>>
    suspend fun getTransfer(transferId: Long): Result<TransferDto>
    suspend fun createTransfer(customerId: Long, recipientId: Long, amount: BigDecimal): Result<TransferDto>
    suspend fun cancelTransfer(transferId: Long): Result<TransferDto>
    fun updateBaseUrl(newUrl: String)
    fun currentBaseUrl(): String
}

class RetrofitTransferRepository(
    initialBaseUrl: String = "http://10.0.2.2:8080/"
) : TransferDataSource {

    private val gson = Gson()
    private var baseUrl: String = normalizeBaseUrl(initialBaseUrl)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var service: WiremitApiService = buildService(baseUrl)

    override fun currentBaseUrl(): String = baseUrl

    override fun updateBaseUrl(newUrl: String) {
        baseUrl = normalizeBaseUrl(newUrl)
        service = buildService(baseUrl)
    }

    private fun normalizeBaseUrl(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }

    private fun buildService(url: String): WiremitApiService =
        Retrofit.Builder()
            .baseUrl(url)
            .client(httpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(WiremitApiService::class.java)

    override suspend fun checkHealth(): Result<Boolean> = safeCall {
        val response = service.getHealth()
        response.isSuccessful && response.body()?.status == "ok"
    }

    override suspend fun listCustomers(): Result<List<CustomerDto>> =
        safeResponse { service.getCustomers() }

    override suspend fun createCustomer(
        fullName: String, email: String, phone: String
    ): Result<CustomerDto> = safeResponse {
        service.createCustomer(CreateCustomerBody(fullName, email, phone))
    }

    override suspend fun listRecipients(customerId: Long): Result<List<RecipientDto>> =
        safeResponse { service.getRecipients(customerId) }

    override suspend fun createRecipient(
        customerId: Long, fullName: String, phoneOrAccount: String, country: String
    ): Result<RecipientDto> = safeResponse {
        service.createRecipient(customerId, CreateRecipientBody(fullName, phoneOrAccount, country))
    }

    override suspend fun listTransfers(
        customerId: Long, statusFilter: String?
    ): Result<List<TransferDto>> = safeResponse {
        service.getCustomerTransfers(customerId, statusFilter)
    }

    override suspend fun getTransfer(transferId: Long): Result<TransferDto> =
        safeResponse { service.getTransfer(transferId) }

    override suspend fun createTransfer(
        customerId: Long, recipientId: Long, amount: BigDecimal
    ): Result<TransferDto> = safeResponse {
        service.createTransfer(CreateTransferBody(customerId, recipientId, amount))
    }

    override suspend fun cancelTransfer(transferId: Long): Result<TransferDto> =
        safeResponse { service.cancelTransfer(transferId) }

    private suspend fun <T> safeCall(block: suspend () -> T): Result<T> =
        try { Result.success(block()) }
        catch (e: Exception) { Result.failure(Exception(e.message ?: "Network error")) }

    private suspend fun <T> safeResponse(call: suspend () -> Response<T>): Result<T> {
        return try {
            val response = call()
            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) Result.success(body)
                else Result.failure(Exception("Empty response from server"))
            } else {
                val rawErr = response.errorBody()?.string()
                val parsedMsg = try {
                    gson.fromJson(rawErr, ErrorDto::class.java)?.error
                } catch (_: Exception) { null }
                Result.failure(Exception(parsedMsg ?: "Request failed (${response.code()})"))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Unable to reach server: ${e.message ?: "network error"}"))
        }
    }
}