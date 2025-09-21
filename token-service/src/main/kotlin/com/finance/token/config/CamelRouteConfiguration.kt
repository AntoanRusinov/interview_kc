package com.finance.token.config

import com.finance.token.routes.TokenRoute
import io.quarkus.runtime.StartupEvent
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.Observes
import jakarta.inject.Inject
import org.apache.camel.CamelContext
import org.slf4j.LoggerFactory

/**
 * Configuration class to ensure Camel routes are properly registered.
 */
@ApplicationScoped
class CamelRouteConfiguration {

    companion object {
        private val logger = LoggerFactory.getLogger(CamelRouteConfiguration::class.java)
    }

    @Inject
    lateinit var camelContext: CamelContext

    @Inject
    lateinit var tokenRoute: TokenRoute

    fun onStart(@Observes event: StartupEvent) {
        try {
            logger.info("Camel context status: {}", camelContext.status)
            logger.info("Camel context name: {}", camelContext.name)
            logger.info("Registering TokenRoute with Camel context")

            // Check if route is already added
            val existingRoutes = camelContext.routes.size
            logger.info("Existing routes count: {}", existingRoutes)

            camelContext.addRoutes(tokenRoute)
            logger.info("TokenRoute registered successfully")

            // Start the context if not started
            if (!camelContext.isStarted) {
                logger.info("Starting Camel context...")
                camelContext.start()
            }

            // Log all registered routes
            logger.info("Total routes after registration: {}", camelContext.routes.size)
            camelContext.routes.forEach { route ->
                logger.info("Route: {} - Endpoint: {}",
                    route.id, route.endpoint.endpointUri)
            }

        } catch (e: Exception) {
            logger.error("Failed to register TokenRoute: {}", e.message, e)
        }
    }
}
