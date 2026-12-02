package com.example.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

interface DotPhpApiService {
    @POST("device/auth")
    suspend fun authenticateDevice(
        @Body request: DeviceAuthRequest
    ): Response<DeviceAuthResponse>

    @POST("device/heartbeat")
    suspend fun sendHeartbeat(
        @Body request: HeartbeatRequest
    ): Response<HeartbeatResponse>

    @GET("sms/pending")
    suspend fun fetchPendingJobs(
        @Query("device_id") deviceId: String,
        @Query("limit") limit: Int = 20
    ): Response<PendingJobsResponse>

    @POST("sms/result")
    suspend fun submitSmsResult(
        @Body request: SmsResultRequest
    ): Response<SmsResultResponse>
}
