package com.finance.token.processors

import com.fasterxml.jackson.databind.ObjectMapper
import com.finance.token.config.TokenServiceConfiguration
import com.finance.token.model.TokenRequest
import com.finance.token.model.TokenResponse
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
import java.util.*

/**
 * Processor for OAuth authorization code exchange with Keycloak.
 * 
 * This processor handles the OAuth 2.0 authorization code flow by:
 * 1. Extracting the authorization code from the request
 * 2. Building a token exchange request to Keycloak
 * 3. Sending the HTTP request to Keycloak's token endpoint
 * 4. Parsing the JWT response and extracting user information
 * 5. Setting headers for downstream processors
 */
@ApplicationScoped
class OAuthProcessor : Processor {
    
    companion object {
        private val logger = LoggerFactory.getLogger(OAuthProcessor::class.java)
    }
    
    @Inject
    lateinit var config: TokenServiceConfiguration
    
    @Inject
    lateinit var objectMapper: ObjectMapper

    private val httpClient: HttpClient by lazy {
        HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build()
    }
    
    override fun process(exchange: Exchange) {
        val requestId = exchange.getIn().getHeader(TokenRoute.REQUEST_ID_HEADER, String::class.java)
        logger.debug("Processing OAuth exchange for request: {}", requestId)
        
        try {
            // Extract authorization code from query parameters
            val authCode = extractAuthorizationCode(exchange)
                ?: throw IllegalArgumentException("Authorization code is required")
            
            logger.debug("Extracted authorization code for request: {}", requestId)
            
            // Build token request
            val tokenRequest = buildTokenRequest(authCode)
            
            // Exchange code for token
            val tokenResponse = exchangeCodeForToken(tokenRequest, requestId)
            
            // Parse JWT and extract user information
            val userInfo = parseJwtToken(tokenResponse.accessToken)
            
            // Set headers for downstream processors
            exchange.getIn().setHeader(TokenRoute.JWT_TOKEN_HEADER, tokenResponse.accessToken)
            exchange.getIn().setHeader(TokenRoute.USER_ID_HEADER, userInfo.userId)
            exchange.getIn().setHeader("X-User-Email", userInfo.email)
            exchange.getIn().setHeader("X-User-Username", userInfo.preferredUsername)
            exchange.getIn().setHeader("X-Token-Expires-At", tokenResponse.expiresAt.toString())
            
            // Store token response in body for potential downstream use
            exchange.getIn().body = tokenResponse
            
            logger.info("OAuth exchange completed successfully for user: {} - Request: {}", 
                userInfo.userId, requestId)
            
        } catch (e: Exception) {
            logger.error("OAuth exchange failed for request: {} - Error: {}", requestId, e.message, e)
            throw RuntimeException("OAuth token exchange failed: ${e.message}", e)
        }
    }
    
    private fun extractAuthorizationCode(exchange: Exchange): String? {
        // Try to get from query parameter first
        val code = exchange.getIn().getHeader("code", String::class.java)
        if (code != null) {
            return code
        }
        
        // Try to extract from request URI if available
        val requestUri = exchange.getIn().getHeader(Exchange.HTTP_URI, String::class.java)
        if (requestUri != null && requestUri.contains("code=")) {
            val uri = URI.create(requestUri)
            val query = uri.query ?: return null
            return query.split("&")
                .find { it.startsWith("code=") }
                ?.substringAfter("code=")
        }
        
        return null
    }
    
    private fun buildTokenRequest(authCode: String): TokenRequest {
        // Simple public client request - no client authentication needed
        return TokenRequest(
            code = authCode,
            redirectUri = config.keycloak().redirectUri(),
            clientId = config.keycloak().clientId(),
            clientSecret = null // Public client - no secret needed
        )
    }
    
    private fun exchangeCodeForToken(tokenRequest: TokenRequest, requestId: String): TokenResponse {
        logger.debug("Sending token exchange request to Keycloak for request: {}", requestId)
        
        val request = HttpRequest.newBuilder()
            .uri(URI.create(config.keycloak().tokenEndpoint()))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("Accept", "application/json")
            .header("User-Agent", "token-service/1.0.0")
            .header("X-Request-ID", requestId)
            .timeout(Duration.ofSeconds(30))
            .POST(HttpRequest.BodyPublishers.ofString(tokenRequest.toFormData()))
            .build()
        
        val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
        
        logger.debug("Received response from Keycloak: {} for request: {}", response.statusCode(), requestId)
        
        if (response.statusCode() != 200) {
            val errorBody = response.body()
            logger.error("Token exchange failed with status: {} - Body: {} - Request: {}", 
                response.statusCode(), errorBody, requestId)
            throw RuntimeException("Token exchange failed with status: ${response.statusCode()}")
        }
        
        return try {
            objectMapper.readValue(response.body(), TokenResponse::class.java)
        } catch (e: Exception) {
            logger.error("Failed to parse token response for request: {} - Error: {}", requestId, e.message)
            throw RuntimeException("Failed to parse token response: ${e.message}", e)
        }
    }
    
    private fun parseJwtToken(accessToken: String): UserInfo {
        return try {
            // Decode JWT without verification (Keycloak already validated it)
            val parts = accessToken.split(".")
            if (parts.size != 3) {
                throw IllegalArgumentException("Invalid JWT format")
            }
            
            val payload = String(Base64.getUrlDecoder().decode(parts[1]))
            val claims = objectMapper.readTree(payload)
            
            val userId = claims.get("sub")?.asText()
                ?: claims.get("preferred_username")?.asText()
                ?: throw IllegalArgumentException("No user ID found in JWT")
            
            val email = claims.get("email")?.asText()
            val preferredUsername = claims.get("preferred_username")?.asText()
            
            UserInfo(userId, email, preferredUsername)
            
        } catch (e: Exception) {
            logger.error("Failed to parse JWT token: {}", e.message)
            throw RuntimeException("Failed to parse JWT token: ${e.message}", e)
        }
    }
    
    data class UserInfo(
        val userId: String,
        val email: String?,
        val preferredUsername: String?
    )
}
