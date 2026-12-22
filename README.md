# SearchSphere

A product discovery platform built in stages: Spring Boot first, then Solr,
Kafka, Elasticsearch and semantic search. See [projectplan.md](projectplan.md)
for the roadmap.

**Current stage:** Phase 1, the product catalogue API backed by PostgreSQL.

## Run in Docker

Needs only Docker. This starts the API and a PostgreSQL database, and fills an
empty database with 2,880 demo products.

```bash
docker compose up -d --build
curl "http://localhost:8080/api/products?category=Footwear&sort=price_asc&size=5"
```

| Command | Effect |
|---|---|
| `docker compose logs -f backend` | Follow the API logs |
| `docker compose down` | Stop and remove the containers, keep the data |
| `docker compose down -v` | Also delete the product data |

The database password is a local development default. To change it, set
`POSTGRES_PASSWORD` in a `.env` file (ignored by Git) before the first start.

## Run the API without Docker

Needs Java 21 and Maven 3.9 or later. The database still runs in Docker:

```bash
docker compose up -d db
docker compose stop backend   # frees port 8080 if the API container is running
mvn -f backend/pom.xml spring-boot:run
```

## Run the tests

Docker must be running, because the tests start a temporary PostgreSQL.

```bash
cd backend
mvn test
```

## Endpoints

| Endpoint | Purpose |
|---|---|
| `GET /api/health` | Simple check that the API is responding |
| `GET /api/products` | List products, with filters, sorting and paging |
| `GET /api/products/{id}` | One product, or a 404 error |
| `POST /api/products` | Create a product |
| `PUT /api/products/{id}` | Replace a product |
| `GET /actuator/health` | Spring Boot Actuator health, for monitoring tools |

Query parameters for `GET /api/products`, all optional:

| Parameter | Meaning |
|---|---|
| `q` | Text contained in the name |
| `category`, `brand` | Exact match |
| `inStock` | `true` or `false` |
| `minPrice`, `maxPrice` | Inclusive price range |
| `sort` | `newest` (default), `price_asc`, `price_desc`, `rating`, `name` |
| `page`, `size` | Page number from 0, and items per page (default 20, maximum 100) |

The create and update endpoints have no authentication yet, so run this only locally.
