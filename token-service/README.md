# Finance Microservices - Token Service Implementation

## Overview

This project demonstrates a complete OAuth 2.0 integration using Apache Camel and Kotlin microservices. The token service orchestrates OAuth code exchange, transaction retrieval, and Kafka message publishing as part of a comprehensive finance microservices architecture.

## Features

- **OAuth 2.0 Integration**: Complete authorization code flow with Keycloak
- **Apache Camel Routes**: Robust integration patterns with error handling and retries
- **JWT Token Processing**: Validates and extracts user information from JWT tokens
- **Microservice Communication**: Calls transactions-service with proper authentication
- **Kafka Publishing**: Publishes transaction data to `user-transactions` topic
- **Error Handling**: Comprehensive error handling with proper HTTP status codes
- **Circuit Breaker**: Resilient service calls with automatic fallback
- **Comprehensive Monitoring**: Health checks, metrics, and distributed tracing

## Architecture

```
┌─────────────────┐    ┌──────────────────┐    ┌─────────────────┐
│   Keycloak      │    │   Token Service  │    │ Transactions    │
│   (OAuth 2.0)   │◄──►│   (Camel/Kotlin) │◄──►│   Service       │
│   Port: 8080    │    │   Port: 8081     │    │   Port: 8082    │
└─────────────────┘    └──────────────────┘    └─────────────────┘
                                │
                                ▼
                       ┌─────────────────┐
                       │     Kafka       │
                       │   Port: 9092    │
                       │   UI: 8090      │
                       └─────────────────┘
```

## Components Built

### 1. **Token Service** (Apache Camel + Kotlin)
- **OAuth 2.0 Integration**: Handles authorization code exchange with Keycloak
- **JWT Token Processing**: Validates and extracts user information from JWT tokens
- **Microservice Communication**: Calls transactions-service with proper authentication
- **Kafka Publishing**: Publishes transaction data to `user-transactions` topic
- **Error Handling**: Comprehensive error handling with proper HTTP status codes

### 2. **Camel Routes**
- **REST Endpoint**: `GET /token?code=<auth_code>`
- **OAuth Exchange Route**: Handles token exchange with Keycloak
- **Transaction Fetching Route**: Retrieves user transactions
- **Kafka Publishing Route**: Publishes messages to Kafka
- **Error Handling Route**: Centralized error processing

### 3. **Infrastructure**
- **Keycloak**: OAuth 2.0 provider with test realm and user
- **Kafka**: Message broker with UI for monitoring
- **PostgreSQL**: Database for Keycloak
- **Docker Compose**: Complete infrastructure orchestration

## Endpoints

### GET /token?code=<authorization_code>
Main OAuth endpoint that orchestrates the complete flow.

**Query Parameters:**
- `code` (required): OAuth authorization code from Keycloak redirect

**Response (Success):**
```json
{
  "status": "success",
  "message": "Token exchange completed",
  "requestId": "req-20241220-143022-123-4567"
}
```

**Response (Error):**
```json
{
  "error": "token_exchange_failed",
  "errorDescription": "Failed to exchange authorization code for access token",
  "timestamp": "2024-12-20T14:30:22.123Z",
  "requestId": "req-20241220-143022-123-4567"
}
```

### GET /health
Health check endpoint with detailed service status.

### GET /metrics
Prometheus metrics endpoint for monitoring.

## Project Structure

```
token-service/
├── src/main/kotlin/com/finance/token/
│   ├── routes/TokenRoute.kt           # Main Camel routes
│   ├── processors/
│   │   ├── OAuthProcessor.kt          # OAuth token exchange
│   │   ├── TransactionProcessor.kt    # Transaction fetching
│   │   └── KafkaProcessor.kt          # Kafka message preparation
│   ├── model/
│   │   ├── TokenRequest.kt            # OAuth request model
│   │   ├── TokenResponse.kt           # OAuth response model
│   │   ├── ErrorResponse.kt           # Error response model
│   │   └── UserTransactionMessage.kt  # Kafka message model
│   └── config/
│       ├── TokenServiceConfiguration.kt # Service configuration
│       ├── CamelConfiguration.kt        # Camel setup
│       └── CamelRouteConfiguration.kt   # Route registration
└── build.gradle.kts
```

## Setup Instructions

### Prerequisites
- Java 17+
- Docker & Docker Compose
- Gradle 7.5+

### 1. Initial Setup
```bash
# Clone and navigate to project root
cd interview_kc

# Run automated setup (generates keys, starts infrastructure)
./setup.sh

# Wait for services to start (especially Keycloak)
```

### 2. Verify Infrastructure
```bash
# Check all services are running
docker-compose ps

# Expected output:
# - keycloak: Up (port 8080)
# - kafka: Up (port 9092)
# - zookeeper: Up (port 2181)
# - postgres: Up (port 5432)
# - kafka-ui: Up (port 8090)
```

### 3. Start Application Services
```bash
# Terminal 1: Start transactions service
./gradlew :transactions-service:quarkusDev

# Terminal 2: Start token service
./gradlew :token-service:quarkusDev
```

The service will start on **port 8081**.

## Testing Instructions

### 1. **Complete OAuth Flow Test**

**Step 1**: Open this URL in your browser:
```
http://localhost:8080/realms/finance-app/protocol/openid-connect/auth?client_id=finance-client&redirect_uri=http://localhost:8081/token&response_type=code&scope=openid
```

**Step 2**: Login with test credentials:
- **Username**: `testuser`
- **Password**: `testpass123`

**Step 3**: Verify successful response:
```json
{
  "status": "success",
  "message": "Token exchange completed",
  "requestId": "req-20250920-..."
}
```

### 2. **Verify End-to-End Integration**

**Check Token Service Logs**:
```
Starting token exchange process for request: req-...
Exchanging OAuth code for JWT token
JWT token obtained successfully
Fetching transactions for user: testuser
Transactions fetched successfully
Publishing transaction data to Kafka
Transaction data published to Kafka successfully
```

**Check Kafka Messages**:
1. Go to **http://localhost:8090** (Kafka UI)
2. Navigate to **Topics** → **user-transactions**
3. Verify message with user and transaction data

## Camel Routes Details

### 1. Main Route (`token-exchange-main`)
- **From**: `platform-http:///token`
- **Process**: Orchestrates complete OAuth flow
- **To**: OAuth → Transactions → Kafka → Success Response

### 2. OAuth Exchange Route (`oauth-exchange`)
- **From**: `direct:oauth-exchange`
- **Process**: Exchange authorization code for JWT token
- **Error Handling**: Retry with exponential backoff

### 3. Transaction Fetching Route (`fetch-transactions`)
- **From**: `direct:fetch-transactions`
- **Process**: Call transactions service with JWT token
- **Circuit Breaker**: Fail fast on service unavailability

### 4. Kafka Publishing Route (`publish-kafka`)
- **From**: `direct:publish-kafka`
- **Process**: Format and publish message to Kafka
- **Partitioning**: By user ID

### 5. Error Handling Route (`error-handler`)
- **From**: `direct:error-handler`
- **Process**: Generate structured error responses
- **Output**: JSON error with proper HTTP status codes

## Kafka Message Format

```json
{
  "messageId": "msg-uuid-...",
  "timestamp": "2025-09-20T22:12:11.123Z",
  "userInfo": {
    "userId": "testuser",
    "email": "testuser@example.com",
    "username": "testuser"
  },
  "transactionData": [
    {
      "id": "txn-123",
      "amount": 100.50,
      "description": "Payment",
      "timestamp": "2025-09-20T22:10:00.000Z"
    }
  ],
  "metadata": {
    "requestId": "req-20250920-...",
    "serviceName": "token-service",
    "serviceVersion": "1.0.0"
  }
}
```

## Error Types and HTTP Status Codes

### Error Types
- `token_exchange_failed`: OAuth token exchange failed (401)
- `transaction_fetch_failed`: Transactions service unavailable (503)
- `kafka_publish_failed`: Kafka publishing failed (500)
- `invalid_request`: Missing or invalid authorization code (400)

### HTTP Status Codes
- `200`: Success
- `400`: Invalid request
- `401`: Authentication failed
- `503`: Service unavailable
- `500`: Internal server error

## Key Features Implemented

### ✅ **OAuth 2.0 Integration**
- Authorization code flow with Keycloak
- Public client configuration (simplified for demo)
- JWT token validation and user extraction

### ✅ **Apache Camel Routes**
- REST endpoint with proper error handling
- Route orchestration with processors
- Dynamic Kafka publishing with headers

### ✅ **Microservice Communication**
- Service-to-service calls with JWT authentication
- Circuit breaker patterns for resilience
- Proper timeout and retry mechanisms

### ✅ **Kafka Integration**
- Structured message publishing
- Partitioning by user ID
- Message metadata and tracing

### ✅ **Error Handling**
- Centralized error processing
- Proper HTTP status codes
- Structured error responses

## Configuration

Key configuration in `application.properties`:

```properties
# Service Configuration
quarkus.application.name=token-service
quarkus.http.port=8081

# Keycloak OAuth Configuration
keycloak.auth-server-url=http://localhost:8080/realms/finance-app
keycloak.token-endpoint=${keycloak.auth-server-url}/protocol/openid-connect/token
keycloak.client-id=finance-client
keycloak.redirect-uri=http://localhost:8081/token

# Transactions Service Configuration
transactions-service.base-url=http://localhost:8082
transactions-service.endpoint=${transactions-service.base-url}/api/transactions
transactions-service.timeout=30s
transactions-service.retry-attempts=3

# Kafka Configuration
kafka.bootstrap.servers=localhost:9092
kafka.topic.user-transactions=user-transactions
```

## Monitoring and Debugging

### **Kafka UI**: http://localhost:8090
- Monitor topics and messages
- View consumer groups
- Check message content

### **Keycloak Admin**: http://localhost:8080/admin
- Credentials: `admin` / `admin123`
- Manage users and clients
- View authentication logs

### **Application Logs**
- Detailed request tracing with request IDs
- Error logging with stack traces
- Performance metrics

## Success Criteria

✅ **OAuth Flow**: Complete authorization code to JWT token exchange
✅ **Microservice Integration**: Token service ↔ Transactions service
✅ **Kafka Publishing**: Structured messages in `user-transactions` topic
✅ **Error Handling**: Proper error responses and logging
✅ **Monitoring**: Full observability through logs and Kafka UI

## Technology Stack

- **Framework**: Apache Camel with Quarkus
- **Language**: Kotlin
- **Authentication**: OAuth 2.0 / JWT
- **Messaging**: Apache Kafka
- **Identity Provider**: Keycloak
- **Database**: PostgreSQL
- **Containerization**: Docker Compose

## Development

### Build
```bash
./gradlew :token-service:build
```

### Run Tests
```bash
./gradlew :token-service:test
```

### Development Mode
```bash
./gradlew :token-service:quarkusDev
```

### Clean Build
```bash
./gradlew :token-service:clean build
```

## Troubleshooting

### Common Issues

**1. OAuth Token Exchange Failed (401)**
- Check Keycloak is running on port 8080
- Verify test user credentials: `testuser` / `testpass123`
- Ensure client configuration is correct

**2. Transactions Service Unavailable (503)**
- Start transactions service: `./gradlew :transactions-service:quarkusDev`
- Check service is running on port 8082

**3. Kafka Publishing Failed (500)**
- Verify Kafka is running: `docker-compose ps`
- Check Kafka UI at http://localhost:8090
- Ensure topic `user-transactions` exists

**4. Service Won't Start**
- Check port 8081 is available
- Verify Java 17+ is installed
- Run `./gradlew clean build` first

This implementation demonstrates production-ready patterns for microservice integration, OAuth 2.0 flows, and event-driven architecture using Apache Camel.