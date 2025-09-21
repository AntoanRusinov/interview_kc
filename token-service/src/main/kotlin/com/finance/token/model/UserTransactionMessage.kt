package com.finance.token.model

import com.fasterxml.jackson.annotation.JsonFormat
import com.fasterxml.jackson.annotation.JsonProperty
import java.time.Instant

/**
 * Kafka message model for user transaction data.
 * 
 * This represents the message structure published to the Kafka topic
 * containing user information and their transaction data.
 */
data class UserTransactionMessage(
    @JsonProperty("messageId")
    val messageId: String,
    
    @JsonProperty("timestamp")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    val timestamp: Instant,
    
    @JsonProperty("userInfo")
    val userInfo: UserInfo,
    
    @JsonProperty("transactionData")
    val transactionData: TransactionData,
    
    @JsonProperty("metadata")
    val metadata: MessageMetadata
) {
    companion object {
        fun create(
            userId: String,
            userEmail: String?,
            preferredUsername: String?,
            transactionResponse: Any,
            requestId: String
        ): UserTransactionMessage {
            return UserTransactionMessage(
                messageId = generateMessageId(),
                timestamp = Instant.now(),
                userInfo = UserInfo(
                    userId = userId,
                    email = userEmail,
                    preferredUsername = preferredUsername
                ),
                transactionData = TransactionData(
                    source = "transactions-service",
                    data = transactionResponse
                ),
                metadata = MessageMetadata(
                    requestId = requestId,
                    serviceVersion = "1.0.0",
                    processingTime = Instant.now()
                )
            )
        }
        
        private fun generateMessageId(): String {
            return "msg-${System.currentTimeMillis()}-${(1000..9999).random()}"
        }
    }
}

/**
 * User information extracted from JWT token.
 */
data class UserInfo(
    @JsonProperty("userId")
    val userId: String,
    
    @JsonProperty("email")
    val email: String?,
    
    @JsonProperty("preferredUsername")
    val preferredUsername: String?
)

/**
 * Transaction data wrapper.
 */
data class TransactionData(
    @JsonProperty("source")
    val source: String,
    
    @JsonProperty("data")
    val data: Any
)

/**
 * Message metadata for tracking and debugging.
 */
data class MessageMetadata(
    @JsonProperty("requestId")
    val requestId: String,
    
    @JsonProperty("serviceVersion")
    val serviceVersion: String,
    
    @JsonProperty("processingTime")
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", timezone = "UTC")
    val processingTime: Instant
)
