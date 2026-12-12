# Expense & Split Tracker (Mini Splitwise)

A multi-user expense sharing backend built with **Java 17, Spring Boot 4, Spring Security (JWT + Refresh Tokens), PostgreSQL, Flyway, and Docker**.

---

## Architecture & Request Flow

```
Client
  │
  ▼
[JwtAuthFilter] ──(Stateless HMAC-SHA256 JWT check)──▶ SecurityContextHolder
  │
  ▼
[Spring Security Rules]
  ├── /api/v1/auth/**  ──▶ Public (register, login, refresh token rotation, logout)
  └── /api/v1/groups/** ─▶ Authenticated (membership-checked per group)
                              │
                              ▼
                  Service Layer (@Transactional)
                    ├── GroupService       (groups & members)
                    ├── ExpenseService     (EQUAL / EXACT / PERCENT splits + CSV export)
                    ├── BalanceService     (net balances + 2-heap debt simplification)
                    └── SettlementService  (record payments + history)
                              │
                              ▼
                  PostgreSQL 16 (Flyway migrations + NUMERIC(12,2))
```

---

## Key Engineering Decisions

1. **Exact Money Math (`BigDecimal` + `NUMERIC(12, 2)`):**
   - Avoids floating-point rounding drift (`0.1 + 0.2`).
   - Equal splits convert totals to integer cents and distribute any remainder penny-by-penny (e.g., `100.00 / 3 -> 33.34, 33.33, 33.33`), guaranteeing splits always sum to the exact expense amount.
2. **Stateless JWT + Stateful Refresh Token Rotation:**
   - Short-lived (15 min) stateless JWT access tokens avoid DB lookups per request.
   - DB-backed (7 day) refresh tokens support rotation and instant revocation on `/logout`.
3. **Greedy Debt Simplification (`O(N log N)`):**
   - Computes each member's net balance across expenses, splits, and settlements, then matches largest creditor and largest debtor using two max-heaps (`PriorityQueue`), settling any group in at most `N - 1` transfers.
4. **Safe CSV Export & RFC 7807 Errors:**
   - Escapes CSV quotes/commas and neutralizes Excel formula prefixes (`=`, `+`, `-`, `@`).
   - Uses `@RestControllerAdvice` returning `ProblemDetail` responses for validation, auth, and constraint errors.
5. **JPA Best Practices:**
   - `spring.jpa.open-in-view: false`, `ddl-auto: validate` backed by Flyway migrations, and `JOIN FETCH` queries to prevent N+1 issues.

---

## API Endpoints

| Method | Endpoint | Auth | Purpose |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/register` | Public | Register user & issue tokens |
| `POST` | `/api/v1/auth/login` | Public | Authenticate & issue tokens |
| `POST` | `/api/v1/auth/refresh` | Public | Rotate refresh token & issue new access token |
| `POST` | `/api/v1/auth/logout` | Public | Revoke refresh token |
| `GET` | `/api/v1/users/me` | Bearer | Inspect authenticated principal |
| `POST` | `/api/v1/groups` | Bearer | Create a group |
| `GET` | `/api/v1/groups` | Bearer | List your groups |
| `GET` | `/api/v1/groups/{groupId}` | Bearer | Get group details & members |
| `POST` | `/api/v1/groups/{groupId}/members` | Bearer | Add a user by email |
| `POST` | `/api/v1/groups/{groupId}/expenses` | Bearer | Add `EQUAL`, `EXACT`, or `PERCENT` expense |
| `GET` | `/api/v1/groups/{groupId}/expenses` | Bearer | List group expenses |
| `GET` | `/api/v1/groups/{groupId}/expenses/export` | Bearer | Download expenses as CSV |
| `GET` | `/api/v1/groups/{groupId}/balances` | Bearer | View net balances & simplified debts |
| `POST` | `/api/v1/groups/{groupId}/settlements` | Bearer | Record a settlement payment |
| `GET` | `/api/v1/groups/{groupId}/settlements` | Bearer | View settlement history |

---

## Quick Start

### Run locally (PostgreSQL in Docker + Gradle)
```powershell
docker compose up -d postgres
.\gradlew.bat bootRun
```

### Run full stack in Docker
```powershell
docker compose up --build -d
```

### Run tests (requires PostgreSQL running)
```powershell
.\gradlew.bat test
```
