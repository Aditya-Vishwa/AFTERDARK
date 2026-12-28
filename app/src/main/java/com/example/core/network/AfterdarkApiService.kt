package com.example.core.network

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * Contract for the Afterdark Cloud Run backend (see /backend/src/index.js).
 * Every request is authenticated with the caller's Firebase ID token.
 */
interface AfterdarkApiService {
    @POST("v1/gemini/connect")
    suspend fun connectGeminiKey(
        @Header("Authorization") bearerToken: String,
        @Body request: ConnectGeminiKeyRequest
    ): Response<GeminiConnectionResponse>

    @GET("v1/gemini/status")
    suspend fun getGeminiStatus(
        @Header("Authorization") bearerToken: String
    ): Response<GeminiConnectionResponse>

    @POST("v1/gemini/test")
    suspend fun testGeminiConnection(
        @Header("Authorization") bearerToken: String,
        @Body request: TestGeminiConnectionRequest
    ): Response<GeminiConnectionResponse>

    @DELETE("v1/gemini/disconnect")
    suspend fun disconnectGeminiKey(
        @Header("Authorization") bearerToken: String
    ): Response<GeminiConnectionResponse>
}
