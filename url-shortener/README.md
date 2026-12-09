# URL Shortener

A URL-shortening REST API built with Java 17 and Spring Boot. It converts long URLs into short codes, redirects visitors to the original URL, caches lookups in Redis, and records asynchronous click analytics in PostgreSQL.

## Features

- Create short URLs with optional expiry timestamps
- Redirect short codes using HTTP 302 responses
- Cache URL lookups in Redis
- Record click count, unique visitor count, and 30-day click history
- Validate API requests with Jakarta Bean Validation
- Manage PostgreSQL schema changes with Flyway
- Use asynchronous analytics recording

## Technology Stack

| Technology | Purpose |
|---|---|
| Java 17 | Application runtime |
| Spring Boot 4.2 | REST API and dependency injection |
| Spring Web MVC | HTTP controllers and responses |
| Spring Data JPA / Hibernate | Database persistence |
| PostgreSQL 16 | Primary data store |
| Flyway | Database migrations |
| Redis 7 | URL lookup cache |
| Spring Data Redis | Redis integration |
| Jakarta Validation | Request validation |
| Gradle | Build and test automation |
| Docker Compose | Local infrastructure |

## API Endpoints

### Create a short URL

```http
POST /api/v1/urls
Content-Type: application/json

{
  "originalUrl": "https://pm.com/a/long/path",
  "expiresAt": "2027-01-01T00:00:00Z"
}
```

Response: `201 Created`

```json
{
  "shortCode": "2N9",
  "shortUrl": "http://localhost:8080/2N9",
  "originalUrl": "https://example.com/a/long/path",
  "createdAt": "2026-12-08T18:00:00Z",
  "expiresAt": "2027-01-01T00:00:00Z"
}
```

### Redirect

```http
GET /2N9
```

Response: `302 Found` with an HTTP `Location` header pointing to the original URL.

### Get analytics

```http
GET /api/v1/urls/2N9/analytics
```

Response: `200 OK` with total clicks, unique visitors, and recent daily click counts.

## Local Setup

### Prerequisites

- Java 17
- Docker Desktop
- Git

### Start infrastructure

```powershell
docker compose up -d
```

This starts PostgreSQL on port `5432` and Redis on port `6379`.

### Run the application

```powershell
.\gradlew.bat bootRun
```

The API is available at `http://localhost:8080`.

### Run tests

```powershell
.\gradlew.bat test
```

Tests use H2 instead of PostgreSQL and disable Flyway.

## Database Migrations

Flyway migrations are stored in `src/main/resources/db`:

- `V1__init.sql` — creates the short URL table and sequence
- `V2__create_click_events.sql` — creates analytics event storage

Hibernate is configured with `ddl-auto: validate`, so the database schema must match the JPA entities.

## Architecture

```text
┌─────────┐     ┌──────────────────┐     ┌────────────────┐
│ Client  │────▶│ RateLimitFilter  │────▶│ UrlController  │
└─────────┘     │ Redis Lua script │     └───────┬────────┘
                └──────────────────┘             │
                                      ┌─────────┴──────────┐
                                      │                    │
                                      ▼                    ▼
                              ┌────────────┐       ┌──────────────┐
                              │ Redis Cache│◀────▶│  PostgreSQL  │
                              │ cache-aside│      │ short_urls   │
                              └────────────┘       └──────┬───────┘
                                                          │
                                                          ▼
                                                 ┌──────────────────┐
                                                 │ @Async Analytics │
                                                 │ PostgreSQL writes│
                                                 │   click_events   │
                                                 └──────────────────┘
```

PostgreSQL is the source of truth. Redis accelerates hot-link lookups and provides distributed, atomic rate limiting.

## Key Engineering Decisions

### Base62 short codes and collision prevention

Generated short codes are encoded from the next PostgreSQL sequence value using Base62. A sequence is monotonically unique, Base62 conversion is deterministic, and the database's unique constraint provides a final collision safeguard. Encoding and database lookup do not require probabilistic collision retries, making generation effectively O(1).

Custom aliases use a separate validation path and return `409 Conflict` when already in use.

### 302 instead of 301 redirects

The redirect endpoint uses HTTP `302 Found`, not `301 Moved Permanently`. A 301 can be aggressively cached by browsers and intermediaries, preventing users from reaching a later expired URL or generating accurate click events. A 302 keeps redirect behavior under application control and allows expiration and analytics decisions to remain accurate.

### Cache-aside with cache eviction

Short-code resolution first checks Redis, then loads PostgreSQL on a cache miss and stores the original URL with a TTL. Redis minimizes database reads for hot links. Cache entries are explicitly evicted when a short URL is deleted, preventing a deleted link from being served from stale cache data.

### Asynchronous click tracking

Redirect metadata such as IP, user agent, and referrer is extracted before entering `@Async` work because the servlet request may be recycled. Analytics persistence then runs asynchronously, keeping the redirect response fast. This is best-effort tracking: analytics failures do not replace or delay the redirect response.

IP values are hashed before analytics storage rather than retaining raw IP addresses.

### Atomic distributed rate limiting

`OncePerRequestFilter` identifies each client and executes an atomic Redis Lua script. The script increments the counter and establishes TTL state in one operation. This avoids check-then-increment races and provides consistent rate limiting across multiple application instances.

## Quick Start

### Prerequisites

- Docker Desktop
- Java 17

### Start everything with Docker Compose

```powershell
docker compose up --build -d
```

This starts:

- URL shortener API on `http://localhost:8080`
- PostgreSQL on `localhost:5432`
- Redis on `localhost:6379`

Swagger UI:

- `http://localhost:8080/swagger-ui/index.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

### Run locally with Gradle

```powershell
docker compose up -d
.\gradlew.bat bootRun
```

Stop and remove containers:

```powershell
docker compose down
```

### Run tests

```powershell
.\gradlew.bat test
```

Tests use H2 instead of PostgreSQL and disable Flyway.

## Interview Questions

### Java Fundamentals

1. What is the difference between JDK, JRE, and JVM?
2. Explain the difference between `==` and `equals()`.
3. Why should `hashCode()` be consistent with `equals()`?
4. What are immutable objects, and what are their advantages?
5. Explain `String`, `StringBuilder`, and `StringBuffer`.
6. What is the difference between checked and unchecked exceptions?
7. What is a `finally` block, and can it be skipped?
8. Explain Java collections: `List`, `Set`, `Queue`, and `Map`.
9. What is the difference between `ArrayList` and `LinkedList`?
10. What is the difference between `HashMap` and `ConcurrentHashMap`?
11. Explain generics and type erasure.
12. What are streams, lambda expressions, and functional interfaces?
13. What is the difference between `Optional` and a null check?
14. What is the Java memory model?
15. Explain heap and stack memory.
16. What is garbage collection, and how can memory leaks occur?
17. What are strong, weak, and soft references?
18. What is the difference between an interface and an abstract class?
19. Explain composition versus inheritance.
20. What are markers, nested classes, and records?

### Concurrency and Multithreading

1. What is a thread, process, and executor?
2. Explain thread lifecycle states.
3. What is thread safety?
4. What is a race condition?
5. What is a deadlock, and how can it be prevented?
6. What is a volatile variable?
7. Explain `synchronized` versus `ReentrantLock`.
8. What is `CompletableFuture`?
9. How does `@Async` work in Spring?
10. What happens if an async request has an exception?
11. What is a thread pool, and what are its core configuration settings?
12. What is the difference between `parallelStream()` and sequential streams?
13. What is an atomic variable?
14. What happens when a task is submitted to an exhausted thread pool?
15. How would you design click recording without blocking redirects?

### Spring and Spring Boot

1. What does `@SpringBootApplication` contain?
2. What is dependency injection?
3. What is inversion of control?
4. What is the difference between `@Component`, `@Service`, `@Repository`, and `@Controller`?
5. Explain singleton, prototype, request, and session bean scopes.
6. What is a bean lifecycle?
7. What is constructor injection, and why is it preferred?
8. What is `@Value` used for?
9. How does Spring resolve configuration properties?
10. What is the difference between `@Controller` and `@RestController`?
11. How does exception handling work with `@RestControllerAdvice`?
12. What is the purpose of `@Transactional`?
13. Explain rollback behavior and transaction propagation.
14. What is Spring MVC request processing flow?
15. What is `OpenEntityManagerInView`, and why is it disabled here?
16. How do Spring profiles work?
17. What is Spring Actuator, and what should be exposed in production?
18. What is component scanning?
19. How do you test controllers and services?
20. What is `MockMvc` versus `@SpringBootTest`?

### REST and Web Development

1. What makes an API RESTful?
2. Explain HTTP methods and their idempotency.
3. What is the difference between 301 and 302 redirects?
4. Which status codes should be used for create, redirect, not found, gone, and validation errors?
5. What is the difference between 401 and 403?
6. What is content negotiation?
7. What should be included in API versioning?
8. How should pagination be designed?
9. What is a URI, URL, and URN?
10. What headers are required for redirect and CORS responses?
11. How should API errors be represented consistently?
12. What is HATEOAS?
13. What is the difference between PUT and PATCH?
14. How should malicious or unsafe URL inputs be validated?
15. How do you protect an API from abuse and excessive short-link creation?

### Jakarta Validation

1. What is the difference between Jakarta Validation and Hibernate Validator?
2. What does `@Valid` do?
3. Which validation annotations are commonly used?
4. What happens if a `record` field fails validation?
5. How do you create a custom constraint validator?
6. How should validation errors be returned to clients?
7. Where should validation logic live?
8. How do you validate a nested object?
9. What is method validation?
10. How do you distinguish structural validation from business-rule validation?

### JPA and Hibernate

1. What is the difference between JPA and Hibernate?
2. What is an entity?
3. What does `@Table` do?
4. What is the difference between `GenerationType.IDENTITY` and `SEQUENCE`?
5. What are `EAGER` and `LAZY` loading?
6. What is the N+1 query problem?
7. What is a JPA repository derived query?
8. How do native queries differ from JPQL?
9. What is a projection or DTO query?
10. What is optimistic locking?
11. What is pessimistic locking?
12. When would you use `@EntityGraph`?
13. What is a persistence context?
14. What is the difference between `save()`, `saveAndFlush()`, and `flush()`?
15. What is a dirty check?
16. How does `ddl-auto: validate` differ from `update`?
17. Why should database migrations, rather than Hibernate schema generation, manage production schemas?
18. What is a transaction boundary in a REST service?
19. What is a cascade, and why can it be dangerous?
20. How would you index a table for short-code and analytics queries?

### PostgreSQL and SQL

1. How do indexes work?
2. What is a B-tree index?
3. Explain primary and unique keys.
4. What is the difference between `BIGSERIAL` and `IDENTITY`?
5. What is an execution plan?
6. What is `EXPLAIN ANALYZE` used for?
7. How do transactions provide isolation?
8. Explain PostgreSQL isolation levels.
9. What is a deadlock in a database?
10. When should a table be partitioned?
11. What is the difference between normalization and denormalization?
12. How do you prevent duplicate short codes?
13. How does a composite index order affect query performance?
14. How would you count unique IP hashes efficiently?
15. How would you aggregate daily clicks for the last 30 days?
16. What is connection pooling, and what does Hikari manage?
17. What problems occur when database connections are exhausted?
18. How would you perform a zero-downtime schema migration?
19. What is Flyway repair used for?
20. Why should Flyway migration files be immutable after deployment?

### Redis and Caching

1. What is Redis, and how does it differ from PostgreSQL?
2. What is cache-aside (lazy loading)?
3. What is read-through caching?
4. What is write-through caching?
5. What is cache stampede?
6. How do TTL and eviction policies work?
7. What is the thundering herd problem?
8. How would you handle a Redis outage?
9. What is cache penetration?
10. What is cache poisoning?
11. How would you cache a missing short-code lookup safely?
12. What is a Redis key naming strategy?
13. How do you prevent a cache key from growing without bounds?
14. What is Redis serialization?
15. Why can distributed caching improve read latency?

### Docker and Deployment

1. What is the difference between an image and a container?
2. What is Docker Compose used for?
3. What is the difference between a bind mount and a volume?
4. Why is PostgreSQL data stored in a named volume?
5. How does port publishing differ from container networking?
6. What is a health check?
7. What is a 12-factor application?
8. How should secrets be managed?
9. What is the difference between horizontal and vertical scaling?
10. How would you deploy multiple API instances behind a load balancer?
11. What happens when sessions or local state are stored in one instance?
12. How do environment variables change per environment?
13. What is blue-green deployment?
14. What is rolling deployment?
15. How would you configure observability in production?

### Microservices and Distributed Systems

1. What is a monolith versus a microservice?
2. What is API gateway responsibility?
3. What is a circuit breaker?
4. What is retry with backoff?
5. What is idempotency, and why does it matter?
6. What is eventual consistency?
7. What is an outbox pattern?
8. What is a saga pattern?
9. How would you communicate between services reliably?
10. What is a message broker, and what problem does it solve?
11. How would click analytics be decoupled from redirects?
12. What is backpressure?
13. What is distributed tracing?
14. What are correlation IDs?
15. What tradeoffs exist between consistency, availability, and partition tolerance?

### Security

1. How do you prevent open redirect abuse?
2. How do you validate HTTP and HTTPS URLs?
3. What is SSRF, and is it relevant to URL creation?
4. How do you prevent abuse by rate limiting?
5. Should IP addresses be stored directly for analytics?
6. How should IP addresses be hashed and protected?
7. What headers should be considered untrusted?
8. How does CORS differ from CSRF protection?
9. What is SQL injection, and how does JPA help prevent it?
10. What is the OWASP Top 10?
11. How should API secrets be stored?
12. How would you prevent enumeration of short codes?
13. How would you implement authentication for analytics endpoints?
14. What is a security header?
15. How would you log security incidents without leaking personal data?

### Testing

1. What is the difference between unit, integration, and end-to-end tests?
2. What is `@SpringBootTest`?
3. What is `@WebMvcTest`?
4. What is `@DataJpaTest`?
5. What is MockMvc used for?
6. How should a repository be tested?
7. What is Testcontainers, and why use it?
8. How do you test asynchronous behavior?
9. What is a mock, stub, and spy?
10. What is the difference between coverage and meaningful coverage?
11. How would you test Redis behavior?
12. How do you test an expired URL?
13. How do you test an invalid URL request?
14. How would you test migration compatibility?
15. What belongs in a CI pipeline?

## URL Shortener System Design Scenarios

### Short-Code Generation

1. How would you generate short codes in Base62?
2. Why might a random code be preferable to a sequential code?
3. How do you guarantee uniqueness?
4. How would collision handling work?
5. What should happen at sequence rollover?
6. How long should a short code be?
7. How does code length affect the maximum number of URLs?
8. Would you generate codes in the database or application?
9. How would you reserve codes before saving an URL record?
10. How would you prevent user-specified codes from colliding?

### Scale and Performance

1. Estimate traffic for 100 million URLs created per month.
2. Estimate storage growth for URLs and click events.
3. How would you partition click events?
4. Where would Redis help most?
5. How would PostgreSQL handle highly concurrent redirects?
6. How would you size connection pools for API replicas?
7. How would you separate read and write traffic?
8. How would you use a CDN for redirects?
9. What is more important for redirect latency: cache or database tuning?
10. How would you load-test the system?

### Reliability

1. Redis becomes unavailable. How should redirects behave?
2. PostgreSQL becomes unavailable. What response should the API return?
3. How would you ensure analytics clicks are not lost?
4. Would you use Kafka or a database queue for analytics?
5. How would you retry an analytics job safely?
6. How would you detect stuck async tasks?
7. How would you recover after a partial Flyway migration?
8. How would you restore a PostgreSQL database after corruption?
9. How would you handle duplicate click events after retries?
10. How would you perform an application rollback?

### Product and Business Rules

1. Should URLs expire automatically?
2. How should custom aliases be priced or limited?
3. How should private links work?
4. Should one original URL have many short codes or only one?
5. How would expired links be reported to users?
6. How do you track geolocation without storing sensitive personal data?
7. How long should analytics be retained?
8. How do you handle deleted or revoked URLs?
9. How do you prevent malware and phishing destinations?
10. How do you handle abuse reports?

### Production Incident Scenarios

1. A short-code endpoint returns 500 errors. How would you debug it?
2. Flyway says the database version is ahead of available migrations. What do you do?
3. A migration worked locally but fails in PostgreSQL production. What are the likely causes?
4. Redis hit rate suddenly drops. How do you investigate?
5. Redirect latency increases from 20 ms to 2 seconds. What do you check?
6. PostgreSQL connection usage remains at 100%. How do you respond?
7. The API is creating duplicate short URLs under concurrent requests. How do you fix uniqueness?
8. Click analytics are missing for some hours. How do you trace it?
9. An external URL starts returning a redirect loop. How should the shortener respond?
10. Logs contain the user's original URL and IP address. How do you remediate?

### Architecture Discussion Questions

1. Would you keep URL resolution and analytics in the same service?
2. When should this project become a microservice system?
3. Which operations require strong consistency?
4. Which operations can be eventually consistent?
5. What data should be cached, and for how long?
6. How would you add an API gateway and authentication?
7. How would you support regional deployments?
8. How would you route writes to the nearest region?
9. How would you replicate PostgreSQL data?
10. How would you design for disaster recovery?

## Repository Guidance

- Add secrets through environment variables or a secrets manager, not source control.
- Add or update migration scripts instead of changing applied Flyway migrations.
- Do not use `ddl-auto: update` or `create-drop` for production PostgreSQL.
- Hash or otherwise protect personally identifiable data in analytics.
- Keep API, cache, database, and migration behavior covered by tests.
