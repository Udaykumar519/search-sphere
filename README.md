# SearchSphere

A product discovery platform built in stages: Spring Boot first, then Solr,
Kafka, Elasticsearch and semantic search. See [projectplan.md](projectplan.md)
for the roadmap.

**Current stage:** Phase 0, a minimal Spring Boot API.

## Requirements

- Java 21
- Maven 3.9 or later

## Run locally

```bash
cd backend
mvn spring-boot:run
```

In another terminal:

```bash
curl http://localhost:8080/api/health
# {"status":"UP"}
```

Stop the app with `Ctrl+C`.

## Run the tests

```bash
cd backend
mvn test
```

## Endpoints

| Endpoint | Purpose |
|---|---|
| `GET /api/health` | Simple check that the API is responding |
| `GET /actuator/health` | Spring Boot Actuator health, for monitoring tools |
