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

## Run in Docker

Needs only Docker; Java and Maven run inside the image build.

```bash
docker build -t search-sphere-backend ./backend
docker run -d --name search-sphere-backend -p 127.0.0.1:8080:8080 search-sphere-backend
curl http://localhost:8080/api/health
```

View logs with `docker logs search-sphere-backend`. Stop and remove the
container with `docker rm -f search-sphere-backend`.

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
