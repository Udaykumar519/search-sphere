# SearchSphere

A product discovery platform built in stages: Spring Boot first, then Solr,
Kafka, Elasticsearch and semantic search. See [projectplan.md](projectplan.md)
for the roadmap.

**Current stage:** Phase 5 complete: product search with Apache Solr, kept up to date
through Kafka events and recovering from failures by itself.

## Run in Docker

Needs only Docker. This starts the website, the API, PostgreSQL, Kafka, Solr and two admin tools,
and fills an empty database with 2,880 demo products.

```bash
docker compose up -d --build
```

Open http://localhost:3000 for the website, or call the API directly:

```bash
curl "http://localhost:8080/api/products?category=Footwear&sort=price_asc&size=5"
```

Products are copied into the Solr search index automatically: a few seconds after the
first start, and within a second or two of each change. After changing the Solr schema,
run `docker compose restart solr` and use **Rebuild index** on the Indexing page. See
[docs/indexing.md](docs/indexing.md) for how this works and recovers from failures.

| Page | Address |
|---|---|
| Website | http://localhost:3000 |
| Indexing status | http://localhost:3000/admin/indexing |
| Database GUI (Adminer) | http://localhost:8081, system `PostgreSQL`, server `db`; user, password and database are all `searchsphere` |
| Solr GUI | http://localhost:8983 |
| Kafka GUI | http://localhost:8082 |

| Command | Effect |
|---|---|
| `docker compose logs -f backend` | Follow the API logs |
| `docker compose down` | Stop and remove the containers, keep the data |
| `docker compose down -v` | Also delete the product data, search index and Kafka messages |

The database password is a local development default. To change it, set
`POSTGRES_PASSWORD` in a `.env` file (ignored by Git) before the first start.

## Run the API without Docker

Needs Java 21 and Maven 3.9 or later. The database, Solr and Kafka still run in Docker:

```bash
docker compose up -d db solr kafka
docker compose stop backend   # frees port 8080 if the API container is running
mvn -f backend/pom.xml spring-boot:run
```

## Work on the website

Needs Node.js 24 or later (or a recent 22), with the API running on port 8080.
Vite reloads the page as you edit:

```bash
cd frontend
npm install
npm run dev
```

Open http://localhost:5173.

## Run the tests

Docker must be running, because the backend tests start a temporary PostgreSQL, Kafka and Solr.

```bash
mvn -f backend/pom.xml test
npm --prefix frontend test
```

## Measure search quality

With the app running and indexed, `python3 relevance/evaluate.py` scores 40 sample
searches. See [docs/search.md](docs/search.md) for the results so far.

## Endpoints

| Endpoint | Purpose |
|---|---|
| `GET /api/health` | Simple check that the API is responding |
| `GET /api/products` | List products, with filters, sorting and paging |
| `GET /api/search?q=...` | Search products with Solr, best match first |
| `GET /api/search/suggestions?q=...` | Product names that complete the typed text |
| `GET /api/products/filters` | Categories and brands to filter by |
| `GET /api/products/{id}` | One product, or a 404 error |
| `POST /api/products` | Create a product |
| `PUT /api/products/{id}` | Replace a product |
| `DELETE /api/products/{id}` | Delete a product |
| `GET /api/admin/indexing` | Indexing status; the related actions are in [docs/indexing.md](docs/indexing.md) |
| `POST /api/admin/reindex` | Rebuild the whole search index from PostgreSQL |
| `GET /actuator/health` | Spring Boot Actuator health, for monitoring tools |

Optional query parameters for both `GET /api/products` and `GET /api/search`:

| Parameter | Meaning |
|---|---|
| `category`, `brand` | Exact match |
| `inStock` | `true` or `false` |
| `minPrice`, `maxPrice` | Inclusive price range |
| `minRating` | Lowest rating, from 0 to 5 |
| `sort` | `newest`, `price_asc`, `price_desc`, `rating`; also `name` when browsing and `relevance` when searching. Default: `newest` when browsing, `relevance` when searching |
| `page`, `size` | Page number from 0, and items per page (default 20, maximum 100) |

Search also requires `q`, the text to search for. See [docs/search.md](docs/search.md)
for how matching and ranking work.

The create, update, delete and admin endpoints have no authentication yet, so run this only locally.
