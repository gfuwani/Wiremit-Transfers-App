package com.wiremit.transfers.data

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface WiremitApiService {

    @GET("health")
    suspend fun getHealth(): Response<HealthDto>

    @GET("customers")
    suspend fun getCustomers(): Response<List<CustomerDto>>

    @POST("customers")
    suspend fun createCustomer(@Body body: CreateCustomerBody): Response<CustomerDto>

    @GET("customers/{id}/recipients")
    suspend fun getRecipients(@Path("id") customerId: Long): Response<List<RecipientDto>>

    @POST("customers/{id}/recipients")
    suspend fun createRecipient(
        @Path("id") customerId: Long,
        @Body body: CreateRecipientBody
    ): Response<RecipientDto>

    @GET("customers/{id}/transfers")
    suspend fun getCustomerTransfers(
        @Path("id") customerId: Long,
        @Query("status") status: String? = null
    ): Response<List<TransferDto>>

    @GET("transfers/{id}")
    suspend fun getTransfer(@Path("id") transferId: Long): Response<TransferDto>

    @POST("transfers")
    suspend fun createTransfer(@Body body: CreateTransferBody): Response<TransferDto>

    @PATCH("transfers/{id}/cancel")
    suspend fun cancelTransfer(@Path("id") transferId: Long): Response<TransferDto>
}