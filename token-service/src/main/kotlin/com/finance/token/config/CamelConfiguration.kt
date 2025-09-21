package com.finance.token.config

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.inject.Produces
import org.slf4j.LoggerFactory

/**
 * Camel configuration for the Token Service.
 *
 * This class provides basic configuration for Camel components.
 * Kafka configuration is handled through application.properties.
 */
@ApplicationScoped
class CamelConfiguration {

    companion object {
        private val logger = LoggerFactory.getLogger(CamelConfiguration::class.java)
    }

    init {
        logger.info("Camel configuration initialized for token service")
    }

    @Produces
    @ApplicationScoped
    fun objectMapper(): ObjectMapper {
        return ObjectMapper().apply {
            registerModule(JavaTimeModule())
        }
    }
}
