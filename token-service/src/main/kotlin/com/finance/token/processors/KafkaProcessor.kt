package com.finance.token.processors

import com.fasterxml.jackson.databind.ObjectMapper
import com.finance.token.config.TokenServiceConfiguration
import com.finance.token.model.UserTransactionMessage
import com.finance.token.routes.TokenRoute
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import org.apache.camel.Exchange
import org.apache.camel.Processor
import org.slf4j.LoggerFactory

/**
 * Processor for preparing and formatting transaction data for Kafka publishing.
 * 
 * This processor:
 * 1. Extracts user information and transaction data from exchange headers
 * 2. Creates a structured Kafka message with metadata
 * 3. Serializes the message to JSON
 * 4. Sets appropriate Kafka headers for message routing and tracking
 */
@ApplicationScoped
class KafkaProcessor : Processor {
    
    companion object {
        private val logger = LoggerFactory.getLogger(KafkaProcessor::class.java)
        
        // Kafka message headers
        const val KAFKA_KEY_HEADER = "kafka.KEY"
        const val KAFKA_PARTITION_KEY_HEADER = "kafka.PARTITION_KEY"
        const val KAFKA_MESSAGE_ID_HEADER = "kafka.MESSAGE_ID"
        const val KAFKA_TIMESTAMP_HEADER = "kafka.TIMESTAMP"
    }
    
    @Inject
    lateinit var objectMapper: ObjectMapper

    @Inject
    lateinit var config: TokenServiceConfiguration
    
    override fun process(exchange: Exchange) {
        val requestId = exchange.getIn().getHeader(TokenRoute.REQUEST_ID_HEADER, String::class.java)
        val userId = exchange.getIn().getHeader(TokenRoute.USER_ID_HEADER, String::class.java)
        val userEmail = exchange.getIn().getHeader("X-User-Email", String::class.java)
        val preferredUsername = exchange.getIn().getHeader("X-User-Username", String::class.java)
        val transactionData = exchange.getIn().getHeader(TokenRoute.TRANSACTION_DATA_HEADER)
        
        logger.debug("Processing Kafka message for user: {} - Request: {}", userId, requestId)
        
        if (userId == null) {
            throw IllegalStateException("User ID not found in exchange headers")
        }
        
        if (transactionData == null) {
            throw IllegalStateException("Transaction data not found in exchange headers")
        }
        
        try {
            // Create structured message
            val message = UserTransactionMessage.create(
                userId = userId,
                userEmail = userEmail,
                preferredUsername = preferredUsername,
                transactionResponse = transactionData,
                requestId = requestId ?: "unknown"
            )
            
            // Serialize message to JSON
            val messageJson = objectMapper.writeValueAsString(message)
            
            // Set Kafka message properties
            setKafkaHeaders(exchange, message, userId)

            // Set Kafka configuration headers for dynamic routing
            exchange.getIn().setHeader("kafkaTopic", config.kafka().userTransactionsTopic())
            exchange.getIn().setHeader("kafkaBrokers", config.kafka().bootstrapServers())
            
            // Set message body
            exchange.getIn().body = messageJson
            
            logger.info("Kafka message prepared for user: {} - Message ID: {} - Request: {}", 
                userId, message.messageId, requestId)
            
            logger.debug("Kafka message content: {}", messageJson)
            
        } catch (e: Exception) {
            logger.error("Failed to prepare Kafka message for user: {} - Request: {} - Error: {}", 
                userId, requestId, e.message, e)
            throw RuntimeException("Kafka message preparation failed: ${e.message}", e)
        }
    }
    
    private fun setKafkaHeaders(exchange: Exchange, message: UserTransactionMessage, userId: String) {
        val headers = exchange.getIn().headers
        
        // Use user ID as the message key for consistent partitioning
        headers["CamelKafkaKey"] = userId
        headers["CamelKafkaPartitionKey"] = userId.hashCode() % 3
        
        // Set message metadata
        headers["CamelKafkaTimestamp"] = message.timestamp.toEpochMilli()
        
        // Set additional headers for monitoring and debugging
        headers["X-Message-Type"] = "user-transaction"
        headers["X-Service-Name"] = "token-service"
        headers["X-Service-Version"] = "1.0.0"
        headers["X-User-ID"] = userId
        
        // Preserve request ID for tracing
        message.metadata.requestId.let { requestId ->
            headers["X-Request-ID"] = requestId
        }
        
        logger.debug("Set Kafka headers for message: {} - Key: {}", message.messageId, userId)
    }
}
