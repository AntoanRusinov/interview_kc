package com.finance.token.model

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.annotation.JsonProperty
import java.time.Instant

/**
 * OAuth token response model from Keycloak.
 * 
 * This represents the response received from Keycloak's token endpoint
 * after successfully exchanging an authorization code for tokens.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
data class TokenResponse(
    @JsonProperty("access_token")
    val accessToken: String,
    
    @JsonProperty("token_type")
    val tokenType: String = "Bearer",
    
    @JsonProperty("expires_in")
    val expiresIn: Long,
    
    @JsonProperty("refresh_token")
    val refreshToken: String? = null,
    
    @JsonProperty("scope")
    val scope: String? = null,
    
    @JsonProperty("id_token")
    val idToken: String? = null
) {
    /**
     * Calculates the expiration timestamp based on current time and expires_in.
     */
    val expiresAt: Instant
        get() = Instant.now().plusSeconds(expiresIn)
    
    /**
     * Checks if the token is expired or will expire within the given seconds.
     */
    fun isExpiredOrExpiresSoon(bufferSeconds: Long = 60): Boolean {
        return Instant.now().plusSeconds(bufferSeconds).isAfter(expiresAt)
    }
    
    /**
     * Returns the authorization header value for HTTP requests.
     */
    fun authorizationHeader(): String {
        return "$tokenType $accessToken"
    }
}
