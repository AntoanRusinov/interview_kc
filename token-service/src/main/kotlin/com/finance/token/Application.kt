package com.finance.token

import io.quarkus.runtime.Quarkus
import io.quarkus.runtime.QuarkusApplication
import io.quarkus.runtime.annotations.QuarkusMain
import org.slf4j.LoggerFactory

/**
 * Main application class for the Token Service.
 * 
 * This service orchestrates OAuth token exchange and transaction retrieval using Apache Camel.
 * It provides a REST endpoint for handling OAuth authorization codes, exchanges them for JWT tokens,
 * fetches user transactions, and publishes them to Kafka.
 */
@QuarkusMain
class Application : QuarkusApplication {
    
    companion object {
        private val logger = LoggerFactory.getLogger(Application::class.java)
        
        @JvmStatic
        fun main(args: Array<String>) {
            Quarkus.run(Application::class.java, *args)
        }
    }
    
    override fun run(vararg args: String): Int {
        logger.info("Starting Token Service...")
        logger.info("Service will be available at http://localhost:8081")
        logger.info("OAuth endpoint: GET /token?code=<authorization_code>")
        
        Quarkus.waitForExit()
        return 0
    }
}
