package com.finance.token.routes

import com.finance.token.config.TokenServiceConfiguration
import com.finance.token.model.ErrorResponse
import com.finance.token.processors.KafkaProcessor
import com.finance.token.processors.OAuthProcessor
import com.finance.token.processors.TransactionProcessor
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import io.quarkus.runtime.StartupEvent
import jakarta.enterprise.event.Observes
import org.apache.camel.Exchange
import org.apache.camel.LoggingLevel
import org.apache.camel.builder.RouteBuilder
import org.apache.camel.model.rest.RestBindingMode
import org.slf4j.LoggerFactory

/**
 * Main Camel route for the Token Service.
 * 
 * This route handles the complete OAuth flow:
 * 1. Receives OAuth authorization code via REST endpoint
 * 2. Exchanges code for JWT access token with Keycloak
 * 3. Fetches user transactions using the JWT token
 * 4. Publishes transaction data to Kafka
 */
@ApplicationScoped
class TokenRoute : RouteBuilder() {
    
    companion object {
        private val logger = LoggerFactory.getLogger(TokenRoute::class.java)
        
        // Route IDs for monitoring and management
        const val MAIN_ROUTE_ID = "token-exchange-main"
        const val OAUTH_ROUTE_ID = "oauth-exchange"
        const val TRANSACTION_ROUTE_ID = "fetch-transactions"
        const val KAFKA_ROUTE_ID = "publish-kafka"
        const val ERROR_ROUTE_ID = "error-handler"
        
        // Headers used throughout the route
        const val REQUEST_ID_HEADER = "X-Request-ID"
        const val USER_ID_HEADER = "X-User-ID"
        const val JWT_TOKEN_HEADER = "X-JWT-Token"
        const val TRANSACTION_DATA_HEADER = "X-Transaction-Data"
    }
    
    @Inject
    lateinit var config: TokenServiceConfiguration
    
    @Inject
    lateinit var oauthProcessor: OAuthProcessor
    
    @Inject
    lateinit var transactionProcessor: TransactionProcessor
    
    @Inject
    lateinit var kafkaProcessor: KafkaProcessor

    fun onStart(@Observes event: StartupEvent) {
        logger.info("TokenRoute startup event received - registering Camel routes")
    }

    override fun configure() {
        logger.info("Configuring TokenRoute - setting up REST endpoints and routes")
        // Configure REST endpoint
        configureRestEndpoint()
        
        // Configure main token exchange route
        configureMainRoute()
        
        // Configure OAuth exchange route
        configureOAuthRoute()
        
        // Configure transaction fetching route
        configureTransactionRoute()
        
        // Configure Kafka publishing route
        configureKafkaRoute()
        
        // Configure error handling route
        configureErrorRoute()
    }
    
    private fun configureRestEndpoint() {
        restConfiguration()
            .component("platform-http")
            .bindingMode(RestBindingMode.json)
            .dataFormatProperty("prettyPrint", "true")
            .enableCORS(true)
            .corsHeaderProperty("Access-Control-Allow-Origin", "*")
            .corsHeaderProperty("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS")
            .corsHeaderProperty("Access-Control-Allow-Headers", "Content-Type, Authorization, X-Requested-With")
        
        rest("/token")
            .description("OAuth token exchange endpoint")
            .get()
                .description("Exchange OAuth authorization code for JWT token and fetch transactions")
                .param()
                    .name("code")
                    .type(org.apache.camel.model.rest.RestParamType.query)
                    .description("OAuth authorization code from Keycloak")
                    .required(true)
                .endParam()
                .responseMessage()
                    .code(200)
                    .message("Token exchange completed successfully")
                .endResponseMessage()
                .responseMessage()
                    .code(400)
                    .message("Invalid request or missing authorization code")
                .endResponseMessage()
                .responseMessage()
                    .code(500)
                    .message("Internal server error")
                .endResponseMessage()
                .to("direct:$MAIN_ROUTE_ID")
    }
    
    private fun configureMainRoute() {
        from("direct:$MAIN_ROUTE_ID")
            .routeId(MAIN_ROUTE_ID)
            .description("Main token exchange orchestration route")
            .log(LoggingLevel.INFO, "Starting token exchange process for request: \${header.$REQUEST_ID_HEADER}")
            
            // Generate request ID if not present
            .choice()
                .`when`(header(REQUEST_ID_HEADER).isNull())
                    .setHeader(REQUEST_ID_HEADER, simple("req-\${date:now:yyyyMMdd-HHmmss-SSS}-\${random(1000,9999)}"))
            .end()
            
            // Validate required parameters
            .choice()
                .`when`(simple("\${header.code} == null"))
                    .log(LoggingLevel.WARN, "Missing authorization code in request: \${header.$REQUEST_ID_HEADER}")
                    .to("direct:$ERROR_ROUTE_ID")
                .otherwise()
                    .log(LoggingLevel.DEBUG, "Processing authorization code: \${header.code}")
                    .to("direct:$OAUTH_ROUTE_ID")
                    .to("direct:$TRANSACTION_ROUTE_ID")
                    .to("direct:$KAFKA_ROUTE_ID")
                    .setBody(simple("{\"status\":\"success\",\"message\":\"Token exchange completed\",\"requestId\":\"\${header.$REQUEST_ID_HEADER}\"}"))
                    .setHeader(Exchange.HTTP_RESPONSE_CODE, constant(200))
                    .setHeader(Exchange.CONTENT_TYPE, constant("application/json"))
            .end()
    }

    private fun configureOAuthRoute() {
        from("direct:$OAUTH_ROUTE_ID")
            .routeId(OAUTH_ROUTE_ID)
            .description("OAuth code exchange with Keycloak")
            .log(LoggingLevel.INFO, "Exchanging OAuth code for JWT token - Request: \${header.$REQUEST_ID_HEADER}")

            .onException(Exception::class.java)
                .handled(true)
                .log(LoggingLevel.ERROR, "OAuth exchange failed: \${exception.message}")
                .setHeader("ErrorType", constant("oauth_exchange_failed"))
                .to("direct:$ERROR_ROUTE_ID")
            .end()

            .process(oauthProcessor)
            .log(LoggingLevel.DEBUG, "JWT token obtained successfully - Request: \${header.$REQUEST_ID_HEADER}")
    }

    private fun configureTransactionRoute() {
        from("direct:$TRANSACTION_ROUTE_ID")
            .routeId(TRANSACTION_ROUTE_ID)
            .description("Fetch user transactions from transactions-service")
            .log(LoggingLevel.INFO, "Fetching transactions for user: \${header.$USER_ID_HEADER} - Request: \${header.$REQUEST_ID_HEADER}")

            .onException(Exception::class.java)
                .handled(true)
                .log(LoggingLevel.ERROR, "Transaction fetch failed: \${exception.message}")
                .setHeader("ErrorType", constant("transaction_fetch_failed"))
                .to("direct:$ERROR_ROUTE_ID")
            .end()

            .process(transactionProcessor)
            .log(LoggingLevel.DEBUG, "Transactions fetched successfully - Request: \${header.$REQUEST_ID_HEADER}")
    }

    private fun configureKafkaRoute() {
        from("direct:$KAFKA_ROUTE_ID")
            .routeId(KAFKA_ROUTE_ID)
            .description("Publish transaction data to Kafka")
            .log(LoggingLevel.INFO, "Publishing transaction data to Kafka - Request: \${header.$REQUEST_ID_HEADER}")

            .onException(Exception::class.java)
                .handled(true)
                .log(LoggingLevel.ERROR, "Kafka publishing failed: \${exception.message}")
                .setHeader("ErrorType", constant("kafka_publish_failed"))
                .to("direct:$ERROR_ROUTE_ID")
            .end()

            .process(kafkaProcessor)
            .toD("kafka:\${header.kafkaTopic}?brokers=\${header.kafkaBrokers}")
            .log(LoggingLevel.INFO, "Transaction data published to Kafka successfully - Request: \${header.$REQUEST_ID_HEADER}")
    }

    private fun configureErrorRoute() {
        from("direct:$ERROR_ROUTE_ID")
            .routeId(ERROR_ROUTE_ID)
            .description("Error handling and response generation")
            .log(LoggingLevel.ERROR, "Handling error for request: \${header.$REQUEST_ID_HEADER}")

            .choice()
                .`when`(header("ErrorType").isEqualTo("oauth_exchange_failed"))
                    .setBody { exchange ->
                        ErrorResponse.tokenExchangeFailed(
                            "Failed to exchange authorization code for access token",
                            exchange.getIn().getHeader(REQUEST_ID_HEADER, String::class.java)
                        )
                    }
                    .setHeader(Exchange.HTTP_RESPONSE_CODE, constant(401))
                .`when`(header("ErrorType").isEqualTo("transaction_fetch_failed"))
                    .setBody { exchange ->
                        ErrorResponse.serviceUnavailable(
                            "transactions-service",
                            exchange.getIn().getHeader(REQUEST_ID_HEADER, String::class.java)
                        )
                    }
                    .setHeader(Exchange.HTTP_RESPONSE_CODE, constant(503))
                .`when`(header("ErrorType").isEqualTo("kafka_publish_failed"))
                    .setBody { exchange ->
                        ErrorResponse.internalError(
                            "Failed to publish transaction data",
                            exchange.getIn().getHeader(REQUEST_ID_HEADER, String::class.java)
                        )
                    }
                    .setHeader(Exchange.HTTP_RESPONSE_CODE, constant(500))
                .otherwise()
                    .setBody { exchange ->
                        ErrorResponse.invalidRequest(
                            "Missing or invalid authorization code",
                            exchange.getIn().getHeader(REQUEST_ID_HEADER, String::class.java)
                        )
                    }
                    .setHeader(Exchange.HTTP_RESPONSE_CODE, constant(400))
            .end()

            .marshal().json()
            .setHeader(Exchange.CONTENT_TYPE, constant("application/json"))
            .log(LoggingLevel.INFO, "Error response generated for request: \${header.$REQUEST_ID_HEADER}")
    }
}
