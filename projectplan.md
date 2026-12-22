# SearchSphere --- Industry-Standard Search Engineering Project Plan

> **Purpose:** Build a production-inspired, AI-powered product discovery
> platform and learn each concept while implementing it. This document
> is the source of truth for what to build and in what order. An AI
> coding agent (such as Claude Code) should read it before proposing or
> making changes, and must follow the working rules in `CLAUDE.md`,
> which take precedence on teaching style and approvals.

## 1. Project vision

Build **SearchSphere**, a web application for product discovery that
evolves in deliberate stages:

1.  A working website backed by Java 21 and Spring Boot.
2.  Apache Solr-powered keyword search and relevance tuning.
3.  Reliable asynchronous indexing with Kafka.
4.  Distributed-system capabilities: retries, idempotency, consistency,
    resilience and observability.
5.  Elasticsearch implementation of equivalent search capabilities.
6.  AI-powered semantic and hybrid search.
7.  Containerized deployment on Kubernetes, then AWS EKS.

The project must remain runnable and demonstrable at every milestone. Do
not introduce advanced infrastructure before the simpler version works.

### Why this domain?

A product catalogue gives us realistic search problems: full-text
search, structured filters, facets, sorting, autocomplete, typo
tolerance, relevance, synonyms, product updates, inventory changes,
analytics and recommendations.

### Target outcome

A portfolio project that can be demonstrated through: - A public Git
repository with clear documentation and architecture diagrams. - A
deployed website and API, when the cloud phase is reached. - Measured
search quality and performance, not unsupported claims. - Small,
technically meaningful LinkedIn progress updates. - Resume bullets that
describe implemented work and measured outcomes accurately.

## 2. Starting point and constraints

Known starting environment: - MacBook Air M4. - Java 21 installed. -
Maven installed. - Docker installed. - Begin with Apache Solr. Add
Elasticsearch later as a comparative learning exercise. - Use
approximately **2 hours per day** as the planning assumption. Adjust the
timeline based on actual availability and learning pace.

Before starting, verify versions and architecture rather than assuming a
tool is configured correctly.

Suggested checks:

``` bash
java -version
mvn -version
docker --version
docker compose version
uname -m
```

The expected Mac architecture is `arm64`. Prefer multi-architecture
container images. If an image does not support ARM64, document the
limitation and choose a compatible image or an explicit emulation
option.

## 3. High-level architecture --- target state

The architecture will evolve. This is the eventual direction, not the
first-day implementation.

``` text
                         SearchSphere Web UI
                                 |
                                 v
                       Spring Boot REST API
                         /             \
                        v               v
                 Search Service    Product Service
                        |               |
                        v               v
                  Search Engine     Product Database
                  Solr / Elastic         |
                                         v
                                  Outbox / Event
                                         |
                                         v
                                       Kafka
                                         |
                                         v
                                  Indexing Consumer
                                         |
                                         v
                                Solr / Elasticsearch

                    Search events / click events
                                 |
                                 v
                           Kafka (later)
                                 |
                                 v
                         Analytics / AI features

                 Observability: logs, metrics, traces
                 Deployment: Docker -> Kubernetes -> EKS
```

Important architectural principle: the product database is the source of
truth. Solr and Elasticsearch are search indexes/projections that can be
rebuilt from source data. Do not treat the search index as the primary
transactional database.

## 4. Technology roadmap

  -----------------------------------------------------------------------
  Area                    Initial choice          Later evolution
  ----------------------- ----------------------- -----------------------
  Language                Java 21                 Modern Java practices

  Backend                 Spring Boot, Spring     Spring Security if
                          Web, Validation         required

  Build                   Maven                   Maven profiles and CI

  Frontend                React + TypeScript (or  Search UX and analytics
                          a simple starter UI     screens
                          initially)              

  Primary database        PostgreSQL              Schema/indexing and
                                                  outbox patterns

  Search                  Apache Solr             Elasticsearch
                                                  comparison

  Messaging               None initially          Apache Kafka

  Containers              Docker, Docker Compose  Multi-service local
                                                  environment

  Testing                 JUnit 5, Mockito,       Testcontainers, load
                          Spring Boot Test        tests

  API documentation       OpenAPI / Swagger UI    Contract-first
                                                  practices

  Observability           Structured logs         Micrometer, Prometheus,
                                                  Grafana, tracing

  AI                      None initially          Embeddings, vector
                                                  search, hybrid
                                                  retrieval

  Orchestration           Docker Compose          Kubernetes, then AWS
                                                  EKS

  CI/CD                   GitHub Actions          Automated build, tests
                                                  and deployment
  -----------------------------------------------------------------------

Do not add every technology at the beginning. Each tool must solve a
problem introduced by an earlier milestone.

## 5. Repository structure

Start with a modular monolith. Keep boundaries clear without prematurely
creating microservices.

``` text
search-sphere/
├── CLAUDE.md
├── projectplan.md
├── README.md
├── docs/
│   ├── architecture/
│   ├── decisions/
│   └── experiments/
├── backend/
│   ├── pom.xml
│   └── src/
│       ├── main/java/.../
│       │   ├── product/
│       │   ├── catalog/
│       │   ├── search/
│       │   ├── indexing/
│       │   ├── analytics/
│       │   └── common/
│       └── test/
├── frontend/
├── infrastructure/
│   ├── docker/
│   ├── solr/
│   ├── kafka/
│   └── kubernetes/
├── scripts/
└── .github/workflows/
```

The exact package names and module boundaries can be refined during
implementation. Avoid creating empty modules solely to match this
diagram.

## 6. Implementation phases

Every phase is built in small steps that follow this loop:

1.  **Design:** Agree on the smallest next change and record important
    decisions.
2.  **Implement:** Make the change. When it introduces something new,
    include a short synopsis and the relevant industry standard at that
    point.
3.  **Test:** Verify expected behaviour and failure cases.
4.  **Measure:** Capture correctness, latency or throughput data where
    relevant.
5.  **Document:** Update the README and architecture decisions.
6.  **Share:** Publish a LinkedIn update only when there is a real
    result to show.

There are no separate learning steps. The "Concepts in play" list in
each phase is a reference checklist of what will come up during the
work, not a syllabus to study beforehand.

### Phase 0 --- Environment and engineering foundations

**Goal:** Prepare the Mac and repository.

Concepts in play: - Java 21 runtime vs JDK. - Maven lifecycle, dependencies and
plugins. - Git branches, commits and pull-request workflow. - Docker
images, containers, ports, volumes and networks. - HTTP, REST, JSON,
status codes and basic API design.

Implement: - Create a Git repository named `search-sphere`. - Create the
initial folder structure. - Create a Spring Boot application using Java
21 and Maven. - Add a health endpoint such as `GET /api/health`. - Add a
basic README with setup instructions. - Run the application locally and
in Docker.

Acceptance criteria: - `mvn test` succeeds. - Application starts
locally. - Health endpoint returns a successful response. - Docker image
builds and container starts. - A new developer can follow the README to
run it.

Deliverables: - Initial Git repository. - Working Spring Boot
application. - README and first architecture sketch.

### Phase 1 --- Build the basic website and catalogue API

**Goal:** Build a useful end-to-end application before introducing a
search engine.

Concepts in play: - Spring Boot controllers, services and repositories. -
Dependency injection and configuration. - DTOs vs entities. - Bean
Validation and exception handling. - PostgreSQL basics, tables, primary
keys, indexes and transactions. - Frontend-to-backend API communication.

Implement: - A clean product discovery website. - Product listing and
product detail pages. - Product creation/update endpoints for demo/admin
use. - PostgreSQL persistence. - Seed data with a few thousand realistic
products. - Basic filters implemented in the database only as a
temporary baseline. - Pagination and sorting.

Suggested product fields: - `id`, `name`, `description`, `brand`,
`category` - `price`, `rating`, `inStock` - `tags`, `createdAt`,
`updatedAt`

Suggested API: - `GET /api/products` - `GET /api/products/{id}` -
`POST /api/products` - `PUT /api/products/{id}`

Acceptance criteria: - Website can list products and open product
details. - Product data survives application restarts. - Validation and
error responses are consistent. - Pagination and sorting work. - Tests
cover service and API behaviour.

Do not build Solr integration yet. Get the data and API flow working
first.

### Phase 2 --- Apache Solr fundamentals and keyword search

**Goal:** Replace the temporary database text-search approach with real
search-engine retrieval.

Concepts in play: - Inverted index and postings lists. -
Tokenization, analysis chains and analyzers. - Index-time vs query-time
analysis. - Fields, field types, schema and dynamic fields. - Documents,
unique keys and commits. - Query parser basics. - BM25 and relevance
scoring. - Solr cores vs collections. - SolrCloud concepts: shards,
replicas, leaders and ZooKeeper. - Filters vs query clauses.

Implement: - Run Solr in Docker for local development. - Create a
product collection and define its schema/configuration. - Write an
indexing service that sends product documents to Solr. - Index the
catalogue. - Implement `GET /api/search?q=...`. - Display results on the
website. - Add exact field matching and multi-field search. - Keep
PostgreSQL as source of truth.

Acceptance criteria: - A product can be indexed and retrieved. - Search
results are displayed in the website. - Search API handles empty,
invalid and normal queries. - Re-indexing the same product does not
create duplicates. - Search behaviour and schema are documented.

Experiments to record: - Search on product name only vs name +
description + brand. - Different field boosts. - Standard analysis vs a
language-appropriate analyzer. - Query-time and index-time analysis
differences.

### Phase 3 --- Search relevance and user experience

**Goal:** Make search useful, not merely functional.

Concepts in play: - BM25 intuition and scoring. - Field boosts and phrase
queries. - Exact-match boosting. - Fuzzy queries and typo tolerance. -
Synonyms and synonym management. - Autocomplete and suggesters. -
Faceted navigation. - Filter queries and filter caching. - Sorting and
pagination. - Highlighting. - Zero-result handling. - Relevance
evaluation: precision, recall, MRR and NDCG.

Implement progressively: 1. Multi-field search with deliberate boosts.
2. Exact product-name preference. 3. Category, brand, price and rating
filters. 4. Facets for category and brand. 5. Sorting by relevance,
price and rating. 6. Highlighted matching terms. 7. Autocomplete. 8.
Typo tolerance and synonym support. 9. Useful zero-results experience.

Create a small labelled relevance dataset: - 30--50 representative
queries. - Expected relevant product IDs for each query. - Baseline
results and improved results.

Measure: - Precision@K and/or Recall@K. - MRR or NDCG for ranked
results. - Search latency (p50, p95 and p99). - Zero-result query rate
for the demo dataset.

Acceptance criteria: - Search supports the major user-facing features. -
Relevance experiments are repeatable. - Improvements are supported by
measured comparisons, not subjective statements.

### Phase 4 --- Production-style indexing and data consistency

**Goal:** Understand how a real catalogue keeps its search index up to
date.

Concepts in play: - Full indexing vs incremental indexing. - Batch indexing and
bulk operations. - Idempotency. - At-least-once delivery. - Eventual
consistency. - Retry and dead-letter queue patterns. - Backpressure and
rate limiting. - Reconciliation and re-indexing. - Database transaction
boundaries. - Transactional outbox pattern and why dual writes are
dangerous.

Implement in steps: 1. Add product update timestamps and versioning. 2.
Build a full-reindex job. 3. Build an incremental indexing job. 4. Add
retry handling and structured error logs. 5. Make indexing idempotent.
6. Add a reconciliation process to detect missing/stale documents. 7.
Document the expected indexing delay and failure recovery process.

Initially, a scheduled job or direct application flow is enough.
Introduce Kafka in the next phase.

Acceptance criteria: - Updating a product eventually updates its search
document. - Replaying an update does not corrupt the index. - Failed
indexing can be retried. - A full rebuild can restore the search index
from PostgreSQL. - Indexing lag and failures are visible.

### Phase 5 --- Kafka and event-driven indexing

**Goal:** Decouple product writes from search indexing.

Concepts in play: - Kafka brokers, topics, partitions and replicas. - Producers,
consumers and consumer groups. - Keys, ordering and partitioning. -
Offsets and consumer lag. - Delivery semantics and duplicates. - Retry
topics and dead-letter topics. - Schema evolution and event
versioning. - Outbox pattern. - Consumer idempotency and poison
messages.

Implement: - Run Kafka locally using Docker Compose. - Publish
`ProductCreated`, `ProductUpdated` and `ProductDeleted` events. - Use a
stable product ID as the event key. - Create a separate indexing
consumer. - Consume events and update Solr. - Add retry and dead-letter
handling. - Add an outbox table so product database changes and event
publication are reliable. - Expose indexing status/lag for the demo.

Acceptance criteria: - Product API does not need to synchronously index
Solr. - Events are consumed and reflected in search. - Duplicate events
are safe. - Failed messages can be inspected and replayed. - Consumer
restart does not silently lose committed work. - Partitioning and
ordering decisions are documented.

### Phase 6 --- Distributed systems, resilience and observability

**Goal:** Make the application understandable and resilient under
failure.

Concepts in play: - Replication, partitioning and horizontal scaling. -
Availability vs consistency trade-offs. - Eventual consistency. -
Timeouts, retries, exponential backoff and jitter. - Circuit breakers
and bulkheads. - Load balancing and health checks. - Caching and cache
invalidation. - Hot partitions and consumer lag. - Graceful shutdown. -
Failure isolation and recovery.

Implement: - Configure sensible connection and request timeouts. - Add
bounded retries; avoid infinite retry loops. - Add circuit breaking
where justified. - Add health/readiness endpoints. - Add structured logs
with correlation/request IDs. - Add Micrometer metrics. - Export metrics
to Prometheus and build Grafana dashboards. - Track API latency, search
latency, error rate, indexing failures and Kafka lag. - Run controlled
failure experiments: stop Solr, stop Kafka, restart the consumer and
introduce slow responses.

Acceptance criteria: - Failure scenarios are repeatable and
documented. - The API fails gracefully when a dependency is
unavailable. - Metrics and logs help identify the failing component. -
Recovery behaviour is tested. - No resilience mechanism is added without
explaining the failure it addresses.

### Phase 7 --- Elasticsearch comparison

**Goal:** Learn a second major search platform by implementing
equivalent use cases.

Concepts in play: - Elasticsearch architecture and distributed indexing. - Index,
shard, replica and mapping concepts. - Text and keyword fields. -
Inverted index and analyzers. - Query DSL. - BM25, filters, aggregations
and aliases. - Operational differences between Solr and Elasticsearch.

Implement: - Run Elasticsearch locally in Docker if the selected version
supports the Mac architecture. - Create an equivalent product mapping. -
Build a separate search-engine adapter behind a common application
interface. - Index the same dataset into both engines. - Run the same
relevance test queries. - Compare ranking, latency, configuration and
operational trade-offs.

Acceptance criteria: - The application can select Solr or Elasticsearch
through configuration. - Both engines support the agreed core search
features. - A comparison document explains what differs and why. - Do
not claim one engine is universally faster or better; compare the same
workload and environment.

### Phase 8 --- AI-powered semantic and hybrid search

**Goal:** Add AI capabilities that improve retrieval rather than adding
AI as decoration.

Concepts in play: - Lexical vs semantic retrieval. - Embeddings and vector
similarity. - Chunking (where applicable) and text representation. -
Vector search and approximate nearest neighbours. - Dense vs sparse
retrieval. - Hybrid retrieval. - Reciprocal Rank Fusion (RRF) or another
documented fusion strategy. - Reranking and relevance evaluation. -
Embedding model selection, latency, cost and versioning. - Prompt
injection and untrusted user/product text if an LLM is used.

Implement progressively: 1. Generate embeddings for product name,
description and useful attributes. 2. Store vectors in a supported
vector-search setup. 3. Implement semantic search for natural-language
queries. 4. Combine lexical and semantic results. 5. Evaluate hybrid
ranking against the lexical baseline. 6. Add optional reranking only if
evaluation shows value. 7. Add a query-understanding layer for intent or
attribute extraction. 8. Show why a result matched, using grounded
signals rather than invented explanations.

Possible user queries: - "lightweight laptop for software development" -
"waterproof shoes for monsoon" - "budget headphones with good noise
cancellation"

Architecture decision: - Start with the simplest vector capability
supported by the chosen engine/version. - Do not add a separate vector
database unless a real requirement justifies it. - Keep an engine/model
abstraction so embedding generation can be changed. - Store model name
and version with generated vectors. - Never send private or sensitive
data to an external model without understanding the data and privacy
implications.

Acceptance criteria: - Semantic search returns useful results for
selected test queries. - Hybrid search is evaluated against lexical
search. - Embedding generation failures do not break normal keyword
search. - Model/version changes have a documented re-embedding
strategy. - Latency and cost are measured.

### Phase 9 --- Kubernetes and AWS EKS

**Goal:** Deploy the system with production-inspired operational
practices.

Concepts in play: - Containers vs pods. - Deployments, Services and ConfigMaps. -
Secrets and service accounts. - Readiness and liveness probes. -
Requests, limits and autoscaling. - Persistent volumes and stateful
workloads. - Ingress and load balancing. - Helm basics. - Kubernetes
networking and DNS. - EKS control plane, managed node groups and IAM
integration. - Logs, metrics, rollout and rollback.

Implement in steps: 1. Make every application component container-ready.
2. Run the multi-service setup with Docker Compose. 3. Deploy the Spring
Boot API to local Kubernetes (for example, Minikube or kind). 4. Deploy
the frontend and configure service communication. 5. Deploy supporting
components carefully; understand storage and operational requirements
before running stateful systems in Kubernetes. 6. Add probes, resource
requests/limits and configuration management. 7. Add Helm charts or a
clearly documented deployment approach. 8. Deploy to AWS EKS only after
local Kubernetes works. 9. Configure secure access, secrets, ingress,
monitoring and cost controls. 10. Document teardown steps to avoid
unexpected cloud charges.

Acceptance criteria: - Local Kubernetes deployment works. - Rolling
deployment and rollback are demonstrated. - Health probes and resource
limits are configured. - EKS deployment is reproducible from
documentation. - Cloud spend is monitored and resources are removed when
not in use.

### Phase 10 --- Performance, security and portfolio readiness

**Goal:** Turn the project into a credible engineering portfolio.

Concepts in play: - Load testing and workload modelling. - Throughput, concurrency
and latency percentiles. - JVM memory, GC and thread-pool basics. -
Search-engine cache and merge behaviour. - API authentication and
authorization. - Input validation, rate limiting and secrets
management. - Dependency and container image scanning. - CI/CD and
release practices.

Implement: - Create realistic test data at multiple sizes. - Use a
load-testing tool such as k6 or Gatling. - Establish a baseline and test
after each meaningful optimization. - Capture p50, p95, p99, throughput
and error rate. - Profile bottlenecks before optimizing. - Add
authentication to admin/write APIs. - Add rate limits and secure
configuration. - Add CI to run tests and build artifacts/images. - Add
architecture diagrams, API docs, demo screenshots and a short demo
video.

Acceptance criteria: - Performance claims are reproducible and include
environment/workload details. - No secrets are committed. - CI runs
tests and builds successfully. - README explains architecture, local
setup, APIs, design decisions and limitations. - A reviewer can run the
project without needing private instructions.

## 7. Suggested website pages

Build only the pages needed for the current phase.

1.  **Home / Search:** prominent search bar, autocomplete, recent
    queries and featured categories.
2.  **Search Results:** product cards, filters, facets, sorting,
    pagination and result count.
3.  **Product Details:** description, brand, price, rating and
    availability.
4.  **Admin / Catalogue:** create or update demo products.
5.  **Indexing Dashboard:** indexing status, event processing and
    failures (later phases).
6.  **Search Analytics:** popular queries, zero-result queries and
    latency trends (later phases).
7.  **Search Lab:** compare query configurations, Solr vs Elasticsearch,
    and lexical vs hybrid results (later phases).

The website is a demonstration surface for backend/search engineering.
Do not spend disproportionate time on visual polish before the search
functionality is working.

## 8. Testing strategy

Use tests at the layer where each behaviour belongs.

-   **Unit tests:** analyzers/configuration helpers, ranking logic,
    validation and mapping.
-   **API integration tests:** Spring Boot endpoints and error handling.
-   **Database integration tests:** repositories and transactions.
-   **Search integration tests:** real Solr/Elasticsearch containers
    where practical.
-   **Messaging tests:** Kafka producer/consumer behaviour, duplicates
    and retries.
-   **End-to-end tests:** critical user journey from search box to
    results.
-   **Load tests:** representative search and indexing workloads.
-   **Failure tests:** dependency unavailable, consumer restart, retry
    exhaustion and stale index recovery.

Do not rely only on mocks for search-engine or Kafka behaviour. Use real
dependencies in integration tests for important contracts.

## 9. Engineering decision records

For every significant choice, create a short document under
`docs/decisions/`, for example:

-   `ADR-001-modular-monolith-first.md`
-   `ADR-002-postgresql-as-source-of-truth.md`
-   `ADR-003-solr-as-initial-search-engine.md`
-   `ADR-004-kafka-for-asynchronous-indexing.md`
-   `ADR-005-outbox-for-reliable-events.md`
-   `ADR-006-solr-and-elasticsearch-abstraction.md`
-   `ADR-007-hybrid-search-approach.md`

Each decision record should contain: - Context/problem. - Options
considered. - Decision. - Trade-offs and consequences. - What would make
us revisit the decision.

## 10. LinkedIn and resume strategy

Post only after completing a demonstrable milestone. A good update
explains the problem, the concept learned, what was implemented, and
what was measured.

Suggested milestone posts: 1. Project kickoff: building a search
platform and why. 2. Spring Boot + PostgreSQL catalogue API. 3. First
Solr index and keyword search. 4. Relevance tuning: field boosts and
BM25 experiments. 5. Faceted search, autocomplete and typo tolerance. 6.
Reliable incremental indexing and idempotency. 7. Kafka-based
asynchronous indexing and consumer recovery. 8. Observability and
controlled failure experiments. 9. Solr vs Elasticsearch comparison with
a repeatable dataset. 10. Semantic and hybrid search evaluation. 11.
Kubernetes deployment and EKS lessons. 12. Final architecture and
measured performance results.

Do not publish confidential employer information, production data,
credentials, customer data or proprietary architecture.

### Resume bullet template

Use only after the feature is genuinely implemented and measured:

-   Built a Java 21 and Spring Boot product discovery platform
    integrating Apache Solr for multi-field search, relevance tuning,
    faceted navigation and autocomplete.
-   Implemented asynchronous product indexing using Kafka, including
    idempotent consumers, retry handling and dead-letter processing.
-   Designed observable search and indexing workflows with metrics for
    latency, errors and consumer lag.
-   Evaluated Solr and Elasticsearch using a shared dataset and
    repeatable relevance and latency tests.
-   Implemented semantic and hybrid retrieval using embeddings and
    evaluated ranking quality against a lexical baseline.
-   Containerized and deployed the application to Kubernetes / AWS EKS
    with health probes, resource controls and CI/CD.

Replace generic statements with real numbers only after measurement.
State dataset size, test conditions and environment where appropriate.

## 11. Working schedule and realistic pacing

At approximately 2 hours per day, use a repeatable session structure:

-   5--10 minutes: pick the next small step and agree on the approach.
-   85--95 minutes: implementation, with concepts explained briefly as
    they come up.
-   15--20 minutes: tests, Git commit and progress log.

A practical weekly rhythm: - Days 1--2: build the smallest working
version. - Day 3: extend the feature. - Day 4: test edge cases and
failure paths. - Day 5: measure, debug and improve. - Day 6: document
and prepare a short progress update. - Day 7: buffer/rest.

This is a multi-month project. Do not optimize for finishing every phase
quickly. The target is understanding and being able to defend each
engineering decision.

## 12. Progress tracker

Update this checklist as milestones are completed.

### Foundations and application

-   [x] Phase 0: Environment and repository
-   [x] Phase 1: Website, Spring Boot API and PostgreSQL

### Search engineering

-   [x] Phase 2: Solr keyword search
-   [x] Phase 3: Relevance, filters, facets and autocomplete
-   [x] Phase 4: Reliable full and incremental indexing

### Distributed systems

-   [x] Phase 5: Kafka event-driven indexing
-   [ ] Phase 6: Resilience and observability

### Search and AI expansion

-   [ ] Phase 7: Elasticsearch comparison
-   [ ] Phase 8: Semantic and hybrid search

### Deployment and portfolio

-   [ ] Phase 9: Kubernetes and AWS EKS
-   [ ] Phase 10: Performance, security and portfolio readiness

For each phase, record: - Start date and completion date. - Concepts
understood. - Features implemented. - Tests added. - Measurements
captured. - Problems encountered and how they were solved. - LinkedIn
post URL, if published.

## 13. Rules for the AI coding agent

The AI coding agent must follow these rules whenever working on this
repository. `CLAUDE.md` holds the full rules on teaching style and on
approval for system changes, and wins if anything here conflicts.

1.  Read `CLAUDE.md`, `projectplan.md` and the current `README.md` (once
    it exists) before suggesting the next task.
2.  Inspect the actual repository and existing code before proposing
    edits. Never assume files or implementation details exist.
3.  Work on the **current phase only**. Do not jump ahead to Kafka, AI,
    Kubernetes or EKS unless the current phase is complete or the user
    explicitly asks.
4.  Teach during implementation, not before it. Give a short synopsis
    and the industry standard only when the current step needs it, in
    beginner-friendly but accurate language. No lectures.
5.  Break work into small steps that can be completed in a roughly 1--2
    hour session.
6.  Give exact file paths, commands and expected output. Briefly explain
    the important or non-obvious code, not every line. Get approval
    before any command that installs, downloads or changes system
    state.
7.  Prefer normal, readable Java and clear Spring Boot layering. Avoid
    unnecessary abstractions, frameworks and microservices.
8.  Use Java 21 and Maven unless the user explicitly changes the stack.
9.  Do not replace working code or rewrite entire files unnecessarily.
    Make the smallest safe change.
10. Before adding a dependency or infrastructure component, briefly
    explain why it is needed and what simpler alternative exists, then
    wait for approval.
11. Include tests with implementation. Do not claim a feature works
    without running or explaining how to run its verification.
12. Never invent benchmark numbers, test results, cloud deployment
    status or completed milestones.
13. Keep PostgreSQL as the source of truth; search engines are
    rebuildable indexes.
14. Treat duplicate events, retries, ordering, stale data and recovery
    as first-class engineering concerns when Kafka is introduced.
15. Keep secrets, tokens and personal data out of Git and public logs.
16. After each task, report briefly:
    -   What changed (files and behaviour).
    -   Any new concept used, in one line.
    -   Commands/tests to run and their results.
    -   Any limitations or follow-up work.
    -   The next smallest recommended task.
17. Update this plan's progress tracker only when the user confirms the
    milestone is complete. Do not mark work complete merely because code
    was generated.
18. Help prepare a LinkedIn post only when a real, verifiable milestone
    has been achieved. Keep the wording technically accurate and
    natural.
19. If the user is confused or asks for more, explain the concept with a
    small example from the project, then continue.
20. Ask one focused question only when a necessary decision cannot be
    safely inferred. Otherwise choose a sensible beginner-friendly
    default and explain it.

## 14. First task --- start here

Do not start with Solr, Kafka or AI. First establish a clean, working
Spring Boot application.

**Task 1: Verify the local development environment.**

Run these read-only checks. If something is missing or misconfigured,
explain the fix and wait for approval before changing anything:

``` bash
java -version
mvn -version
docker --version
docker compose version
uname -m
```

Then create the repository and initialize a Java 21 Spring Boot Maven
application with: - Spring Web - Spring Boot Actuator - Spring Boot Test

Implement only: - `GET /api/health` - A basic application test - A
README with local run instructions

Run the application and verify the endpoint before moving to the next
task.

**Definition of done:** the app runs locally, tests pass, the health
endpoint responds successfully, and the initial code is committed to
Git.

------------------------------------------------------------------------

## Guiding principle

**Build the smallest solution, understand each piece as you add it, test
it, measure it, and document the trade-offs.**

A project with fewer technologies implemented deeply is more valuable in
an interview than a project that lists Solr, Kafka, AI, Kubernetes and
AWS without being able to explain how they work together.
