package com.finance.token.model

import com.fasterxml.jackson.annotation.JsonProperty
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * Standardized error response model for the token service.
 * 
 * This provides consistent error reporting across all endpoints and processors.
 */
data class ErrorResponse(
    @JsonProperty("error")
    val error: String,
    
    @JsonProperty("errorDescription")
    val errorDescription: String,
    
    @JsonProperty("timestamp")
    val timestamp: String = Instant.now().toString(),
    
    @JsonProperty("requestId")
    val requestId: String? = null,
    
    @JsonProperty("details")
    val details: Map<String, Any>? = null
) {
    companion object {
        fun invalidRequest(description: String, requestId: String? = null): ErrorResponse {
            return ErrorResponse(
                error = "invalid_request",
                errorDescription = description,
                requestId = requestId
            )
        }
        
        fun authenticationFailed(description: String = "Authentication failed", requestId: String? = null): ErrorResponse {
            return ErrorResponse(
                error = "authentication_failed",
                errorDescription = description,
                requestId = requestId
            )
        }
        
        fun serviceUnavailable(service: String, requestId: String? = null): ErrorResponse {
            return ErrorResponse(
                error = "service_unavailable",
                errorDescription = "The $service is currently unavailable",
                requestId = requestId
            )
        }
        
        fun internalError(description: String = "An internal error occurred", requestId: String? = null): ErrorResponse {
            return ErrorResponse(
                error = "internal_error",
                errorDescription = description,
                requestId = requestId
            )
        }
        
        fun tokenExchangeFailed(description: String = "Failed to exchange authorization code for token", requestId: String? = null): ErrorResponse {
            return ErrorResponse(
                error = "token_exchange_failed",
                errorDescription = description,
                requestId = requestId
            )
        }
    }
}
