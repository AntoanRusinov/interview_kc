package com.finance.token.config

import io.smallrye.config.ConfigMapping
import io.smallrye.config.WithDefault
import io.smallrye.config.WithName
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Positive
import java.time.Duration

/**
 * Configuration properties for the Token Service.
 * 
 * This uses Quarkus ConfigMapping for type-safe configuration binding.
 */
@ConfigMapping(prefix = "")
interface TokenServiceConfiguration {
    
    /**
     * Keycloak OAuth configuration.
     */
    fun keycloak(): KeycloakConfig
    
    /**
     * Transactions service configuration.
     */
    @WithName("transactions-service")
    fun transactionsService(): TransactionsServiceConfig
    
    /**
     * Kafka configuration.
     */
    fun kafka(): KafkaConfig
}

/**
 * Keycloak OAuth configuration.
 */
interface KeycloakConfig {
    @NotBlank
    @WithName("auth-server-url")
    fun authServerUrl(): String
    
    @NotBlank
    @WithName("token-endpoint")
    fun tokenEndpoint(): String
    
    @NotBlank
    @WithName("client-id")
    fun clientId(): String
    
    @WithName("client-secret")
    @WithDefault("")
    fun clientSecret(): String
    
    @NotBlank
    @WithName("redirect-uri")
    fun redirectUri(): String
}

/**
 * Transactions service configuration.
 */
interface TransactionsServiceConfig {
    @NotBlank
    @WithName("base-url")
    fun baseUrl(): String
    
    @NotBlank
    fun endpoint(): String
    
    @WithDefault("30s")
    fun timeout(): Duration
    
    @WithDefault("3")
    @Positive
    @WithName("retry-attempts")
    fun retryAttempts(): Int
    
    @WithDefault("1s")
    @WithName("retry-delay")
    fun retryDelay(): Duration
}

/**
 * Kafka configuration.
 */
interface KafkaConfig {
    @NotBlank
    @WithName("bootstrap.servers")
    fun bootstrapServers(): String
    
    @NotBlank
    @WithName("topic.user-transactions")
    fun userTransactionsTopic(): String
    
    fun producer(): KafkaProducerConfig
}

/**
 * Kafka producer configuration.
 */
interface KafkaProducerConfig {
    @WithDefault("org.apache.kafka.common.serialization.StringSerializer")
    @WithName("key.serializer")
    fun keySerializer(): String
    
    @WithDefault("org.apache.kafka.common.serialization.StringSerializer")
    @WithName("value.serializer")
    fun valueSerializer(): String
    
    @WithDefault("all")
    fun acks(): String
    
    @WithDefault("3")
    fun retries(): Int
    
    @WithDefault("16384")
    @WithName("batch.size")
    fun batchSize(): Int
    
    @WithDefault("1")
    @WithName("linger.ms")
    fun lingerMs(): Long
    
    @WithDefault("33554432")
    @WithName("buffer.memory")
    fun bufferMemory(): Long
}
