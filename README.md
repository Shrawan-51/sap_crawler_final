# SAP Subscription Billing & Operations Console (Enterprise Data Crawler)

[![Java](https://img.shields.io/badge/Java-21%2B-blue.svg?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Maven](https://img.shields.io/badge/Apache_Maven-3.9%2B-C71A36.svg?logo=apachemaven&logoColor=white)](https://maven.apache.org/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16%20%2F%20Neon%20Cloud-336791.svg?logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![H2 Database](https://img.shields.io/badge/H2-Embedded%20Dual--Engine-004466.svg)](https://www.h2database.com/)
[![OpenAPI](https://img.shields.io/badge/OpenAPI-3.0%20Generator-85EA2D.svg?logo=openapiinitiative&logoColor=black)](https://openapi-generator.tech/)
[![Frontend](https://img.shields.io/badge/Frontend-Vanilla%20ES6%2B%20%2F%20Chart.js-E34F26.svg?logo=javascript&logoColor=white)](https://www.chartjs.org/)
[![Tests](https://img.shields.io/badge/Tests-28%20Passed%20(JUnit%205%20%2B%20Mockito)-brightgreen.svg)](src/test/java)

An end-to-end enterprise data integration, crawler, and analytics console engineered in **Java 21** to ingest, normalize, persist, and visualize billing, subscription, and commercialization metadata from the **SAP Subscription Billing Foundation APIs** (SAP Business Accelerator Hub / SAP Cloud).

---

## Table of Contents

- [1. Executive Overview](#1-executive-overview)
  - [Problem Statement](#problem-statement)
  - [Solution Architecture](#solution-architecture)
  - [Core Objectives & Scope](#core-objectives--scope)
- [2. System Architecture](#2-system-architecture)
  - [High-Level Architectural Diagram](#high-level-architectural-diagram)
  - [Architectural Layers](#architectural-layers)
- [3. Key Features](#3-key-features)
- [4. Technology Stack](#4-technology-stack)
- [5. Project Directory Structure](#5-project-directory-structure)
- [6. Detailed Module-Wise Explanation](#6-detailed-module-wise-explanation)
  - [Core Server (`BillServer.java`)](#core-server-billserverjava)
  - [Database Abstraction Engine (`DatabaseManager.java`)](#database-abstraction-engine-databasemanagerjava)
  - [HTTP Ingestion Client (`SapApiClient.java`)](#http-ingestion-client-sapapiclientjava)
  - [Service Registry & Catalog (`SapServiceRegistry.java`)](#service-registry--catalog-sapserviceregistryjava)
  - [Dynamic Schema Synthesizer (`SapAutoServiceManager.java`)](#dynamic-schema-synthesizer-sapautoservicemanagerjava)
  - [Generic Parser (`GenericSapParser.java`)](#generic-parser-genericsapparserjava)
  - [Enterprise Single-Page Application (`frontend/`)](#enterprise-single-page-application-frontend)
- [7. Application Execution Lifecycle & Workflows](#7-application-execution-lifecycle--workflows)
  - [Startup Lifecycle](#startup-lifecycle)
  - [Data Ingestion & Synchronization Workflow](#data-ingestion--synchronization-workflow)
  - [Dynamic DDL & Schema Synthesis Workflow](#dynamic-ddl--schema-synthesis-workflow)
- [8. Database Design & Persistence Models](#8-database-design--persistence-models)
  - [Dual-Engine Strategy: PostgreSQL & Embedded H2](#dual-engine-strategy-postgresql--embedded-h2)
  - [Entity-Relationship Diagram](#entity-relationship-diagram)
  - [Schema Definitions](#schema-definitions)
- [9. REST API Reference](#9-rest-api-reference)
- [10. Key Algorithms & Implementation Logic](#10-key-algorithms--implementation-logic)
  - [OpenAPI 3.0 Schema Inference Algorithm](#openapi-30-schema-inference-algorithm)
  - [Dynamic SQL DDL Generation & Type Mapping](#dynamic-sql-ddl-generation--type-mapping)
  - [Socket Collision & Ephemeral Port Fallback](#socket-collision--ephemeral-port-fallback)
  - [OWASP CWE-22 Path Traversal Defense](#owasp-cwe-22-path-traversal-defense)
- [11. Error Handling, Resilience & Security](#11-error-handling-resilience--security)
- [12. Installation & Setup Guide](#12-installation--setup-guide)
  - [Prerequisites](#prerequisites)
  - [Step-by-Step Installation](#step-by-step-installation)
- [13. Configuration & Environment Variables](#13-configuration--environment-variables)
- [14. Running and Using the Application](#14-running-and-using-the-application)
- [15. Automated Testing & Verification](#15-automated-testing--verification)
- [16. Known Operational Characteristics & Future Scope](#16-known-operational-characteristics--future-scope)

---

## 1. Executive Overview

### Problem Statement
Enterprise organizations adopting modern subscription and consumption billing systems face significant data-fragmentation hurdles. In the SAP Cloud ecosystem, **SAP Subscription Billing** decomposes billing artifacts across distinct REST APIs and microservices: bills, subscriptions, product catalogs, customer usage records, allowance templates, billing forecasts, and rate plans.

Consuming, synchronizing, and visualizing these heterogeneous payloads typically entails:
1. **Manual POJO Boilerplate:** Writing and maintaining verbose Java DTOs for each SAP service specification whenever cloud schemas evolve.
2. **Schema Drift & DDL Bottlenecks:** Schema updates in cloud APIs require manual database migrations, risking integration downtime.
3. **Database Availability Dependencies:** Tight coupling to an external cloud database risks startup failures when developing offline or during network outages.
4. **Security Vulnerabilities:** Naive file serving and dynamic querying can expose systems to path traversal (OWASP CWE-22) and SQL injection (OWASP CWE-89).

### Solution Architecture
The **SAP Subscription Billing & Operations Console** solves these challenges by providing a resilient, zero-boilerplate Java 21 data integration crawler and analytical console:
- **Autonomous Schema Synthesis:** Ingests live payloads from SAP endpoints, infers dynamic OpenAPI 3.0 specifications on the fly, invokes the OpenAPI Generator Maven toolchain to synthesize Java POJOs during startup, and synthesizes dynamic relational SQL DDL tables without developer intervention.
- **Dual-Engine Persistence:** Operates primarily against cloud PostgreSQL instances (e.g., Neon Cloud Serverless) while seamlessly degrading to an embedded, zero-dependency H2 database (`./data/sap_bills_db`) when cloud connectivity is unavailable.
- **Lightweight Built-in Gateway:** Replaces heavy enterprise application containers with a lightweight, high-performance embedded Java `HttpServer` featuring automatic port collision recovery (`8080` -> `8085` -> `8081` -> `8082` -> `8888` -> ephemeral port) and strict OWASP-compliant path normalization.
- **Real-Time Analytical Dashboard:** A single-page application (SPA) built with modern vanilla ES6+ and Chart.js that provides instant visibility into commercialization metrics, billing statuses, sync audit trails, and live schema trees.

### Core Objectives & Scope
The application encompasses seven predefined SAP Subscription Billing services:
1. **Bills (`bills`)**: Customer billing documents, net/gross valuations, currencies, payment/billing statuses, and line items.
2. **Subscriptions (`subscriptions`)**: Subscription lifecycles, validity horizons, customer identifiers, billing profiles, and contract terms.
3. **Products (`products`)**: Commercial catalog items, rate plan associations, pricing schemes, and product lifecycle states.
4. **Usage Records (`usage_records`)**: Metered consumption events, units of measure, timestamps, and customer usage telemetry.
5. **Allowances (`allowances`)**: Allowance templates, credit quotas, usage boundaries, and expiration rules.
6. **Billing Forecasts (`forecasts`)**: Forward-looking billing projections, expected charges, and estimation models.
7. **Rate Plans (`rate_plans`)**: Pricing matrices, pricing tiers, recurring charges, and commercial rating algorithms.

---

## 2. System Architecture

### High-Level Architectural Diagram

```mermaid
flowchart TD
    subgraph SAP_Cloud["SAP Business Accelerator Hub / SAP Cloud"]
        SAP_API["SAP Subscription Billing REST Endpoints\n(/bills, /subscriptions, /products, etc.)"]
    end

    subgraph Core_Engine["Core Java 21 Backend Engine"]
        Client["SapApiClient\n(Apache HttpClient 5.3.1\nAPIKey Auth & Pooling)"]
        Registry["SapServiceRegistry\n(Service Descriptors & Endpoint Catalog)"]
        Parser["GenericSapParser\n(Jackson 2.17.0 Polymorphic Unwrapper)"]
        AutoMgr["SapAutoServiceManager\n(OpenAPI 3.0 Inferencer & POJO Copier)"]
        DBMgr["DatabaseManager\n(Dynamic DDL & PreparedStatements)"]
        Server["BillServer\n(Java Sun HttpServer Gateway)"]
    end

    subgraph Build_Toolchain["Maven Toolchain"]
        OpenApiGen["openapi-generator-maven-plugin\n(OpenAPI 3.0 -> Java POJO Synthesis)"]
    end

    subgraph Persistence_Layer["Storage & Persistence Layer"]
        NeonDB[("Primary: Neon Cloud PostgreSQL\n(SSL Mode: Require)")]
        H2DB[("Fallback: Embedded H2 Database\n(./data/sap_bills_db;MODE=PostgreSQL)")]
    end

    subgraph Frontend_Presentation["Presentation Layer (Client Browser)"]
        UI["Vanilla ES6+ SPA Console\n(index.html / app.js / styles.css)"]
        Charts["Chart.js Data Visualizations\n(Doughnut & Bar Status Telemetry)"]
    end

    %% Communications
    SAP_API -->|"Live JSON Payloads (APIKey Auth)"| Client
    Client --> Registry
    Client --> Parser
    Parser --> AutoMgr
    AutoMgr -->|"Inferred OpenAPI 3.0 Spec"| OpenApiGen
    OpenApiGen -->|"Compiled Model POJOs"| AutoMgr
    AutoMgr --> DBMgr
    Parser --> DBMgr
    DBMgr -->|"TCP 5432 / TLS"| NeonDB
    DBMgr -.->|"Failover on SQLException"| H2DB
    DBMgr --> Server
    Server -->|"REST JSON (/api/*)"| UI
    Server -->|"Static Asset Pipeline (CWE-22 Protected)"| UI
    UI --> Charts
    UI -->|"POST /api/sync/{service}"| Server
```

### Architectural Layers

1. **Ingestion Layer (`SapApiClient`)**: Handles outbound HTTPS communication using Apache HttpClient 5. Connects to `sandbox.api.sap.com` using `APIKey` header authentication with pre-configured socket timeouts (10-second connect, 15-second response).
2. **Catalog & Metadata Layer (`SapServiceRegistry`)**: Manages the 7 fixed service configurations, dynamic environment URL overrides, canonical alias resolution, and classpath/filesystem POJO detection.
3. **Synthesis & Parsing Layer (`SapAutoServiceManager`, `GenericSapParser`)**: Inspects JSON payloads, identifies root/nested lists (`items`, `values`), synthesizes OpenAPI 3.0 schemas, runs the OpenAPI Generator Maven plugin, and moves generated model classes to `src/main/java/projectsap/sap/<service>/model/`.
4. **Data Persistence Layer (`DatabaseManager`)**: Abstracts SQL operations across PostgreSQL and H2. Provides typed schema creation for core entities (`bills`, `subscriptions`), audit logging (`fetch_log`), and dynamic schema DDL creation for non-core services (`products`, `usage_records`, `allowances`, `forecasts`, `rate_plans`).
5. **Gateway & API Layer (`BillServer`)**: Implements an embedded HTTP server using JDK's `com.sun.net.httpserver.HttpServer`. Routes REST calls, controls CORS, handles pagination/filtering, serves static frontend assets, and recovers gracefully from port conflicts.
6. **Visualization Layer (`frontend/`)**: Modern Single-Page Application (SPA) utilizing semantic HTML5, CSS custom properties, asynchronous `fetch()`, and Chart.js for data visualization and system telemetry.

---

## 3. Key Features

- **Autonomous Service Ingestion:** Ingests complex subscription billing structures across 7 SAP services, resolving nested arrays and objects into relational rows and JSON columns.
- **Dynamic Schema Inference & POJO Synthesis:** Features an automated pipeline that inspects runtime JSON responses, generates valid OpenAPI 3.0 specifications, compiles model POJOs into the source tree, and creates relational tables with typed columns.
- **Resilient Dual-Engine Database Architecture:** Automatically verifies PostgreSQL cloud connectivity (tested with Neon Cloud Serverless PostgreSQL). If the cloud database is unavailable, unreachable, or unconfigured, it falls back seamlessly to an embedded H2 database running in PostgreSQL compatibility mode.
- **Zero Heavy Framework Footprint:** Operates on lightweight, standard Java 21 without bulky application servers, utilizing standard JDK HTTP networking and minimal production dependencies.
- **Security-First Static File Serving:** Hardened against OWASP CWE-22 directory traversal attacks by validating canonical paths against the root web directory before serving files.
- **Port Collision Auto-Recovery:** Scans candidate ports (`8080`, `8085`, `8081`, `8082`, `8888`) and falls back to an ephemeral system port if standard ports are bound by existing services.
- **Comprehensive Single-Page Console:**
  - Interactive overview dashboard with KPI metrics (total records, active counts, currency counts, valuation totals).
  - Bills Explorer with status filtering, multi-field search, and pagination.
  - Dedicated service views for Subscriptions, Products, Usage Records, Allowances, Forecasts, and Rate Plans.
  - Generic Data Explorer for raw table inspection and pagination.
  - Live Sync Log audit viewer with HTTP status codes, durations, record counts, and error details.
  - Schema & Models tree viewer to inspect synthesized POJO properties.
  - Database status monitor displaying live connection parameters, dialect, and storage path.
  - Slide-out API Reference drawer documenting all internal REST endpoints.

---

## 4. Technology Stack

### Programming Languages & Runtimes
| Technology | Version | Purpose in Project |
| :--- | :--- | :--- |
| **Java** | 21 (LTS) | Core backend programming language, utilizing modern pattern matching, text blocks, and record structures. |
| **JavaScript** | ECMAScript 2022+ | Frontend client logic, DOM rendering, asynchronous state management, and charting. |
| **HTML5 & CSS3** | Standard | Semantic UI layout, CSS Grid, Flexbox, custom design system, and responsive UI components. |

### Backend Frameworks & Core Libraries
| Library / Framework | Version | Purpose in Project |
| :--- | :--- | :--- |
| **JDK HttpServer** | Java 21 built-in | Lightweight, zero-dependency embedded HTTP server hosting REST APIs and web assets. |
| **Apache HttpClient** | 5.3.1 | Enterprise HTTP client for outbound SAP sandbox communication with timeout and header management. |
| **Jackson Core / Databind** | 2.17.0 | High-performance JSON parser, dynamic tree model inspector (`JsonNode`), and POJO mapper. |
| **PostgreSQL JDBC Driver** | 42.7.3 | Production database connectivity to PostgreSQL / Neon Cloud serverless databases over TLS. |
| **H2 Database Engine** | 2.2.224 | Embedded, zero-configuration local database engine used for seamless offline fallback. |

### Build Tools & Code Generators
| Tool / Plugin | Version | Purpose in Project |
| :--- | :--- | :--- |
| **Apache Maven** | 3.9+ | Dependency management, compilation lifecycle, and execution runner. |
| **OpenAPI Generator Maven Plugin** | 7.5.0 | Dynamic generation of strongly-typed Java model POJOs from OpenAPI 3.0 specification documents. |
| **Exec Maven Plugin** | 3.2.0 | Local runtime execution of `BillServer` and database inspection utilities. |

### Testing & Quality Assurance
| Library | Version | Purpose in Project |
| :--- | :--- | :--- |
| **JUnit Jupiter (JUnit 5)** | 5.10.2 | Test runner and assertions for unit and integration test suites. |
| **Mockito Core & JUnit Jupiter** | 5.11.0 | Mocking framework for isolating HTTP clients and database layers during unit testing. |

### Frontend UI Libraries
| Library | Version | CDN / Delivery | Purpose in Project |
| :--- | :--- | :--- | :--- |
| **Chart.js** | 4.4.1 | Cloudflare CDN | Rendering dynamic doughnut charts (status distributions) and bar charts (secondary breakdowns). |

---

## 5. Project Directory Structure

```
sap_crawler_final/
├── .env                                # Local environment configuration (DB credentials, SAP API key)
├── .gitignore                          # Version control exclusions (target, data, logs, credentials)
├── generate_service_pojos.bat          # Windows batch tool for manual OpenAPI POJO generation
├── pom.xml                             # Maven project descriptor, plugins, and dependencies
├── README.md                           # Comprehensive technical system documentation
├── run.bat                             # Windows one-click startup script (compiles & runs BillServer)
├── view_db_data.bat                    # Windows CLI utility to inspect PostgreSQL / H2 database tables
│
├── frontend/                           # Single-Page Application (SPA) Web Presentation Layer
│   ├── app.js                          # SPA state management, API calls, dynamic DOM, Chart.js logic
│   ├── index.html                      # Semantic UI dashboard structure, navigation, and modals
│   └── styles.css                      # Modern dark/light design system, animations, responsive grids
│
├── specs/                              # OpenAPI 3.0 Service Specifications
│   ├── README.md                       # Instructions on downloading and generating service specs
│   └── subscription-spec.json          # Synthesized / official OpenAPI specification for Subscriptions
│
├── src/
│   ├── main/
│   │   └── java/
│   │       └── projectsap/
│   │           └── sap/
│   │               ├── bill/
│   │               │   └── model/
│   │               │       └── Bill.java                   # Strongly-typed POJO for SAP Bills
│   │               ├── common/
│   │               │   ├── GenericSapParser.java           # Jackson unwrapper for SAP response arrays
│   │               │   ├── SapAutoServiceManager.java      # Runtime schema inference & POJO synthesis
│   │               │   └── SapServiceRegistry.java         # Catalog of the 7 SAP services & endpoints
│   │               ├── core/
│   │               │   ├── client/
│   │               │   │   └── SapApiClient.java           # Apache HttpClient 5 SAP API client
│   │               │   ├── db/
│   │               │   │   ├── DatabaseManager.java        # Dual-engine DB manager (PostgreSQL / H2)
│   │               │   │   └── DatabaseViewer.java         # CLI console utility for querying tables
│   │               │   └── server/
│   │               │       └── BillServer.java             # JDK HttpServer gateway & static asset host
│   │               └── subscription/
│   │                   └── model/
│   │                       └── Subscription.java           # Strongly-typed POJO for SAP Subscriptions
│   │
│   └── test/
│       └── java/
│           └── projectsap/
│               └── sap/
│                   ├── MainApiTestRunner.java              # Standalone E2E console test runner
│                   ├── bill/
│                   │   ├── TestAutoPojoConversion.java     # Bill model JSON deserialization tests
│                   │   └── TestSapApi.java                 # Bill ingestion integration tests
│                   ├── common/
│                   │   ├── GenericSapParserTest.java       # JSON unwrapping unit tests
│                   │   ├── SapAutoServiceManagerTest.java  # Schema inference & generator unit tests
│                   │   └── SapServiceRegistryTest.java     # Registry lookup & alias resolution tests
│                   ├── core/
│                   │   ├── client/
│                   │   │   └── SapApiClientTest.java       # HTTP client request & timeout tests
│                   │   ├── db/
│                   │   │   └── DatabaseManagerTest.java    # DB initialization & CRUD tests
│                   │   └── server/
│                   │       └── BillServerTest.java         # REST routing & static file security tests
│                   └── subscription/
│                       └── TestSubscriptionAutoPojo.java  # Subscription model deserialization tests
│
└── data/                               # Local runtime storage (created automatically)
    └── sap_bills_db.mv.db              # Embedded H2 database file (when fallback is active)
```

---

## 6. Detailed Module-Wise Explanation

### Core Server (`BillServer.java`)
`projectsap.sap.core.server.BillServer` serves as the primary application entry point and HTTP gateway.
- **Port Allocation Strategy:** Probes ports `8080`, `8085`, `8081`, `8082`, `8888`, or selects an ephemeral random port (`port 0`) if all predefined ports are bound.
- **Startup Lifecycle Hook (`ensureServicePojosOnStartup`):** Iterates over all 7 registered services at boot time. For any service lacking compiled model POJOs, it fetches sample data, synthesizes an OpenAPI 3.0 specification, generates the model code, and saves the classes to the source tree.
- **Static Asset Serving & OWASP CWE-22 Mitigation:** Handles requests to `/` and `/frontend/*`. Converts requested paths to canonical file representations and verifies that `file.getCanonicalPath().startsWith(baseDir.getCanonicalPath())`, preventing directory traversal exploits.
- **REST Dispatching:** Provides JSON endpoints for bill operations, service data browsing, full synchronization triggers, system metrics, and audit logs.

### Database Abstraction Engine (`DatabaseManager.java`)
`projectsap.sap.core.db.DatabaseManager` manages data persistence with dual-database support.
- **Dual-Engine Auto-Detection:** Reads connection coordinates (`DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASS`) from `.env` or Java system properties. It attempts to connect to PostgreSQL over TLS. If the connection fails, it falls back to an embedded H2 database located at `./data/sap_bills_db;MODE=PostgreSQL`.
- **Predefined Table Initialization:** Ensures the existence of `bills`, `subscriptions`, and `fetch_log` tables with proper indexes.
- **Dynamic Relational DDL Synthesis (`ensureDynamicTable`):** For arbitrary services (`products`, `usage_records`, `allowances`, `forecasts`, `rate_plans`), inspects incoming Jackson `JsonNode` fields and issues dynamic `CREATE TABLE IF NOT EXISTS` statements with mapped SQL types.
- **Audit Logging (`logFetch`):** Records every synchronization attempt, including service name, timestamp, duration, record count, HTTP status, and error messages.

### HTTP Ingestion Client (`SapApiClient.java`)
`projectsap.sap.core.client.SapApiClient` encapsulates outbound REST communication with the SAP Business Accelerator Hub.
- **HTTP Client Configuration:** Built on Apache HttpClient 5 (`CloseableHttpClient`), configured with a 10-second connect timeout and a 15-second response socket timeout.
- **Authentication:** Injects the `APIKey` header using credentials from the `SAP_API_KEY` environment variable.
- **Data Ingestion:** Implements specialized query methods (`fetchBillsJson`, `fetchSubscriptionsJson`) along with a universal endpoint fetcher (`fetchServiceJson(String url)`).

### Service Registry & Catalog (`SapServiceRegistry.java`)
`projectsap.sap.common.SapServiceRegistry` acts as the central registry for supported SAP services.
- **Fixed Service Catalog:** Configures descriptors for the 7 primary SAP services:
  1. `bills` (`projectsap.sap.bill.model.Bill`)
  2. `subscriptions` (`projectsap.sap.subscription.model.Subscription`)
  3. `products`
  4. `usage_records`
  5. `allowances`
  6. `forecasts`
  7. `rate_plans`
- **Dynamic Endpoint Overrides:** Checks system properties and environment variables (`SAP_<SERVICE>_URL`) to allow overriding target URLs without rebuilding the application.
- **Reflection & Classpath Detection (`hasHardcodedPojo`):** Inspects the classpath and source directory (`src/main/java/projectsap/sap/<service>/model/`) to determine if a service has compiled POJO models available.

### Dynamic Schema Synthesizer (`SapAutoServiceManager.java`)
`projectsap.sap.common.SapAutoServiceManager` coordinates autonomous schema creation.
- **Schema Inference (`inferOpenApiSpec`):** Analyzes raw JSON responses, inspects data types (strings, numbers, booleans, nested arrays, inner objects), and builds a compliant OpenAPI 3.0 specification tree.
- **Specification Storage:** Writes inferred specifications to `specs/<service>-spec.json`.
- **Automated Toolchain Execution:** Invokes the Maven command line or OpenAPI Generator plugin to compile Java POJOs into `target/generated-sources/openapi`.
- **Model Promotion:** Copies generated `.java` source files to `src/main/java/projectsap/sap/<service>/model/` and removes unnecessary scaffolding.

### Generic Parser (`GenericSapParser.java`)
`projectsap.sap.common.GenericSapParser` provides robust JSON parsing utilities.
- **Array Unwrapping:** SAP APIs return lists in varied structures: raw arrays, wrapped objects (`{"items": [...]}`), or paged results (`{"values": [...]}`). `extractListNodes(JsonNode)` automatically traverses these wrapper objects to extract the underlying records.
- **Polymorphic Mapping:** Maps unwrapped JSON nodes into strongly-typed POJOs or dynamic generic maps using Jackson's `ObjectMapper`.

### Enterprise Single-Page Application (`frontend/`)
The web console is delivered as a zero-dependency frontend located in `frontend/`.
- **Dynamic Dashboard (`app.js`):** Loads system telemetry from `/api/stats`, displays live record counts, calculates currency allocations, and renders Chart.js charts.
- **Bills Explorer:** Renders a searchable, paginated table of customer invoices, supporting bill status filtering (`ALL`, `OPEN`, `CLOSED`, `IN_PROCESS`).
- **Dynamic Service Views:** Automatically generates tabular views for any registered SAP service, handling complex JSON columns with modal inspect windows.
- **Sync Operations:** Provides a manual "Sync Now" button that triggers background data retrieval and updates the sync log.

---

## 7. Application Execution Lifecycle & Workflows

### Startup Lifecycle

```mermaid
sequenceDiagram
    autonumber
    participant Main as BillServer (main)
    participant DBMgr as DatabaseManager
    participant Reg as SapServiceRegistry
    participant AutoMgr as SapAutoServiceManager
    participant Client as SapApiClient
    participant HTTP as Sun HttpServer

    Main->>DBMgr: initDatabase(dbConfig)
    DBMgr->>DBMgr: Test PostgreSQL Connection (TLS)
    alt PostgreSQL Connection Succeeds
        DBMgr-->>Main: Connected to PostgreSQL (Neon Cloud / Local)
    else Connection Fails (SQLException)
        DBMgr->>DBMgr: Initialize Embedded H2 (./data/sap_bills_db)
        DBMgr-->>Main: Fallback: Connected to Embedded H2 (PostgreSQL Mode)
    end
    DBMgr->>DBMgr: Create Core Tables (bills, subscriptions, fetch_log)

    Main->>AutoMgr: ensureServicePojosOnStartup()
    loop For Each of 7 Registered Services
        AutoMgr->>Reg: hasHardcodedPojo(serviceName)
        alt POJO Missing
            AutoMgr->>Client: fetchServiceJson(endpointUrl)
            Client-->>AutoMgr: Live SAP JSON Sample Payload
            AutoMgr->>AutoMgr: inferOpenApiSpec(serviceName, json)
            AutoMgr->>AutoMgr: Generate POJOs & Copy to src/main/java
        else POJO Already Present
            AutoMgr-->>AutoMgr: Skip generation (Compiled Model Exists)
        end
    end

    Main->>HTTP: Bind port (8080 -> 8085 -> 8081 -> 8082 -> 8888 -> 0)
    HTTP-->>Main: Bound on Port (e.g. 8080)
    Main->>HTTP: Register Contexts (/, /frontend/*, /api/*)
    Main->>HTTP: Start Server Worker Pool
```

### Data Ingestion & Synchronization Workflow

```mermaid
flowchart TD
    Trigger(["User Triggers Sync\n(POST /api/sync/{service})"]) --> GetDesc["Resolve Service in SapServiceRegistry"]
    GetDesc --> FetchHTTP["SapApiClient: Send HTTP GET\n(Header: APIKey, Timeout: 15s)"]
    FetchHTTP --> CheckStatus{"HTTP 200 OK?"}
    
    CheckStatus -- No --> LogFail["Log Failure to fetch_log\n(Status: HTTP Error)"]
    LogFail --> RetFail["Return HTTP 500 JSON Error"]
    
    CheckStatus -- Yes --> ParseJSON["GenericSapParser:\nExtract Records from JSON Tree"]
    ParseJSON --> CheckPOJO{"Is Core Service?\n(bills or subscriptions)"}
    
    CheckPOJO -- Yes (bills) --> MapBill["Deserialize to Bill.class POJO\nInsert/Update into bills Table"]
    CheckPOJO -- Yes (subscriptions) --> MapSub["Deserialize to Subscription.class POJO\nInsert/Update into subscriptions Table"]
    CheckPOJO -- No (dynamic) --> DynamicDDL["DatabaseManager.ensureDynamicTable()\nSynthesize SQL Columns from JSON Fields"]
    
    DynamicDDL --> UpsertDynamic["Insert/Update Records into Dynamic Table\n(Store nested objects as JSON text)"]
    
    MapBill --> AuditSuccess["Log Success to fetch_log\n(Records, Duration, Status 200)"]
    MapSub --> AuditSuccess
    UpsertDynamic --> AuditSuccess
    AuditSuccess --> RetSuccess["Return HTTP 200 JSON Response\n(status: success, count: N)"]
```

---

## 8. Database Design & Persistence Models

### Dual-Engine Strategy: PostgreSQL & Embedded H2
The system utilizes a dual-engine architecture:
- **Primary Engine:** Cloud PostgreSQL (tested with Neon Cloud Serverless PostgreSQL 16 over TLS).
- **Embedded Engine:** H2 Database Engine (`2.2.224`), configured in PostgreSQL compatibility mode:
  ```
  jdbc:h2:./data/sap_bills_db;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDER=HIGH
  ```

### Entity-Relationship Diagram

```mermaid
erDiagram
    BILLS {
        VARCHAR(64) id PK
        BIGINT document_number
        VARCHAR(32) billing_type
        VARCHAR(32) bill_status
        VARCHAR(64) billing_profile_id
        VARCHAR(64) customer_id
        VARCHAR(32) customer_type
        VARCHAR(8) customer_country
        NUMERIC net_amount
        NUMERIC gross_amount
        VARCHAR(8) currency
        TIMESTAMP created_at
        TIMESTAMP updated_at
        JSONB raw_payload
    }

    SUBSCRIPTIONS {
        VARCHAR(64) subscription_id PK
        VARCHAR(64) subscription_document_id
        VARCHAR(32) status
        VARCHAR(64) customer_id
        VARCHAR(64) billing_profile_id
        TIMESTAMP valid_from
        TIMESTAMP valid_to
        TIMESTAMP created_at
        JSONB raw_payload
    }

    FETCH_LOG {
        BIGSERIAL id PK
        VARCHAR(64) service_name
        TIMESTAMP fetch_timestamp
        BIGINT duration_ms
        INT records_count
        INT http_status
        VARCHAR(16) status
        TEXT error_message
    }

    DYNAMIC_SERVICE_TABLES {
        VARCHAR(128) id PK
        TEXT dynamic_field_columns
        JSONB raw_payload
        TIMESTAMP ingested_at
    }

    BILLS ||--o{ FETCH_LOG : "audited by"
    SUBSCRIPTIONS ||--o{ FETCH_LOG : "audited by"
    DYNAMIC_SERVICE_TABLES ||--o{ FETCH_LOG : "audited by"
```

### Schema Definitions

#### 1. Core Bills Table (`bills`)
```sql
CREATE TABLE IF NOT EXISTS bills (
    id                      VARCHAR(64) PRIMARY KEY,
    document_number         BIGINT,
    billing_type            VARCHAR(32),
    bill_status             VARCHAR(32),
    billing_profile_id      VARCHAR(64),
    customer_id             VARCHAR(64),
    customer_type           VARCHAR(32),
    customer_country        VARCHAR(8),
    net_amount              NUMERIC(15, 2),
    gross_amount            NUMERIC(15, 2),
    currency                VARCHAR(8),
    created_at              TIMESTAMP,
    updated_at              TIMESTAMP,
    raw_payload             TEXT
);
CREATE INDEX IF NOT EXISTS idx_bills_status ON bills(bill_status);
CREATE INDEX IF NOT EXISTS idx_bills_customer ON bills(customer_id);
```

#### 2. Core Subscriptions Table (`subscriptions`)
```sql
CREATE TABLE IF NOT EXISTS subscriptions (
    subscription_id             VARCHAR(64) PRIMARY KEY,
    subscription_document_id    VARCHAR(64),
    status                      VARCHAR(32),
    customer_id                 VARCHAR(64),
    billing_profile_id          VARCHAR(64),
    valid_from                  TIMESTAMP,
    valid_to                    TIMESTAMP,
    created_at                  TIMESTAMP,
    raw_payload                 TEXT
);
CREATE INDEX IF NOT EXISTS idx_subs_status ON subscriptions(status);
CREATE INDEX IF NOT EXISTS idx_subs_customer ON subscriptions(customer_id);
```

#### 3. Audit Log Table (`fetch_log`)
```sql
CREATE TABLE IF NOT EXISTS fetch_log (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, -- or BIGSERIAL on Postgres
    service_name    VARCHAR(64) NOT NULL,
    fetch_timestamp TIMESTAMP NOT NULL,
    duration_ms     BIGINT,
    records_count   INT,
    http_status     INT,
    status          VARCHAR(16),
    error_message   TEXT
);
CREATE INDEX IF NOT EXISTS idx_fetch_log_service ON fetch_log(service_name);
```

#### 4. Dynamic Service Tables
Dynamic tables are generated on demand (e.g., `products`, `usage_records`, `allowances`, `forecasts`, `rate_plans`) by inspecting incoming JSON payload structures.

---

## 9. REST API Reference

The internal HTTP server exposes the following REST endpoints:

### Endpoint Summary Table
| Method | Endpoint Path | Description | Query Parameters |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/stats` | System telemetry, DB status, and record counts. | None |
| `GET` | `/api/bills` | Paginated bill records with filtering. | `status`, `search`, `page`, `pageSize` |
| `GET` | `/api/bills/{id}` | Retrieves a single bill record by identifier. | None |
| `GET` | `/api/data/{service}` | Generic paginated data for any of the 7 services. | `page`, `pageSize` |
| `POST` | `/api/sync/{service}` | Triggers data synchronization from SAP Cloud. | None |
| `GET` | `/api/fetch-log` | Audit logs of synchronization operations. | `limit` (default: 50) |
| `GET` | `/api/services` | Metadata catalog of the 7 registered services. | None |

---

### Detailed Endpoint Specifications

#### 1. System Telemetry & Statistics
- **URL:** `GET /api/stats`
- **Response `200 OK`:**
```json
{
  "status": "ONLINE",
  "databaseEngine": "PostgreSQL",
  "totalBills": 52,
  "openBills": 28,
  "closedBills": 24,
  "totalSubscriptions": 14,
  "activeSubscriptions": 11,
  "serviceCounts": {
    "bills": 52,
    "subscriptions": 14,
    "products": 11,
    "usage_records": 16,
    "allowances": 1,
    "forecasts": 1,
    "rate_plans": 6
  }
}
```

#### 2. Query Bills
- **URL:** `GET /api/bills?status=OPEN&search=CUST-100&page=1&pageSize=10`
- **Response `200 OK`:**
```json
{
  "total": 1,
  "page": 1,
  "pageSize": 10,
  "totalPages": 1,
  "data": [
    {
      "id": "SAMPLE-BILL-001",
      "documentNumber": 9901,
      "billingType": "CHARGE",
      "billStatus": "OPEN",
      "billingProfileId": "DEFAULT_PROFILE",
      "customerId": "CUST-100",
      "customerType": "INDIVIDUAL",
      "customerCountry": "DE",
      "netAmount": 149.99,
      "grossAmount": 178.49,
      "currency": "EUR",
      "createdAt": "2026-11-28T10:00:00"
    }
  ]
}
```

#### 3. Synchronize Service
- **URL:** `POST /api/sync/products`
- **Response `200 OK`:**
```json
{
  "status": "success",
  "service": "products",
  "syncedRecords": 11,
  "durationMs": 412
}
```

#### 4. Audit Log
- **URL:** `GET /api/fetch-log?limit=2`
- **Response `200 OK`:**
```json
[
  {
    "id": 1,
    "serviceName": "products",
    "fetchTimestamp": "2026-11-28 12:00:00",
    "durationMs": 412,
    "recordsCount": 11,
    "httpStatus": 200,
    "status": "SUCCESS",
    "errorMessage": null
  }
]
```

---

## 10. Key Algorithms & Implementation Logic

### OpenAPI 3.0 Schema Inference Algorithm
`SapAutoServiceManager.inferOpenApiSpec(serviceName, jsonResponse)` converts runtime JSON samples into valid OpenAPI 3.0 specifications:
1. **Array Unwrapping:** Uses `GenericSapParser.extractListNodes` to isolate individual record items from SAP payload wrappers (`items`, `values`).
2. **Schema Merging:** Scans up to the first 50 records in the dataset to construct a merged schema definition, accounting for optional fields across items.
3. **Type Mapping:**
   - Text / ISO Date strings $\rightarrow$ `type: string`
   - Whole numbers $\rightarrow$ `type: integer`, `format: int64`
   - Floating-point numbers $\rightarrow$ `type: number`, `format: double`
   - Booleans $\rightarrow$ `type: boolean`
   - Nested Objects $\rightarrow$ Recursive `type: object` schema extraction.
   - Arrays $\rightarrow$ `type: array` with inferred item schemas.
4. **Specification Synthesis:** Assembles components into an OpenAPI 3.0 specification tree and saves it to `specs/<service>-spec.json`.

### Dynamic SQL DDL Generation & Type Mapping
`DatabaseManager.ensureDynamicTable(serviceName, jsonRecord)` dynamically creates relational tables for dynamic services:
```java
StringBuilder ddl = new StringBuilder("CREATE TABLE IF NOT EXISTS ")
    .append(sanitizeTableName(serviceName))
    .append(" (id VARCHAR(128) PRIMARY KEY, ");

jsonRecord.fieldNames().forEachRemaining(field -> {
    if ("id".equalsIgnoreCase(field)) return;
    JsonNode val = jsonRecord.get(field);
    String sqlCol = sanitizeColumnName(field);
    String sqlType = switch (val.getNodeType()) {
        case NUMBER -> val.isIntegralNumber() ? "BIGINT" : "NUMERIC(18,4)";
        case BOOLEAN -> "BOOLEAN";
        case OBJECT, ARRAY -> "TEXT"; // Nested structures stored as raw JSON strings
        default -> "VARCHAR(512)";
    };
    ddl.append(sqlCol).append(" ").append(sqlType).append(", ");
});
ddl.append("raw_payload TEXT, ingested_at TIMESTAMP)");
```

### Socket Collision & Ephemeral Port Fallback
`BillServer.startServer()` implements an automated port-hunting routine to prevent port collision issues during deployment:
```java
int[] candidatePorts = { 8080, 8085, 8081, 8082, 8888 };
HttpServer server = null;
for (int port : candidatePorts) {
    try {
        server = HttpServer.create(new InetSocketAddress(port), 0);
        break;
    } catch (IOException e) {
        // Port is in use; probe the next candidate port
    }
}
if (server == null) {
    // Ephemeral fallback: bind to port 0 (OS allocates an available port)
    server = HttpServer.create(new InetSocketAddress(0), 0);
}
```

### OWASP CWE-22 Path Traversal Defense
`BillServer.serveStaticFile(exchange, requestedPath)` ensures client requests cannot navigate outside the web root:
```java
File baseDir = new File("frontend").getCanonicalFile();
File targetFile = new File(baseDir, requestedPath).getCanonicalFile();

// Strict boundary verification
if (!targetFile.getPath().startsWith(baseDir.getPath())) {
    exchange.sendResponseHeaders(403, -1); // Forbidden: Access Denied
    return;
}
if (!targetFile.exists() || targetFile.isDirectory()) {
    exchange.sendResponseHeaders(404, -1); // Not Found
    return;
}
```

---

## 11. Error Handling, Resilience & Security

- **Resilient Fallback Storage:** If the configured PostgreSQL database goes offline, the application seamlessly initializes an embedded H2 database at `./data/sap_bills_db`, ensuring uninterrupted development and testing.
- **SQL Injection Defense:** Core queries utilize parameterized SQL (`PreparedStatement`) with strictly bound values. Dynamic table and column identifiers are sanitized through an alphanumeric whitelist check `[^a-zA-Z0-9_]`.
- **CORS Configuration:** API endpoints return appropriate Cross-Origin Resource Sharing headers (`Access-Control-Allow-Origin: *`, `Access-Control-Allow-Methods: GET, POST, OPTIONS`), supporting external frontend integration.
- **Circuit-Protected Endpoints:** Non-implemented or unsafe mutation endpoints (e.g., dynamic service creation/deletion via API) safely return `HTTP 400 Bad Request` with descriptive error details.
- **Credential Protection:** Secrets, passwords, and API keys are read from environment variables or `.env` files, preventing hardcoded credentials in source code.

---

## 12. Installation & Setup Guide

### Prerequisites
- **Java Development Kit (JDK):** Version `21` or higher.
- **Apache Maven:** Version `3.9.0` or higher (or the Maven wrapper bundled with IntelliJ IDEA / VS Code).
- **Git:** Version `2.30+`.
- **Optional Database:** PostgreSQL `14+` or a serverless cloud instance (e.g., [Neon.tech](https://neon.tech)). If omitted, the application uses its built-in H2 engine automatically.

### Step-by-Step Installation

1. **Clone the Repository:**
   ```bash
   git clone -b main_v2 https://github.com/Shrawan-51/sap_crawler_final.git
   cd sap_crawler_final
   ```

2. **Configure Environment Variables:**
   Copy the sample environment file and provide your database and SAP API credentials:
   ```bash
   cp .env.example .env
   ```
   *(See Section 13 for detailed configuration options).*

3. **Build the Project:**
   Compile the source code and verify test execution using Maven:
   ```bash
   # On Windows
   mvn.cmd clean compile

   # On Linux / macOS
   mvn clean compile
   ```

4. **Run the Test Suite:**
   Run the 28 automated unit and integration tests:
   ```bash
   mvn.cmd test
   ```

---

## 13. Configuration & Environment Variables

Configure application settings by creating a `.env` file in the project root:

```ini
# ===================================================
# Database Configuration (PostgreSQL / Neon Cloud)
# ===================================================
# Leave blank or provide invalid host to trigger embedded H2 fallback
DB_HOST=ep-your-database-host.neon.tech
DB_PORT=5432
DB_NAME=neondb
DB_USER=neondb_owner
DB_PASS=your_secure_database_password

# ===================================================
# SAP Cloud Authentication
# ===================================================
# SAP Business Accelerator Hub API Sandbox Key
SAP_API_KEY=your_sap_business_hub_api_key

# ===================================================
# Optional Endpoint Overrides
# ===================================================
# SAP_BILLS_URL=https://sandbox.api.sap.com/bill/v2/bills
# SAP_SUBSCRIPTIONS_URL=https://sandbox.api.sap.com/subscription/v1/subscriptions
```

---

## 14. Running and Using the Application

### Starting the Server

#### Method 1: Using the Windows Batch Script
Run the automated launch script:
```cmd
run.bat
```
This script compiles the application, resolves available network ports, launches `BillServer`, and automatically opens `http://localhost:8080` (or `8085`) in your default browser.

#### Method 2: Using Maven Directly
```bash
mvn.cmd compile exec:java -Ddb.host=localhost -Ddb.port=5432 -Ddb.user=postgres -Ddb.pass=secret -Ddb.name=sap_bills
```

### Inspecting Stored Database Data
To inspect stored database tables and records directly from your terminal, execute:
```cmd
view_db_data.bat
```
This utility queries the active database (PostgreSQL or H2) and displays tabular summaries of recorded bills, subscriptions, and sync logs in your terminal.

### Using the Web Console

Open your web browser and navigate to `http://localhost:8080`:

1. **Dashboard:** Displays real-time counts, primary and secondary status breakdowns, and currency distributions.
2. **Bills Explorer:** Allows filtering invoices by status (`OPEN`, `CLOSED`, `IN_PROCESS`) and searching by customer, bill ID, or currency.
3. **Service Views:** Use the left navigation sidebar to browse records across Subscriptions, Products, Usage Records, Allowances, Forecasts, and Rate Plans.
4. **Data Sync:** Click **Sync Now** to trigger live data ingestion from the SAP Cloud API.
5. **Sync Logs:** View detailed execution audit logs with timestamps, durations, and HTTP statuses.
6. **API Reference:** Click the **API Reference** link to inspect endpoint documentation.

---

## 15. Automated Testing & Verification

The project includes an automated test suite comprising 28 unit and integration tests across 9 test classes, built with **JUnit 5** and **Mockito**:

```
-------------------------------------------------------
 T E S T S
-------------------------------------------------------
Running projectsap.sap.bill.TestAutoPojoConversion       [2 tests passed]
Running projectsap.sap.bill.TestSapApi                  [1 test passed]
Running projectsap.sap.common.GenericSapParserTest      [5 tests passed]
Running projectsap.sap.common.SapAutoServiceManagerTest [3 tests passed]
Running projectsap.sap.common.SapServiceRegistryTest    [4 tests passed]
Running projectsap.sap.core.client.SapApiClientTest     [2 tests passed]
Running projectsap.sap.core.db.DatabaseManagerTest      [4 tests passed]
Running projectsap.sap.core.server.BillServerTest       [5 tests passed]
Running projectsap.sap.subscription.TestSubscriptionAutoPojo [2 tests passed]

Results:
Tests run: 28, Failures: 0, Errors: 0, Skipped: 0
```

### Executing the Tests
Run the standard test command:
```bash
mvn.cmd test
```

### Running the End-to-End Test Suite
Run the unified integration runner, which exercises real-time ingestion, POJO deserialization, database transactions, and embedded HTTP endpoints:
```bash
mvn.cmd test-compile exec:java -Dexec.mainClass="projectsap.sap.MainApiTestRunner" -Dexec.classpathScope="test"
```

---

## 16. Known Operational Characteristics & Future Scope

### Known Operational Characteristics
- **Dynamic Services API Mutability:** In accordance with the system design, dynamic service registration via `POST /api/services` and deletion via `DELETE /api/services` are disabled (returning `400 Bad Request`) to maintain the integrity of the 7 predefined core services.
- **Nested JSON Serialization:** For dynamic services (`products`, `usage_records`), deeply nested objects and array structures are serialized into `TEXT` columns in the database rather than decomposed into child tables.
- **Port Allocation:** When starting the server in development environments with existing services bound to port `8080`, `BillServer` automatically probes subsequent ports (`8085`, `8081`, etc.) without throwing unhandled exceptions.

### Future Scope & Planned Enhancements
- **OAuth 2.0 Client Credentials Flow:** Transition from SAP Sandbox `APIKey` header authentication to production-grade OAuth 2.0 tokens (`mTLS` and JWT bearer grant types).
- **Bidirectional Ingestion (Webhooks):** Implement an HTTP endpoint capable of receiving asynchronous SAP Event Mesh webhooks when billing documents change state.
- **Streaming Export:** Add streaming export capabilities (NDJSON and Apache Parquet) to facilitate bulk data ingestion into enterprise data warehouses.

---

*Authored for the SAP Subscription Billing & Operations Console Integration Project.*
