package com.finance.token.model

import com.fasterxml.jackson.annotation.JsonProperty
import jakarta.validation.constraints.NotBlank

/**
 * OAuth token exchange request model for Keycloak.
 * 
 * This represents the request payload sent to Keycloak's token endpoint
 * to exchange an authorization code for an access token.
 */
data class TokenRequest(
    @field:NotBlank(message = "Grant type is required")
    @JsonProperty("grant_type")
    val grantType: String = "authorization_code",
    
    @field:NotBlank(message = "Authorization code is required")
    @JsonProperty("code")
    val code: String,
    
    @field:NotBlank(message = "Redirect URI is required")
    @JsonProperty("redirect_uri")
    val redirectUri: String,
    
    @field:NotBlank(message = "Client ID is required")
    @JsonProperty("client_id")
    val clientId: String,
    
    @JsonProperty("client_secret")
    val clientSecret: String? = null,

    @JsonProperty("scope")
    val scope: String = "openid"
) {
    /**
     * Converts the token request to a form-encoded string for HTTP POST.
     */
    fun toFormData(): String {
        val params = mutableListOf<String>()
        params.add("grant_type=${urlEncode(grantType)}")
        params.add("code=${urlEncode(code)}")
        params.add("redirect_uri=${urlEncode(redirectUri)}")
        params.add("client_id=${urlEncode(clientId)}")
        clientSecret?.let { params.add("client_secret=${urlEncode(it)}") }
        params.add("scope=${urlEncode(scope)}")
        return params.joinToString("&")
    }
    
    private fun urlEncode(value: String): String {
        return java.net.URLEncoder.encode(value, "UTF-8")
    }
}
