package com.example.core.network

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ConnectGeminiKeyRequest(
    val apiKey: String,
    val preferredModel: String
)

@JsonClass(generateAdapter = true)
data class GeminiConnectionResponse(
    val status: String,
    val connected: Boolean,
    val keyLast4: String? = null,
    val selectedModel: String? = null,
    val validatedAtEpochMs: Long? = null,
    val message: String? = null,
    val errorCode: String? = null
)

@JsonClass(generateAdapter = true)
data class TestGeminiConnectionRequest(
    val model: String
)

@JsonClass(generateAdapter = true)
data class ApiErrorResponse(
    val errorCode: String? = null,
    val message: String? = null
)
