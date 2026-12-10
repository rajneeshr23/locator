# Locator — AI-Powered Last-Mile Navigation Platform

> **Project type:** Microservices-based navigation and location intelligence platform\
> **Primary use case:** Help delivery partners reach the correct entrance, building, or handover point in complex urban environments.\
> **Initial target environment:** Dense Indian urban areas, including apartment societies, commercial complexes, markets, malls, hospitals, and railway stations.

---

# 1. Project Vision

Locator is an AI-powered, adaptive last-mile navigation platform designed to solve the gap between reaching an address on a map and reaching the correct physical handover point.

Traditional navigation systems primarily guide users to a destination coordinate or nearby road. In dense locations, this may not be sufficient. A delivery partner may reach the correct society but encounter multiple gates, buildings, pedestrian entrances, internal roads, or restricted access points.

Locator aims to solve this by combining:

- Precise geospatial location collection.
- Building and entrance-level mapping.
- Adaptive navigation and route recommendations.
- Customer-uploaded reference photographs.
- Visual landmark and entrance recognition.
- GPS and sensor-based location estimation.
- Dynamic pickup and handover point recommendations.
- Offline navigation.
- AI-powered multilingual communication.
- Feedback-based location intelligence.

## Core product principle

**Navigate to the correct handover point, not merely to the address coordinate.**

The system should reduce the need for delivery partners to call customers for directions by providing the necessary location context before they arrive.

## Initial users

1. **Customer:** Provides the destination, entrance details, photographs, landmarks, and preferred handover point.
2. **Delivery partner:** Receives navigation instructions, entrance photographs, route guidance, and translated communication.
3. **Administrator:** Reviews problematic locations, manages reports, and monitors system performance.

This is initially an independent product prototype. Do not assume access to Zomato, Swiggy, or other delivery-platform internal APIs. Build the system with simulated orders and delivery assignments, while keeping integration points available for future partnerships.

---

# 2. Features and Scope

## 2.1 Adaptive destination collection

When a customer creates a delivery destination, the application should collect:

- Destination coordinates.
- Address and location name.
- Building or society name.
- Preferred entrance or gate.
- Tower/building number, where applicable.
- Floor and flat number, where applicable.
- Landmark or additional instructions.
- Reference photograph.
- Preferred handover point.

The customer should be able to move the map pin manually.

Do not force customers to understand technical terms such as GPS drift, geocoding errors, or map matching.

Ask practical questions such as:

- Is there a specific entrance the delivery partner should use?
- Are there multiple gates?
- Is there a preferred pickup or handover point?
- Can you upload a photograph of the entrance?

The system should translate these responses into structured location information.

## 2.2 Photo-based visual guidance

This is one of Locator's key differentiating features.

The customer uploads a photograph of:

- The correct building entrance.
- A society gate.
- A nearby landmark.
- A building signboard.
- A specific pickup or handover location.

The delivery partner can view the photograph while approaching the destination.

### Initial implementation

1. Customer uploads an image.
2. Media service stores it in object storage.
3. The image is associated with a specific destination or entrance.
4. Delivery partner receives the image and its description.
5. The application displays the image alongside navigation instructions.

### Advanced implementation

Introduce a Vision AI service that can:

- Extract visible text from signboards.
- Identify useful landmarks and entrance characteristics.
- Generate a short description of the photograph.
- Compare a delivery partner's current camera view with the reference photograph.
- Estimate visual similarity between the reference and observed scene.
- Suggest whether the partner may be approaching the correct entrance.

Example:

Customer uploads a photograph of a gate with a blue signboard reading "Green Residency — Gate 2".

The system extracts:

- Landmark: Green Residency.
- Entrance: Gate 2.
- Visual characteristic: Blue signboard.
- OCR text: Green Residency.
- Suggested instruction: Look for the blue Green Residency Gate 2 signboard.

The rider sees the reference photograph and instruction before reaching the gate.

**Important:** Visual matching should be advisory. Never automatically declare a delivery complete or authorize access based only on AI image recognition. Keep a manual confirmation option.

Do not implement facial recognition or identity recognition. Avoid retaining unnecessary images of people, number plates, or unrelated surroundings.

## 2.3 Adaptive GPS and sensor fusion

Use multiple location signals instead of trusting a single GPS reading.

Potential inputs:

- GNSS/GPS.
- Wi-Fi positioning, when available through the operating system.
- Cellular positioning, when available.
- Accelerometer.
- Gyroscope.
- Magnetometer.
- Device-reported location accuracy.
- Previous location observations.
- Road and pedestrian network geometry.

The mobile application should collect location information using Android's location APIs and provide the navigation engine with location observations.

The system should consider:

- Current coordinates.
- Reported horizontal accuracy.
- Timestamp.
- Movement speed.
- Bearing.
- Recent location history.
- Route geometry.

Use a suitable filtering and map-matching strategy to estimate the most likely position.

Possible techniques:

- Kalman filtering.
- Particle filtering.
- Map matching.
- Dead reckoning for short periods when GPS is unavailable.

Do not assume that combining more signals always produces a more accurate location. The system must account for unreliable signals and expose an estimated accuracy/confidence value.

Example:

The phone reports a position 25 metres away from the expected road, with poor GPS accuracy. The location estimator should avoid making an aggressive route correction based on that single observation.

## 2.4 Dynamic pickup and handover points

The destination does not always need to be the building's central coordinate.

The system should support multiple possible handover points.

Examples:

- Society main gate.
- Pedestrian entrance.
- Tower entrance.
- Security cabin.
- Mall delivery entrance.
- Railway station pickup zone.
- Designated parking or loading area.
- Customer's preferred meeting point.

The customer may select a preferred point. The system may also recommend one based on accessibility, route distance, restrictions, and historical feedback.

Each handover point should contain:

- Unique identifier.
- Name.
- Latitude and longitude.
- Associated destination/building.
- Point type.
- Accessibility information.
- Opening or access restrictions, if known.
- Verification status.
- Confidence score.
- Last verified timestamp.
- Reference photographs.
- Navigation instructions.

A handover recommendation must not override a customer's explicit preference without confirmation.

## 2.5 Offline navigation

The delivery partner should be able to continue navigating when internet connectivity is poor or unavailable.

Cache the following on the device:

- Relevant offline map region.
- Current route geometry.
- Destination coordinates.
- Selected entrance and handover point.
- Customer instructions.
- Reference photographs.
- Translated instruction text.
- Nearby landmarks.
- Relevant access-point information.

Use Mapbox offline map and navigation capabilities initially.

Implement:

- Automatic caching around active destinations.
- Download progress and storage visibility.
- Cached destination information.
- Local route continuation where supported.
- Offline access to customer photographs.
- Offline instruction display.
- Automatic synchronization when connectivity returns.

Offline routing is not the same as simply displaying a previously downloaded map. The application must test whether route calculation and rerouting work without network access.

Handle stale map data explicitly. Show when cached information was last updated.

## 2.6 Multilingual communication intelligence

Include an independent communication subsystem.

Capabilities:

- Automatic language detection.
- Text translation.
- Speech-to-text.
- Text-to-speech.
- Speech translation.
- Context-aware delivery phrases.
- Suggested responses.
- Translation of customer instructions.
- Translation of delivery partner messages.

Example:

Delivery partner sends:

"I have reached the main gate."

Customer receives the translated message in their preferred language.

Example context-aware messages:

- I have reached the main entrance.
- Which gate should I use?
- I cannot access the building.
- Please come to the entrance.
- I am unable to find the tower.
- The suggested route is blocked.

Preserve names, numbers, flat numbers, gate numbers, and building identifiers during translation.

Always show the original message alongside its translation where practical.

Provide a text-based fallback when voice translation fails or connectivity is unavailable.

Keep the translation provider behind an interface so that different AI providers can be evaluated later.

---

# 3. Recommended Technology Stack

Use stable, supported versions of the following technologies. Pin exact dependency versions during implementation rather than allowing uncontrolled upgrades.

## 3.1 Mobile applications

### Delivery partner application

- Kotlin.
- Jetpack Compose.
- Android Location Services / Fused Location Provider.
- Mapbox Maps SDK.
- Mapbox Navigation SDK.
- Room Database.
- WorkManager.
- CameraX.
- Retrofit or Ktor Client.
- Kotlin Coroutines and Flow.

Why native Android: background location tracking, navigation, offline storage, sensor integration, camera access, and battery management are central to the product.

### Customer application

- React Native.
- TypeScript.
- React Navigation.
- Mapbox Maps SDK integration.
- Camera and image upload support.
- TanStack Query.
- Zustand or Redux Toolkit.

The customer application should prioritize easy destination selection and photo upload.

### Admin dashboard

- Next.js.
- React.
- TypeScript.
- Tailwind CSS.
- Mapbox GL JS.
- TanStack Query.
- Recharts.

The dashboard should support location review, entrance management, reports, and analytics.

## 3.2 Backend

Use a microservices architecture.

| Responsibility                 | Technology                        |
| ------------------------------ | --------------------------------- |
| Primary backend language       | Java 21 LTS                       |
| Backend framework              | Spring Boot                       |
| API gateway                    | Kong Gateway                      |
| Internal service communication | gRPC                              |
| External APIs                  | REST                              |
| Event streaming                | Apache Kafka                      |
| Authentication                 | Spring Security + OAuth 2.0 / JWT |
| Service discovery              | Kubernetes-native DNS             |
| API documentation              | OpenAPI / Swagger                 |
| Database migrations            | Flyway                            |

Use Java/Spring Boot for transactional and domain services.

Use Python for AI/ML and data-processing services.

## 3.3 Databases and storage

| Purpose                     | Technology |
| --------------------------- | ---------- |
| Primary relational database | PostgreSQL |
| Geospatial queries          | PostGIS    |
| Cache and live location     | Redis      |
| Event streaming             | Kafka      |
| Search and logs             | OpenSearch |
| Image and file storage      | AWS S3     |
| Local S3-compatible storage | MinIO      |
| Analytics warehouse         | ClickHouse |
| Optional vector search      | pgvector   |

Use database ownership by service. A service must not directly modify another service's tables.

For local development, use a manageable PostgreSQL deployment with separate databases or schemas and clear service ownership. Introduce separate database infrastructure as operational requirements grow.

## 3.4 AI and computer vision

- Python.
- FastAPI.
- OpenCV.
- OCR provider or OCR engine.
- Vision-language model provider abstraction.
- Image embedding model, if visual similarity is implemented.
- Pydantic.
- Background processing through Kafka consumers.

The AI layer should support multiple providers.

Do not hard-code the entire application to one vision model or translation vendor.

## 3.5 Infrastructure and DevOps

Initial development:

- Docker.
- Docker Compose.
- GitHub Actions.
- Local Kafka-compatible environment.
- MinIO.
- PostgreSQL/PostGIS.
- Redis.

Production-oriented deployment:

- Kubernetes.
- AWS EKS.
- AWS ECR.
- AWS RDS for PostgreSQL with PostGIS support verified for the selected database version.
- AWS ElastiCache for Redis.
- AWS MSK or a managed Kafka provider.
- AWS S3.
- AWS Secrets Manager.
- Terraform.
- Argo CD.
- OpenTelemetry.
- Prometheus.
- Grafana.
- Loki or an equivalent centralized logging system.

Do not deploy every component to Kubernetes during the first development phase. First make the system work reliably through Docker Compose. Keep deployment manifests ready for later use.

---

# 4. High-Level Architecture

```text
                   CUSTOMER APP
                 React Native
                       |
                       |
                 API GATEWAY
                    Kong
                       |
       +---------------+----------------+
       |               |                |
  Identity        Destination       Delivery
  Service         Service           Service
       |               |                |
       +---------------+----------------+
                       |
                 KAFKA EVENT BUS
                       |
       +---------------+----------------+
       |               |                |
  Location        Geospatial        Navigation
  Service         Service           Service
       |               |                |
       +---------------+----------------+
                       |
       +---------------+----------------+
       |               |                |
  Media Service   Vision AI        Handover
                  Service          Recommendation
                                   Service
       |
       +-------------------------------+
                       |
              Communication Service
                       |
                Translation AI
                       |
                 Kafka / WebSocket
                       |
               DELIVERY PARTNER APP
                    Kotlin
                       |
                OFFLINE STORAGE
                    Room
```

Additional services:

- Feedback Service.
- Analytics Service.
- Notification Service.
- Admin Service or Admin APIs.

The diagram represents logical responsibilities. Not every box needs to be deployed as an independent process on day one.

---

# 5. Microservices and Their Responsibilities

## 5.1 API Gateway

**Technology:** Kong Gateway.

Responsibilities:

- Route incoming API requests.
- Authentication enforcement.
- Rate limiting.
- Request validation.
- API versioning.
- Centralized access policies.

All external client applications should communicate through the gateway.

Internal services should communicate through authenticated service-to-service channels.

## 5.2 Identity Service

**Technology:** Java + Spring Boot + Spring Security.

Responsibilities:

- User registration.
- Login.
- JWT access tokens.
- Refresh tokens.
- Roles and permissions.
- Customer, rider, and administrator profiles.
- Preferred language.
- Account management.

Roles:

- CUSTOMER.
- DELIVERY_PARTNER.
- ADMIN.

## 5.3 Destination Service

**Technology:** Java + Spring Boot + PostgreSQL.

Responsibilities:

- Create and update delivery destinations.
- Store customer address details.
- Store tower, building, floor, and flat information.
- Associate destinations with entrances and handover points.
- Maintain destination preferences.
- Manage destination verification status.

This service owns the logical delivery destination.

## 5.4 Location Service

**Technology:** Java + Spring Boot + Kafka + Redis.

Responsibilities:

- Receive delivery partner location updates.
- Validate timestamps and coordinates.
- Store current location in Redis.
- Publish relevant location events.
- Maintain sampled location history.
- Track location accuracy and freshness.
- Support live location sharing.

Do not send every raw GPS observation to every backend service.

Use a controlled ingestion pipeline, Redis for the latest state, and Kafka for relevant events.

## 5.5 Geospatial Service

**Technology:** Java + Spring Boot + PostgreSQL + PostGIS.

Responsibilities:

- Store buildings.
- Store entrances and gates.
- Store handover points.
- Store access paths.
- Store pedestrian connections.
- Perform proximity queries.
- Find nearby verified locations.
- Validate coordinate relationships.
- Support geofencing.

This is a core service because the quality of the location data is one of Locator's primary differentiators.

### Initial entities

- Building.
- Entrance.
- HandoverPoint.
- Landmark.
- AccessPath.
- DestinationLocation.
- LocationVerification.
- LocationReport.

Represent complex internal paths as a graph when sufficient data is available.

For example, a railway station may contain:

```text
Station
  |
  +-- Main Entrance
  |
  +-- Secondary Entrance
  |
  +-- Ticket Hall
  |
  +-- Footbridge
  |
  +-- Platform Access
  |
  +-- Designated Pickup Zone
```

Do not assume that GPS alone can provide accurate indoor positioning.

## 5.6 Navigation Service

**Technology:** Java + Spring Boot.

Responsibilities:

- Request routes from the navigation provider.
- Select the appropriate destination point.
- Generate routes to entrances and handover points.
- Manage route alternatives.
- Store route metadata.
- Support route recalculation.
- Return navigation instructions.
- Integrate with the Android Navigation SDK.

Use a provider abstraction:

```text
NavigationProvider
    |
    +-- MapboxNavigationProvider
    |
    +-- GoogleNavigationProvider (future)
```

The application should not depend directly on a particular provider's response format.

## 5.7 Media Service

**Technology:** Java + Spring Boot + S3/MinIO.

Responsibilities:

- Issue secure upload URLs.
- Validate uploaded file types and sizes.
- Store photographs.
- Associate images with destinations, entrances, or handover points.
- Generate thumbnails.
- Manage image metadata.
- Control access and retention.

Use signed upload/download URLs.

Do not transfer large image files through Kafka or store image binaries directly in PostgreSQL.

Kafka events should contain references to stored objects, not image contents.

## 5.8 Vision AI Service

**Technology:** Python + FastAPI + OpenCV + vision model provider abstraction.

Responsibilities:

- Analyze customer-uploaded photographs.
- Extract visible signboard text.
- Generate landmark descriptions.
- Identify useful entrance characteristics.
- Generate structured location clues.
- Optionally compare a rider's camera image with the stored reference image.

Example output:

```json
{
  "landmarks": [
    "Blue entrance signboard",
    "Security cabin"
  ],
  "detected_text": [
    "Green Residency",
    "Gate 2"
  ],
  "description": "A blue signboard beside a gated entrance.",
  "suggested_instruction": "Look for the blue Green Residency Gate 2 signboard.",
  "confidence": 0.91
}
```

This is an illustrative response schema. Confidence must be produced and calibrated by the actual model or processing pipeline; do not invent confidence values.

Use structured output validation.

The Vision AI service should never directly update verified building or entrance data. It produces suggestions that must be reviewed or confirmed.

## 5.9 Handover Recommendation Service

**Technology:** Java + Spring Boot initially; Python ML integration later.

Responsibilities:

- Identify candidate handover points.
- Rank candidate points.
- Consider walking distance.
- Consider accessibility.
- Consider known access restrictions.
- Consider customer preference.
- Consider verification status.
- Consider historical delivery feedback.

Example:

A customer selects an apartment complex. The system identifies three possible points:

1. Main visitor gate.
2. Tower entrance.
3. Security cabin.

The system recommends the most suitable point based on available information.

Start with a transparent rule-based scoring model. Introduce machine learning only when sufficient reliable delivery data exists.

## 5.10 Communication Service

**Technology:** Java + Spring Boot + WebSocket.

Responsibilities:

- Manage conversations between customer and delivery partner.
- Store messages.
- Deliver messages in real time.
- Trigger translation.
- Maintain message delivery status.
- Support multilingual templates.
- Provide offline message synchronization.

## 5.11 Translation AI Service

**Technology:** Python + FastAPI.

Responsibilities:

- Language detection.
- Text translation.
- Speech transcription.
- Speech translation.
- Text-to-speech.
- Delivery-specific terminology.
- Structured extraction from voice instructions.

Keep the translation provider replaceable.

Always preserve the original message.

## 5.12 Feedback Service

**Technology:** Java + Spring Boot + PostgreSQL + Kafka.

Responsibilities:

- Incorrect entrance reports.
- Incorrect route reports.
- Inaccessible path reports.
- Wrong handover point reports.
- Outdated photograph reports.
- Location verification.
- Moderation and review.

A single rider report must not automatically make a location verified.

## 5.13 Analytics Service

**Technology:** Python + ClickHouse.

Responsibilities:

- Delivery approach time.
- Arrival-to-handover time.
- Incorrect entrance frequency.
- Navigation failure rate.
- GPS accuracy trends.
- Offline navigation usage.
- Translation usage.
- Handover recommendation success.
- Frequently reported problematic locations.

Use these metrics to identify where Locator is improving delivery outcomes.

---

# 6. Event-Driven Architecture

Use Kafka for asynchronous communication between services.

Initial event names:

```text
UserRegistered
DestinationCreated
DestinationUpdated
EntranceSelected
ReferenceImageUploaded
ImageAnalysisRequested
ImageAnalysisCompleted
DeliveryAssigned
DeliveryPartnerLocationUpdated
DeliveryPartnerNearDestination
RouteGenerated
HandoverPointRecommended
HandoverPointSelected
IncorrectEntranceReported
NavigationIssueReported
TranslationRequested
MessageTranslated
HandoverCompleted
```

Use versioned event schemas.

Example:

```json
{
  "eventId": "uuid",
  "eventType": "ReferenceImageUploaded",
  "eventVersion": 1,
  "occurredAt": "ISO-8601 timestamp",
  "aggregateId": "destination-or-entrance-id",
  "payload": {
    "imageId": "uuid",
    "destinationId": "uuid",
    "storageKey": "private/object/key"
  }
}
```

Requirements:

- Consumers must be idempotent.
- Implement retries.
- Use dead-letter topics for failed processing.
- Use the transactional outbox pattern where database changes must reliably produce events.
- Do not assume Kafka provides exactly-once business processing automatically.
- Do not publish sensitive personal data unnecessarily.

---

# 7. Data Model

Use PostgreSQL and PostGIS for the main geospatial data.

Initial entities:

### User

```text
id
name
email
phone
role
preferred_language
created_at
updated_at
```

### Destination

```text
id
customer_id
name
address
building_name
tower
floor
flat_number
latitude
longitude
location_accuracy
created_at
updated_at
```

### Building

```text
id
name
address
boundary_geometry
category
verification_status
created_at
updated_at
```

### Entrance

```text
id
building_id
name
entrance_type
latitude
longitude
accessibility_metadata
access_restrictions
verification_status
confidence_score
last_verified_at
```

### HandoverPoint

```text
id
building_id
name
point_type
latitude
longitude
accessibility_metadata
verification_status
confidence_score
last_verified_at
```

### ReferenceImage

```text
id
owner_id
destination_id
entrance_id
handover_point_id
storage_key
description
analysis_status
created_at
expires_at
```

### AccessPath

```text
id
building_id
source_node_id
destination_node_id
path_geometry
path_type
accessibility_metadata
verification_status
```

### Delivery

```text
id
customer_id
delivery_partner_id
destination_id
selected_handover_point_id
status
created_at
completed_at
```

### LocationObservation

```text
id
delivery_partner_id
latitude
longitude
accuracy_meters
speed
bearing
recorded_at
```

### LocationReport

```text
id
reporter_id
building_id
entrance_id
handover_point_id
report_type
description
verification_status
created_at
```

Use UUID identifiers where appropriate.

Use PostGIS geometry/geography types for spatial data instead of treating all coordinates as ordinary strings.

Do not store passwords in plaintext.

Do not store unnecessary location history indefinitely. Define retention policies and access controls.

---

# 8. API Design

Use versioned REST APIs for external clients.

Base path:

```text
/api/v1
```

Example endpoints:

### Authentication

```http
POST /api/v1/auth/register
POST /api/v1/auth/login
POST /api/v1/auth/refresh
POST /api/v1/auth/logout
```

### Destinations

```http
POST /api/v1/destinations
GET  /api/v1/destinations/{id}
PUT  /api/v1/destinations/{id}
POST /api/v1/destinations/{id}/entrances
GET  /api/v1/destinations/{id}/handover-points
```

### Media

```http
POST /api/v1/media/upload-url
POST /api/v1/media/{id}/complete
GET  /api/v1/media/{id}
```

### Location

```http
POST /api/v1/locations/updates
GET  /api/v1/deliveries/{id}/live-location
```

### Navigation

```http
POST /api/v1/navigation/routes
GET  /api/v1/navigation/routes/{id}
POST /api/v1/navigation/routes/{id}/recalculate
```

### Handover points

```http
GET  /api/v1/handover-points/recommendations
POST /api/v1/handover-points/{id}/select
```

### Feedback

```http
POST /api/v1/feedback/location-report
POST /api/v1/feedback/navigation-report
POST /api/v1/feedback/image-report
```

### Communication

```http
POST /api/v1/messages
GET  /api/v1/conversations/{id}/messages
POST /api/v1/translation/text
POST /api/v1/translation/speech
```

The API Gateway should expose only the required public endpoints. Internal service APIs must not be exposed directly to mobile applications.

---

# 9. Repository Structure

Use a monorepo initially. This makes coordinated development, shared contracts, local development, and integration testing easier.

Recommended structure:

```text
locator/
│
├── README.md
├── CONTRIBUTING.md
├── .gitignore
├── .editorconfig
├── .env.example
├── docker-compose.yml
│
├── apps/
│   │
│   ├── customer-app/
│   │   ├── src/
│   │   │   ├── app/
│   │   │   ├── components/
│   │   │   ├── features/
│   │   │   │   ├── authentication/
│   │   │   │   ├── destinations/
│   │   │   │   ├── photo-upload/
│   │   │   │   ├── handover-points/
│   │   │   │   └── communication/
│   │   │   ├── services/
│   │   │   ├── hooks/
│   │   │   ├── store/
│   │   │   └── types/
│   │   └── package.json
│   │
│   ├── delivery-app/
│   │   ├── app/
│   │   ├── core/
│   │   │   ├── network/
│   │   │   ├── database/
│   │   │   ├── location/
│   │   │   ├── navigation/
│   │   │   └── offline/
│   │   ├── feature/
│   │   │   ├── authentication/
│   │   │   ├── delivery/
│   │   │   ├── map/
│   │   │   ├── visual-guidance/
│   │   │   ├── handover/
│   │   │   ├── communication/
│   │   │   └── feedback/
│   │   └── build.gradle.kts
│   │
│   └── admin-dashboard/
│       ├── src/
│       │   ├── app/
│       │   ├── components/
│       │   ├── features/
│       │   ├── services/
│       │   └── types/
│       └── package.json
│
├── services/
│   │
│   ├── api-gateway/
│   │
│   ├── identity-service/
│   │
│   ├── destination-service/
│   │
│   ├── delivery-service/
│   │
│   ├── location-service/
│   │
│   ├── geospatial-service/
│   │
│   ├── navigation-service/
│   │
│   ├── media-service/
│   │
│   ├── vision-ai-service/
│   │
│   ├── handover-service/
│   │
│   ├── communication-service/
│   │
│   ├── translation-ai-service/
│   │
│   ├── feedback-service/
│   │
│   └── analytics-service/
│
├── shared/
│   ├── event-schemas/
│   ├── api-contracts/
│   ├── protobuf/
│   ├── common-java/
│   └── common-python/
│
├── infrastructure/
│   ├── docker/
│   ├── kong/
│   ├── kafka/
│   ├── postgres/
│   ├── redis/
│   ├── minio/
│   ├── monitoring/
│   ├── terraform/
│   └── kubernetes/
│
├── docs/
│   ├── architecture/
│   ├── api/
│   ├── database/
│   ├── event-catalog/
│   ├── security/
│   └── decisions/
│
└── scripts/
    ├── dev/
    ├── database/
    └── testing/
```

Each Java service should have its own Gradle Kotlin DSL (`build.gradle.kts`) build, application configuration, tests, Dockerfile, and database migration directory.

Each Python service should have its own dependency configuration, application entry point, tests, and Dockerfile.

Avoid one giant shared backend module. Shared code should contain only genuinely reusable contracts and utilities.

---

# 10. Internal Structure of a Java Microservice

Use a consistent structure across Java services.

Example: `destination-service`

```text
destination-service/
│
├── src/
│   ├── main/
│   │   ├── java/com/locator/destination/
│   │   │   ├── DestinationServiceApplication.java
│   │   │   │
│   │   │   ├── controller/
│   │   │   ├── dto/
│   │   │   │   ├── request/
│   │   │   │   └── response/
│   │   │   │
│   │   │   ├── domain/
│   │   │   │   ├── entity/
│   │   │   │   ├── model/
│   │   │   │   └── event/
│   │   │   │
│   │   │   ├── repository/
│   │   │   ├── service/
│   │   │   ├── mapper/
│   │   │   ├── client/
│   │   │   ├── messaging/
│   │   │   ├── config/
│   │   │   ├── exception/
│   │   │   └── security/
│   │   │
│   │   └── resources/
│   │       ├── application.yml
│   │       └── db/migration/
│   │
│   └── test/
│       └── java/com/locator/destination/
│
├── Dockerfile
├── build.gradle.kts
└── README.md
```

Use:

- Controller layer for HTTP endpoints.
- Service layer for business logic.
- Repository layer for persistence.
- DTOs for API contracts.
- Domain models for business concepts.
- Messaging layer for Kafka.
- Client layer for external/internal service calls.
- Flyway for schema migrations.

Do not put business logic in controllers.

---

# 11. Core User Flows

## Flow A: Customer creates a destination

1. Customer logs in.
2. Customer searches for an address.
3. Customer adjusts the map pin if necessary.
4. Customer selects the building or society.
5. Customer selects or creates an entrance.
6. Customer optionally uploads a reference photograph.
7. Customer selects a preferred handover point.
8. Destination service saves the destination.
9. Media service stores the image.
10. Vision AI analyzes the photograph asynchronously.
11. Customer sees the saved destination and its current verification status.

## Flow B: Delivery partner starts navigation

1. Delivery partner logs in.
2. Delivery is assigned.
3. Application downloads destination information.
4. Navigation service obtains a route.
5. Application receives the selected entrance and handover point.
6. Reference photograph and instructions become available.
7. Offline data is cached.
8. Delivery partner starts navigation.

## Flow C: Delivery partner approaches a complex location

1. Mobile application sends location observations.
2. Location estimator calculates an estimated position.
3. Navigation SDK updates the route.
4. Application displays the customer's reference photograph.
5. The rider can compare the real entrance with the reference.
6. Optional visual matching provides an advisory suggestion.
7. The rider confirms the correct entrance.
8. The application guides the rider to the handover point.

## Flow D: Dynamic handover recommendation

1. Customer selects a large destination.
2. Handover service retrieves available candidate points.
3. Candidates are evaluated.
4. The best available point is recommended.
5. Customer confirms the point.
6. Delivery partner receives the selected point.
7. Navigation service routes to it.

## Flow E: Offline operation

1. Delivery is assigned while connectivity is available.
2. Destination, route, instructions, and images are cached.
3. Connectivity is lost.
4. Application continues using cached data and supported offline routing.
5. Delivery partner can still view destination information.
6. New feedback and queued updates are stored locally.
7. When connectivity returns, synchronization resumes.
8. Conflicts are resolved using explicit server-side rules.

## Flow F: Multilingual communication

1. Customer and delivery partner have preferred languages.
2. A message is sent.
3. Communication service requests translation.
4. Translation service detects or uses the source language.
5. Translated message is returned.
6. Original and translated versions are displayed.
7. The recipient can respond in their preferred language.

---

# 12. Development Strategy

Build the product incrementally.

Do not attempt to implement every service and AI feature simultaneously.

Recommended order:

| Phase | Scope                                           |
| ----- | ----------------------------------------------- |
| 0     | Architecture and repository foundation          |
| 1     | Infrastructure, API gateway, contracts          |
| 2     | Identity, destination, and delivery services    |
| 3     | Customer application and destination collection |
| 4     | Geospatial data and entrance management         |
| 5     | Delivery application and basic navigation       |
| 6     | Photo upload and visual guidance                |
| 7     | GPS and sensor-based location improvements      |
| 8     | Dynamic handover recommendations                |
| 9     | Offline navigation and synchronization          |
| 10    | Communication and AI translation                |
| 11    | Feedback, analytics, and administration         |
| 12    | Integration testing, security, and deployment   |

Every phase must be independently testable.

Do not begin the next phase until the current phase's acceptance criteria are satisfied or explicitly documented as incomplete.

---

# 13. Antigravity Implementation Instructions

The following prompts are intended to be executed sequentially.

**Important instructions for Antigravity:**

- Treat this README as the source of truth.
- Work inside the existing repository.
- Inspect existing files before modifying anything.
- Do not overwrite working code unnecessarily.
- Do not invent API keys, credentials, or service responses.
- Use environment variables for secrets.
- Generate real, runnable code rather than pseudocode.
- Include tests with each meaningful implementation.
- Keep services independently buildable.
- Update documentation as implementation progresses.
- Do not skip failed tests or hide errors.
- Do not silently change the architecture.
- If a requirement is ambiguous, explain the ambiguity and propose a solution before making a major change.
- After every phase, report created/modified files, commands executed, tests passed, tests failed, and remaining work.
- If a phase is too large, split it into smaller substeps and complete them in order.
- Never claim a feature is complete merely because its UI has been created.

---

# 14. Sequential Antigravity Prompts

## PROMPT 0 — Repository inspection and implementation planning

```text
You are the lead software architect and senior engineer for Locator, an AI-powered last-mile navigation platform.

Read README.md and docs/ARCHITECTURE.md before doing anything.

First inspect the current repository:
- List existing files and directories.
- Identify existing languages, frameworks, and dependencies.
- Identify existing implementation work.
- Detect incomplete or conflicting architecture.
- Identify environment and build configuration.

Do not modify any files yet.

Prepare an implementation plan covering:
1. Monorepo structure.
2. Microservice boundaries.
3. Technology choices.
4. Local development environment.
5. Database ownership.
6. API and event contracts.
7. Security.
8. Testing.
9. Deployment strategy.

Identify any technical incompatibilities or assumptions that need decisions.

Do not create unnecessary microservices.
Do not generate placeholder implementations just to make the architecture appear complete.

Return:
- Repository assessment.
- Proposed implementation order.
- Files and directories to create.
- Important technical risks.
- Questions that genuinely block implementation.

Wait for approval before implementing.
```

## PROMPT 1 — Initialize the monorepo and development infrastructure

```text
Implement Phase 0 and Phase 1 of the Locator project.

Create the monorepo structure described in README.md.

Set up:
- Docker Compose.
- PostgreSQL with PostGIS.
- Redis.
- Kafka.
- MinIO.
- Kong API Gateway.
- Local development networking.
- Health checks.
- Persistent volumes.
- Environment variable configuration.

Create:
- .env.example.
- .gitignore.
- CONTRIBUTING.md.
- Infrastructure documentation.
- A root-level development guide.

Requirements:
- Do not commit secrets.
- Do not hard-code credentials.
- Use sensible local development defaults.
- Pin compatible container image versions.
- Configure service health checks and startup dependencies.
- Ensure containers can communicate using service names.
- Keep the setup reproducible.

Do not create all backend microservices yet.

Run docker compose validation and start the infrastructure where possible.

Report:
- Files created.
- Services available.
- Ports.
- Commands to start and stop the environment.
- Health-check results.
- Any errors.
```

## PROMPT 2 — Establish API contracts and event schemas

```text
Implement the shared contracts layer for Locator.

Create:
- REST API conventions.
- OpenAPI specifications.
- Protobuf definitions for internal gRPC communication where appropriate.
- Kafka event schemas.
- Shared error response format.
- Pagination conventions.
- Correlation ID conventions.
- API versioning rules.

Define initial contracts for:
- Identity.
- Destination.
- Delivery.
- Location.
- Geospatial.
- Navigation.
- Media.
- Handover recommendation.
- Communication.
- Feedback.

Define versioned event schemas for:
- DestinationCreated.
- EntranceSelected.
- ReferenceImageUploaded.
- ImageAnalysisRequested.
- ImageAnalysisCompleted.
- DeliveryAssigned.
- DeliveryPartnerLocationUpdated.
- RouteGenerated.
- HandoverPointRecommended.
- HandoverPointSelected.
- IncorrectEntranceReported.
- HandoverCompleted.

Use consistent UUID identifiers and ISO-8601 timestamps.

Do not implement business services yet.

Validate generated schemas and document the API/event contracts.
```

## PROMPT 3 — Implement Identity Service

```text
Implement the Locator Identity Service.

Technology:
- Java 21.
- Spring Boot.
- Spring Security.
- PostgreSQL.
- Flyway.
- JWT authentication.

Features:
- User registration.
- Login.
- Password hashing.
- Access token generation.
- Refresh token handling.
- Logout.
- User profile retrieval.
- Preferred language.
- Role-based authorization.

Roles:
- CUSTOMER.
- DELIVERY_PARTNER.
- ADMIN.

Requirements:
- Secure password hashing.
- Input validation.
- Proper exception handling.
- Database migrations.
- Unit and integration tests.
- OpenAPI documentation.
- Dockerfile.
- Health endpoint.
- Structured logging.

Do not store passwords in plaintext.
Do not hard-code JWT secrets.
Use environment variables.

Implement only the Identity Service.

Verify:
- Registration.
- Duplicate user handling.
- Login.
- Invalid credentials.
- Token expiration.
- Refresh behavior.
- Role authorization.

Provide commands to run and test the service.
```

## PROMPT 4 — Implement Destination and Delivery Services

```text
Implement Destination Service and Delivery Service.

Destination Service responsibilities:
- Create destinations.
- Update destinations.
- Retrieve destinations.
- Store address and coordinates.
- Store building, tower, floor, and flat information.
- Store preferred entrance references.
- Store preferred handover point references.

Delivery Service responsibilities:
- Create simulated delivery assignments.
- Associate customer, delivery partner, and destination.
- Maintain delivery status.
- Retrieve delivery details.
- Support assignment and completion workflows.

Use:
- Java 21.
- Spring Boot.
- PostgreSQL.
- Flyway.
- Kafka.

Follow database ownership principles.

Do not allow one service to access another service's database tables directly.

Publish relevant domain events using reliable event publishing.

Add:
- Validation.
- Unit tests.
- Integration tests.
- API documentation.
- Dockerfiles.
- Health endpoints.

Use simulated delivery assignments. Do not integrate external delivery platforms.

Demonstrate a complete flow:
Customer creates destination -> delivery is created -> delivery partner retrieves assignment.
```

## PROMPT 5 — Implement Customer Application

```text
Implement the initial Locator Customer Application.

Technology:
- React Native.
- TypeScript.
- Mapbox Maps integration.
- TanStack Query.
- A suitable state management library.

Screens:
1. Login and registration.
2. Customer home.
3. Destination search.
4. Map-based pin selection.
5. Address details.
6. Building and tower details.
7. Entrance selection.
8. Handover point selection.
9. Reference photo upload.
10. Destination summary.

Requirements:
- Connect to the real backend APIs.
- Use environment-based API configuration.
- Implement loading and error states.
- Validate forms.
- Allow manual coordinate adjustment.
- Support image preview before upload.
- Do not use fake backend responses.
- Keep components reusable.
- Make the interface suitable for real mobile devices.

Initially, entrance and handover point lists can be populated from the backend's real APIs.

Do not implement visual AI analysis inside the mobile application. That belongs to the backend Vision AI Service.

Provide build and run instructions.
```

## PROMPT 6 — Implement Geospatial Service

```text
Implement the Locator Geospatial Service.

Technology:
- Java 21.
- Spring Boot.
- PostgreSQL.
- PostGIS.
- Flyway.

Implement domain models and APIs for:
- Buildings.
- Entrances.
- Handover points.
- Landmarks.
- Access paths.
- Location verification.
- Location reports.

Implement:
- Create and update locations.
- Query nearby entrances.
- Query nearby handover points.
- Retrieve building information.
- Validate coordinates.
- Spatial distance queries.
- Basic geofence queries.

Use proper PostGIS geometry/geography types and spatial indexes.

Support verification statuses:
- UNVERIFIED.
- PENDING_REVIEW.
- VERIFIED.
- REJECTED.
- STALE.

Do not automatically mark a location as verified when a customer uploads it.

Add database migrations, API documentation, and integration tests.

Create sample seed data for a fictional apartment complex and a fictional railway station.

Demonstrate how a single destination can have multiple entrances and handover points.
```

## PROMPT 7 — Implement Media Service and photo upload

```text
Implement the Locator Media Service.

Technology:
- Java 21.
- Spring Boot.
- AWS S3-compatible storage.
- MinIO for local development.
- PostgreSQL.

Features:
- Generate secure upload URLs.
- Upload image metadata.
- Complete an upload.
- Retrieve authorized image URLs.
- Associate images with destinations, entrances, and handover points.
- Validate image type and size.
- Support image deletion and retention policies.

Requirements:
- Do not store binary images in PostgreSQL.
- Use signed URLs.
- Validate file type instead of trusting file extensions.
- Restrict access to authorized users.
- Do not expose private storage buckets publicly.
- Generate thumbnails where appropriate.
- Include integration tests using MinIO.

Connect the Customer Application's photo upload flow to the actual Media Service.

Demonstrate:
Customer uploads entrance photo -> Media Service stores it -> photo is associated with the selected entrance -> authorized delivery partner can retrieve it.
```

## PROMPT 8 — Implement Vision AI Service

```text
Implement the Locator Vision AI Service.

Technology:
- Python.
- FastAPI.
- Pydantic.
- OpenCV.
- OCR integration.
- Provider-independent vision model adapter.
- Kafka consumer and producer.

Capabilities:
1. Analyze uploaded entrance photographs.
2. Extract visible signboard text.
3. Identify useful visual landmarks.
4. Generate a concise visual description.
5. Produce structured navigation clues.
6. Optionally compare two photographs for visual similarity.

Example:
A customer uploads an image of an entrance.
The service identifies visible text, a gate number, a signboard, and other useful landmarks.

Define a validated structured response schema.

The service should receive image references or authorized image URLs, not large image binaries through Kafka.

Implement asynchronous image processing:
ReferenceImageUploaded -> ImageAnalysisRequested -> Vision AI processing -> ImageAnalysisCompleted.

Requirements:
- Keep the model provider replaceable.
- Never hard-code API keys.
- Validate all model output.
- Handle timeouts and provider errors.
- Support retryable failures.
- Do not allow AI output to directly modify verified geospatial records.
- Do not implement facial recognition.
- Avoid unnecessary storage of raw images.
- Include tests with mock providers.

For development, provide a mock provider so the complete workflow can be tested without a paid AI API key.

Document how to configure a real provider.
```

## PROMPT 9 — Implement Location Service and sensor fusion

```text
Implement the Locator Location Service and delivery-app location collection.

Backend:
- Java 21.
- Spring Boot.
- Kafka.
- Redis.
- PostgreSQL.

Android:
- Kotlin.
- Android Location Services.
- Sensor APIs.
- Coroutines and Flow.

Backend requirements:
- Receive location updates.
- Validate coordinate ranges.
- Validate timestamps.
- Track reported accuracy.
- Maintain latest location in Redis.
- Publish relevant location events.
- Store sampled location history.
- Support live delivery tracking.

Android requirements:
- Request location permissions correctly.
- Handle foreground and background location rules.
- Collect coordinates, accuracy, speed, bearing, and timestamps.
- Handle poor GPS accuracy.
- Respect battery constraints.
- Avoid unnecessary high-frequency network updates.

Implement an initial location estimation pipeline.

Evaluate:
- Kalman filtering.
- Map matching.
- Dead reckoning for short periods.

Do not claim that sensor fusion guarantees exact indoor positioning.

Expose estimated location and confidence/accuracy metadata to the navigation layer.

Add tests for stale, noisy, and inaccurate location observations.
```

## PROMPT 10 — Implement Navigation Service and Android navigation

```text
Implement the Locator Navigation Service and integrate navigation into the Delivery Partner Android Application.

Backend:
- Java 21.
- Spring Boot.
- Navigation provider abstraction.

Android:
- Kotlin.
- Jetpack Compose.
- Mapbox Navigation SDK.

Implement:
- Route requests.
- Destination selection.
- Entrance-level routing.
- Handover-point routing.
- Route alternatives where supported.
- Route recalculation.
- Off-route handling.
- Navigation progress.
- Arrival detection.

Create a provider interface:

NavigationProvider

Implement:

MapboxNavigationProvider

Keep the interface extensible for a future Google Navigation provider.

Important:
The backend should manage route and destination context.
The Android SDK should handle turn-by-turn navigation and device-side navigation functionality.

Do not expose provider-specific models throughout the entire application.

Demonstrate:
Delivery assignment -> retrieve destination -> choose correct entrance/handover point -> request route -> start navigation -> reach destination.

Add tests for route selection, provider errors, and invalid destinations.

Document all required external API keys and SDK configuration.
```

## PROMPT 11 — Implement Dynamic Handover Recommendation

```text
Implement the Locator Handover Recommendation Service.

Technology:
- Java 21.
- Spring Boot.
- PostgreSQL/PostGIS.

Implement an initial rule-based recommendation engine.

Candidate points may include:
- Main gate.
- Pedestrian entrance.
- Tower entrance.
- Security cabin.
- Designated pickup zone.
- Customer-selected meeting point.

Evaluate candidates using:
- Distance.
- Accessibility.
- Access restrictions.
- Verification status.
- Customer preference.
- Available location information.
- Historical feedback when available.

Return:
- Candidate points.
- Ranking.
- Explanation.
- Relevant restrictions.
- Verification information.

Do not invent accessibility or access information.

Do not recommend restricted or inaccessible points as valid alternatives.

A customer's explicit choice should take priority unless the point is known to be unavailable or unsafe. Explain any exception.

Start with a transparent scoring model.

Keep the scoring logic modular so machine learning can be introduced later.

Add tests for ranking, customer preference, restricted entrances, and missing data.

Connect the recommendation service to the Customer and Delivery Partner Applications.
```

## PROMPT 12 — Implement Offline Navigation

```text
Implement offline functionality in the Delivery Partner Android Application.

Technology:
- Kotlin.
- Room.
- WorkManager.
- Mapbox Navigation SDK offline functionality.

Requirements:
- Cache destination information.
- Cache selected entrance.
- Cache handover point.
- Cache route information.
- Cache relevant reference photographs.
- Cache visual instructions.
- Cache translated text templates.
- Download required offline map and navigation data.
- Show download progress.
- Display storage usage.
- Handle expired or stale cached data.
- Synchronize queued changes when connectivity returns.

Implement clear offline states:
- ONLINE.
- LIMITED_CONNECTIVITY.
- OFFLINE.
- SYNC_PENDING.
- SYNCED.

The application must not silently assume that a cached map guarantees successful offline routing.

Test in airplane mode:
1. Download destination data while online.
2. Start navigation.
3. Disable connectivity.
4. Continue using supported offline navigation.
5. Open the reference photograph.
6. View instructions.
7. Record a feedback report.
8. Restore connectivity.
9. Verify synchronization.

Handle conflicts explicitly and avoid duplicate submissions.
```

## PROMPT 13 — Implement Communication and Translation AI

```text
Implement Locator Communication Service and Translation AI Service.

Communication Service:
- Java 21.
- Spring Boot.
- WebSocket.
- PostgreSQL.
- Kafka.

Translation Service:
- Python.
- FastAPI.
- Provider-independent AI adapters.

Implement:
- Customer and delivery partner conversations.
- Real-time text messaging.
- Language detection.
- Text translation.
- Speech-to-text.
- Speech translation.
- Text-to-speech.
- Context-aware delivery templates.
- Original and translated message display.
- Message delivery status.

Support a configurable list of Indian languages.

Use realistic language-pair testing, including Hindi, Tamil, Telugu, Kannada, and Marathi.

Preserve:
- Gate numbers.
- Tower names.
- Flat numbers.
- Addresses.
- Landmark names.
- Numeric instructions.

Provide a mock translation provider for local development.

Do not hard-code provider credentials.

Implement a text-based fallback when voice translation is unavailable.

Require explicit microphone permission and explain audio usage.

Do not store audio recordings unnecessarily.

Test translation failures, unsupported languages, code-switching, and delayed network responses.

Connect both mobile applications to the communication APIs.
```

## PROMPT 14 — Implement Feedback and verification

```text
Implement the Locator Feedback Service.

Technology:
- Java 21.
- Spring Boot.
- PostgreSQL.
- Kafka.

Support reports for:
- Incorrect entrance.
- Wrong handover point.
- Inaccessible path.
- Incorrect photograph.
- Outdated information.
- Incorrect location coordinates.
- Navigation failure.

Implement:
- Report submission.
- Report status.
- Verification workflow.
- Admin review.
- Location correction proposals.
- Audit history.

Do not automatically trust a single report.

Support:
- PENDING_REVIEW.
- VERIFIED.
- REJECTED.
- NEEDS_MORE_INFORMATION.

When multiple reports indicate a problem, make the location eligible for review.

Add a clear audit trail showing who changed location data and why.

Connect feedback to the Admin Dashboard.
```

## PROMPT 15 — Implement Admin Dashboard and analytics

```text
Implement the Locator Admin Dashboard and Analytics Service.

Admin Dashboard:
- Next.js.
- TypeScript.
- Tailwind CSS.
- Mapbox GL JS.

Analytics:
- Python.
- ClickHouse.
- Kafka consumers.

Dashboard capabilities:
1. View buildings and entrances on a map.
2. View handover points.
3. Review uploaded photographs.
4. View AI-generated visual descriptions.
5. Review location reports.
6. Verify or reject location corrections.
7. View problematic destinations.
8. View navigation metrics.
9. View handover recommendation performance.
10. View translation usage and errors.

Analytics should include:
- Time from destination arrival to handover.
- Incorrect entrance reports.
- Navigation failure rate.
- GPS accuracy distribution.
- Offline usage.
- Handover recommendation acceptance.
- Most frequently reported locations.

Use real backend data.

Do not fabricate analytics figures.

Protect administrator endpoints using role-based authorization.
```

## PROMPT 16 — Full integration and end-to-end testing

```text
Perform a complete integration review of Locator.

Inspect every application and microservice.

Verify:
- Identity and authentication.
- Customer destination creation.
- Entrance and handover point selection.
- Image upload.
- Vision AI analysis.
- Delivery assignment.
- Location updates.
- Navigation.
- Handover recommendations.
- Offline caching.
- Communication.
- Translation.
- Feedback.
- Admin verification.

Create end-to-end test scenarios.

At minimum, test:

Scenario 1:
Customer creates a destination and uploads an entrance photograph. A delivery partner receives the assignment, views the photograph, and navigates to the selected entrance.

Scenario 2:
A destination has three entrances. The system routes the delivery partner to the customer-selected entrance.

Scenario 3:
GPS accuracy deteriorates. The application handles uncertain location observations without making aggressive incorrect route changes.

Scenario 4:
The recommended handover point is inaccessible. The system allows the user to select a valid alternative.

Scenario 5:
Connectivity is lost after route download. Cached navigation information and supported offline routing remain usable.

Scenario 6:
Customer and delivery partner use different languages. Messages are translated while original messages remain accessible.

Scenario 7:
A rider reports an incorrect entrance. The report reaches the administrator and is not automatically treated as verified.

Fix integration failures.

Do not mark tests as passed unless they actually execute successfully.

Provide a complete test report and list unresolved issues.
```

## PROMPT 17 — Security, performance, and production readiness

```text
Perform a production-readiness review of Locator.

Review:
- Authentication.
- Authorization.
- API security.
- Input validation.
- File upload security.
- Image access permissions.
- Location data privacy.
- Personal data retention.
- Kafka security.
- Database access.
- Secret management.
- Rate limiting.
- Error handling.
- Logging.
- Monitoring.
- Distributed tracing.
- Service health checks.
- Retry and dead-letter handling.
- Idempotency.
- Database migrations.

Performance review:
- Location ingestion throughput.
- Kafka consumer lag.
- Redis performance.
- PostGIS query performance.
- Image-processing latency.
- Navigation API latency.
- WebSocket connection handling.
- Mobile battery consumption.
- Offline storage usage.

Add:
- OpenTelemetry instrumentation.
- Prometheus metrics.
- Grafana dashboards.
- Centralized logging.
- Readiness and liveness checks.
- Load tests for critical APIs.

Prepare Kubernetes manifests and deployment documentation.

Do not deploy to a paid cloud environment without explicit approval.

Provide:
1. Security findings.
2. Performance findings.
3. Reliability findings.
4. Deployment instructions.
5. Remaining production risks.
6. Recommended next steps.
```

---

# 15. Definition of Done

A feature is complete only when:

- Its backend implementation exists.
- Its database migrations work.
- Its API contract is documented.
- Its frontend integration works.
- Validation and error handling exist.
- Relevant tests pass.
- It has no hard-coded secrets.
- It has been tested through a real workflow.
- Its documentation is updated.

A UI mockup is not a completed backend feature.

A mocked AI response is not a completed AI integration.

A downloaded map is not proof of offline navigation.

A displayed photograph is not proof of visual recognition.

A location coordinate is not proof that the correct entrance has been identified.

---

# 16. Important Engineering Decisions

## Keep AI optional and replaceable

The system should remain usable if the AI provider is unavailable.

Examples:

- If image analysis fails, the rider can still view the uploaded photograph.
- If translation fails, the user can send a normal text message.
- If handover recommendation fails, the customer-selected point remains available.
- If visual matching fails, the rider can manually compare the reference photograph.

## Keep the navigation provider replaceable

The navigation service should own the business logic for choosing destinations and entrances.

The provider should own map rendering, routing calculations, and turn-by-turn navigation capabilities.

## Treat location confidence as first-class data

Never represent all coordinates as equally accurate.

Store and expose:

- Coordinate.
- Accuracy estimate.
- Observation timestamp.
- Source.
- Verification status.
- Confidence or quality metadata.

## Do not over-engineer the first release

Build the architecture with future scaling in mind, but do not introduce unnecessary infrastructure before it is needed.

Initial local development can run with Docker Compose.

Introduce Kubernetes, distributed analytics, advanced ML ranking, and additional infrastructure after the end-to-end workflow is stable.

---

# 17. Initial MVP Acceptance Criteria

The first complete MVP should demonstrate this workflow:

1. Customer registers and logs in.
2. Customer creates a destination using map coordinates.
3. Customer specifies the building and entrance.
4. Customer uploads a reference photograph.
5. System stores the photograph.
6. Vision AI extracts useful visual clues.
7. Customer selects a handover point.
8. A simulated delivery is assigned.
9. Delivery partner logs in and views the assignment.
10. Delivery partner sees the destination, entrance, photograph, and instructions.
11. Navigation begins.
12. Location updates are received and processed.
13. Application supports cached destination information and offline functionality.
14. Delivery partner reaches the selected handover point.
15. Delivery partner can report an incorrect entrance or route.
16. Administrator can review the report.

Translation can be implemented as a later milestone, but its service boundary and contracts should be established early.

---

# 18. Suggested Future Enhancements

After the MVP is stable:

- Indoor mapping for railway stations and malls.
- Verified pedestrian path graphs.
- AR-based entrance guidance.
- QR-based entrance verification.
- Automatic detection of frequently problematic destinations.
- Crowd-sourced entrance verification.
- Predictive delivery difficulty scoring.
- Dynamic access restriction detection.
- Safer stopping-point recommendations.
- Side-of-road and vehicle approach guidance.
- Automatic map correction suggestions.
- Advanced visual matching using image embeddings.
- Multi-city geospatial data management.

These are future capabilities, not mandatory requirements for the first MVP.

---

# 19. Useful Technical References

Use official documentation when implementing SDK-specific features.

### Navigation and mapping

- Mapbox Navigation SDK: [https://docs.mapbox.com/android/navigation/guides/](https://docs.mapbox.com/android/navigation/guides/)
- Mapbox offline navigation: [https://docs.mapbox.com/android/navigation/guides/advanced/offline/](https://docs.mapbox.com/android/navigation/guides/advanced/offline/)
- Mapbox offline maps: [https://docs.mapbox.com/android/maps/guides/offline/](https://docs.mapbox.com/android/maps/guides/offline/)
- Google Navigation SDK: [https://developers.google.com/maps/documentation/navigation/android-sdk/overview](https://developers.google.com/maps/documentation/navigation/android-sdk/overview)
- Google navigation points: [https://developers.google.com/maps/documentation/navigation/android-sdk/navigation-points](https://developers.google.com/maps/documentation/navigation/android-sdk/navigation-points)

### Geospatial

- PostGIS: [https://postgis.net/documentation/](https://postgis.net/documentation/)
- OpenStreetMap: [https://www.openstreetmap.org/](https://www.openstreetmap.org/)

### Backend and infrastructure

- Spring Boot: [https://docs.spring.io/spring-boot/](https://docs.spring.io/spring-boot/)
- Apache Kafka: [https://kafka.apache.org/documentation/](https://kafka.apache.org/documentation/)
- PostgreSQL: [https://www.postgresql.org/docs/](https://www.postgresql.org/docs/)
- Redis: [https://redis.io/docs/](https://redis.io/docs/)
- Kubernetes: [https://kubernetes.io/docs/](https://kubernetes.io/docs/)

### Mobile

- Android Developers: [https://developer.android.com/](https://developer.android.com/)
- Jetpack Compose: [https://developer.android.com/compose](https://developer.android.com/compose)
- Android Location Services: [https://developer.android.com/develop/sensors-and-location/location](https://developer.android.com/develop/sensors-and-location/location)

---

# 20. Final Product Definition

**Locator is an AI-powered, adaptive last-mile navigation and communication platform that combines geospatial intelligence, visual landmark guidance, sensor-assisted location estimation, dynamic handover recommendations, and offline navigation to help delivery partners reach the correct physical location with minimal communication friction.**

Its core value is not another map application.

Its core value is the combination of:

1. **Location intelligence:** Identifying the correct building, entrance, and handover point.
2. **Visual guidance:** Using customer-provided photographs to recognize the intended physical location.
3. **Adaptive navigation:** Selecting suitable navigation and location-estimation strategies.
4. **Dynamic handover:** Recommending practical meeting points.
5. **Offline reliability:** Maintaining essential navigation capabilities under poor connectivity.
6. **Communication intelligence:** Reducing language barriers when direct communication is necessary.

The initial goal is to build a complete, working delivery simulation that demonstrates these capabilities end to end. Scale, automation, and advanced AI should be added on top of a reliable core system.
