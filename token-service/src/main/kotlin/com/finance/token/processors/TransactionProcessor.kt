package com.finance.token.processors

import com.fasterxml.jackson.databind.ObjectMapper
import com.finance.token.config.TokenServiceConfiguration
import com.finance.token.routes.TokenRoute
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import org.apache.camel.Exchange
import org.apache.camel.Processor
import org.slf4j.LoggerFactory
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * Processor for fetching user transactions from the transactions-service.
 * 
 * This processor:
 * 1. Extracts the JWT token from the exchange headers
 * 2. Builds an authenticated HTTP request to the transactions-service
 * 3. Handles retries and circuit breaker logic
 * 4. Parses the transaction response
 * 5. Sets the transaction data for downstream processing
 */
@ApplicationScoped
class TransactionProcessor : Processor {
    
    companion object {
        private val logger = LoggerFactory.getLogger(TransactionProcessor::class.java)
        private const val DEFAULT_TRANSACTION_LIMIT = 20
    }
    
    @Inject
    lateinit var config: TokenServiceConfiguration
    
    @Inject
    lateinit var objectMapper: ObjectMapper
    
    private val httpClient: HttpClient by lazy {
        HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build()
    }
    
    override fun process(exchange: Exchange) {
        val requestId = exchange.getIn().getHeader(TokenRoute.REQUEST_ID_HEADER, String::class.java)
        val jwtToken = exchange.getIn().getHeader(TokenRoute.JWT_TOKEN_HEADER, String::class.java)
        val userId = exchange.getIn().getHeader(TokenRoute.USER_ID_HEADER, String::class.java)
        
        logger.debug("Processing transaction fetch for user: {} - Request: {}", userId, requestId)
        
        if (jwtToken == null) {
            throw IllegalStateException("JWT token not found in exchange headers")
        }
        
        try {
            val transactionData = fetchTransactionsWithRetry(jwtToken, requestId)
            
            // Set transaction data in headers and body for downstream processing
            exchange.getIn().setHeader(TokenRoute.TRANSACTION_DATA_HEADER, transactionData)
            exchange.getIn().body = transactionData
            
            logger.info("Successfully fetched transactions for user: {} - Request: {}", userId, requestId)
            
        } catch (e: Exception) {
            logger.error("Failed to fetch transactions for user: {} - Request: {} - Error: {}", 
                userId, requestId, e.message, e)
            throw RuntimeException("Transaction fetch failed: ${e.message}", e)
        }
    }
    
    private fun fetchTransactionsWithRetry(jwtToken: String, requestId: String): Any {
        val maxAttempts = config.transactionsService().retryAttempts()
        val retryDelay = config.transactionsService().retryDelay()
        
        var lastException: Exception? = null
        
        repeat(maxAttempts) { attempt ->
            try {
                logger.debug("Attempting to fetch transactions (attempt {}/{}) - Request: {}", 
                    attempt + 1, maxAttempts, requestId)
                
                return fetchTransactions(jwtToken, requestId)
                
            } catch (e: Exception) {
                lastException = e
                logger.warn("Transaction fetch attempt {}/{} failed - Request: {} - Error: {}", 
                    attempt + 1, maxAttempts, requestId, e.message)
                
                if (attempt < maxAttempts - 1) {
                    try {
                        Thread.sleep(retryDelay.toMillis())
                    } catch (ie: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw RuntimeException("Interrupted during retry delay", ie)
                    }
                }
            }
        }
        
        throw RuntimeException("All retry attempts failed", lastException)
    }
    
    private fun fetchTransactions(jwtToken: String, requestId: String): Any {
        val endpoint = buildTransactionEndpoint()
        
        logger.debug("Sending request to transactions-service: {} - Request: {}", endpoint, requestId)
        
        val request = HttpRequest.newBuilder()
            .uri(URI.create(endpoint))
            .header("Authorization", "Bearer $jwtToken")
            .header("Accept", "application/json")
            .header("User-Agent", "token-service/1.0.0")
            .header("X-Request-ID", requestId)
            .timeout(config.transactionsService().timeout())
            .GET()
            .build()
        
        val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
        
        logger.debug("Received response from transactions-service: {} - Request: {}", 
            response.statusCode(), requestId)
        
        when (response.statusCode()) {
            200 -> {
                return parseTransactionResponse(response.body(), requestId)
            }
            401 -> {
                throw RuntimeException("Authentication failed - JWT token may be invalid or expired")
            }
            403 -> {
                throw RuntimeException("Access forbidden - insufficient permissions")
            }
            404 -> {
                throw RuntimeException("Transactions endpoint not found")
            }
            500 -> {
                throw RuntimeException("Transactions service internal error")
            }
            503 -> {
                throw RuntimeException("Transactions service unavailable")
            }
            else -> {
                val errorBody = response.body()
                logger.error("Unexpected response from transactions-service: {} - Body: {} - Request: {}", 
                    response.statusCode(), errorBody, requestId)
                throw RuntimeException("Unexpected response from transactions-service: ${response.statusCode()}")
            }
        }
    }
    
    private fun buildTransactionEndpoint(): String {
        val baseEndpoint = config.transactionsService().endpoint()
        return "$baseEndpoint?limit=$DEFAULT_TRANSACTION_LIMIT"
    }
    
    private fun parseTransactionResponse(responseBody: String, requestId: String): Any {
        return try {
            // Parse as generic object to preserve the original structure
            objectMapper.readValue(responseBody, Any::class.java)
        } catch (e: Exception) {
            logger.error("Failed to parse transaction response for request: {} - Error: {}", requestId, e.message)
            throw RuntimeException("Failed to parse transaction response: ${e.message}", e)
        }
    }
}
