package com.institute.app.data.network

import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*

// ── Change this to your PC's IP address ──────────────────────
const val BASE_URL = "http://192.168.1.7:3000/"
// ── Data models ───────────────────────────────────────────────
data class LoginRequest(val email: String, val password: String)
data class LoginResponse(val token: String, val role: String, val name: String)
data class FcmTokenRequest(val token: String)
data class MessageRequest(val text: String, val targetStudentIds: List<String>?)

// ── API interface ─────────────────────────────────────────────
interface ApiService {

    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    @POST("api/fcm-token")
    suspend fun registerFCMToken(
        @Header("Authorization") token: String,
        @Body body: FcmTokenRequest
    ): Map<String, Any>

    @GET("api/attendance")
    suspend fun getAttendance(
        @Header("Authorization") token: String,
        @Query("date") date: String? = null
    ): List<Map<String, Any>>

    @GET("api/sos")
    suspend fun getSosAlerts(
        @Header("Authorization") token: String
    ): List<Map<String, Any>>

    @POST("api/messages/broadcast")
    suspend fun broadcastMessage(
        @Header("Authorization") token: String,
        @Body body: MessageRequest
    ): Map<String, Any>

    @GET("api/geofence")
    suspend fun getGeofenceZones(
        @Header("Authorization") token: String
    ): List<Map<String, Any>>
}

// ── Singleton client ──────────────────────────────────────────
object ApiClient {
    val instance: ApiService by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
        val client = OkHttpClient.Builder()
            .addInterceptor(logging)
            .build()

        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}