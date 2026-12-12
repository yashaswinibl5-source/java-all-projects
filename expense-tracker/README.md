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

---

## How to Explain This Project in an Interview (60-Second Pitch)

> *"I built a multi-user expense sharing backend (mini Splitwise) in Java 17, Spring Boot, PostgreSQL, and Flyway. Users authenticate using stateless HMAC-SHA256 JWT access tokens paired with DB-backed refresh-token rotation for secure logout. Inside groups, users can split expenses equally, by exact amounts, or by percentages using `BigDecimal` with cent-level remainder distribution so zero pennies are ever lost. For settling up, I compute each member's net balance across expenses, splits, and settlements, then run an $O(N \log N)$ greedy debt-simplification algorithm with two max-heaps to minimize the number of transfers. The project also includes group-level authorization, CSV export with formula-injection protection, RFC 7807 error handling, and unit plus end-to-end integration tests."*

---

## Database Schema Overview (`V1__init.sql`)

| Table | Purpose | Key Constraints / Notes |
| :--- | :--- | :--- |
| `users` | Registered user accounts | `email` is `UNIQUE`; stores BCrypt `password_hash` |
| `refresh_tokens` | Stateful 7-day refresh tokens | `token` is `UNIQUE`; `revoked` flag for rotation & logout |
| `groups` | Expense groups | References `users(id)` via `created_by` |
| `group_members` | Group membership join table | Composite PK `(group_id, user_id)` prevents duplicates |
| `expenses` | Group expense records | `amount NUMERIC(12, 2) CHECK (amount > 0)` |
| `expense_splits` | Per-user share of an expense | `UNIQUE (expense_id, user_id)`, `share_amount >= 0` |
| `settlements` | Recorded debt payments | `CHECK (payer_id <> payee_id)`, `amount > 0` |

---

## Interview Q&A (Technical & Design)

### 1. Why use `BigDecimal` + `NUMERIC(12, 2)` instead of `double` or `float`?
Floating-point types (`double`/`float`) use binary approximations (`0.1 + 0.2 == 0.30000000000000004`), which causes balances to drift and fail equality checks. `BigDecimal` in Java and `NUMERIC(12, 2)` in PostgreSQL store exact base-10 decimals.
- **Java pitfall:** Always compare `BigDecimal` values using `.compareTo(...) == 0` instead of `.equals()`, because `new BigDecimal("10.0").equals(new BigDecimal("10.00"))` returns `false` due to differing scale.

### 2. How do you split an amount like `100.00` equally among 3 people without losing 1 cent?
In `ExpenseService`, `EQUAL` splits convert the `BigDecimal` total into integer cents (`100.00 -> 10000` cents), divide by `n` (`10000 / 3 = 3333`), and take the remainder (`10000 % 3 = 1`). The first `remainder` participants receive `+1` extra cent (`33.34, 33.33, 33.33`), guaranteeing the split sum always equals the exact total. For `PERCENT` splits, the last participant receives `totalAmount - allocatedSoFar`.

### 3. Why use BOTH a JWT Access Token and a DB Refresh Token?
- **Access Token (15 min, stateless JWT):** Verified via HMAC-SHA256 signature without hitting PostgreSQL on every API request. Short lifetime limits exposure if stolen.
- **Refresh Token (7 days, stored in `refresh_tokens`):** Allows seamless re-authentication without re-entering credentials, and because it lives in PostgreSQL, we can **rotate** it on `/refresh` (revoking the old token) and **revoke** it immediately on `/logout`.

### 4. What is inside a JWT, and is it encrypted?
A JWT has three Base64Url-encoded parts: `Header.Payload.Signature`.
- **Important:** Header and Payload are **Base64-encoded, NOT encrypted**—anyone with the token can read claims like `sub` and `userId`. Security comes from the **Signature** (`HMAC_SHA256(header + "." + payload, JWT_SECRET)`): if a user alters `userId` in the payload, signature verification fails in `JwtService` and `JwtAuthFilter` rejects the token (`401`). We never put passwords or sensitive secrets inside JWT claims.

### 5. Explain your Debt Simplification algorithm and its complexity.
In `BalanceService`:
1. Compute every member's **net balance**: `+amount` when they pay an expense, `-shareAmount` for each split they owe, and `+amount` / `-amount` for settlements (`payer` / `payee`). Because every expense's splits sum to its amount, all net balances always sum to `0.00`.
2. Push positive nets into a **Creditors Max-Heap** (`PriorityQueue`) and negative nets (as positive values) into a **Debtors Max-Heap**.
3. Repeatedly pop the largest creditor and largest debtor, settle `min(creditor, debtor)`, and push any non-zero remainder back into its heap.
- **Complexity:** $O(E + S + N \log N)$ where $E$ = expenses, $S$ = splits, $N$ = group members. Produces at most $N - 1$ transfers.
- **Trade-off:** Finding the strict mathematical minimum when independent subgroups happen to sum to zero is NP-complete (Subset-Sum); the greedy dual-heap approach is fast, deterministic, and standard in practice.

### 6. Why set `spring.jpa.open-in-view: false` and `ddl-auto: validate`?
- **`open-in-view: false`:** Prevents Hibernate from holding a scarce HikariCP database connection open during controller serialization / HTTP I/O, and catches accidental lazy-loading outside `@Transactional` services during development.
- **`ddl-auto: validate` + Flyway:** Keeps schema evolution explicit and version-controlled in SQL migrations (`V1__init.sql`), while Hibernate verifies at startup that JPA entities match the real tables.

### 7. How did you avoid N+1 query issues in JPA?
Repositories (`GroupMemberRepository`, `ExpenseRepository`, `ExpenseSplitRepository`, `SettlementRepository`) use `JOIN FETCH` queries to load parent/child associations in single queries, and `ExpenseService.getGroupExpenses` loads expenses and splits in 2 queries total rather than querying splits per expense in a loop.

### 8. Why does CSV export prefix values starting with `=`, `+`, `-`, `@`?
To prevent **CSV / Excel Formula Injection**: if an expense description is `=CMD|' /C calc'!A0`, opening the exported `.csv` in Excel could execute it as a formula. Prefixing dangerous leading characters with `'` neutralizes formula evaluation while properly escaping quotes.

---

## Scenario-Based Interview Questions

### Scenario 1: A user double-clicks "Settle ₹50.00" and two identical `POST /settlements` requests arrive at the exact same millisecond. How do you prevent settling twice?
- **Current behavior:** Both requests pass validation and insert two `₹50.00` rows, flipping the balance by `₹50.00` in the opposite direction.
- **Production fix:** Require an **`Idempotency-Key` header** (a client-generated UUID per checkout/settle action) stored in an `idempotency_keys` table (or Redis) with a `UNIQUE` constraint—if the same key arrives twice, return the first saved response instead of inserting a second settlement. Additionally, if enforcing *"cannot over-settle net debt"*, acquire a pessimistic lock (`SELECT ... FOR UPDATE` on the group row) inside `@Transactional` so balance check + insert execute serially.

### Scenario 2: User A gets User B's JWT or guesses `GET /api/v1/groups/99/balances` (IDOR attack). How does your app stop them?
1. User identity is **never** trusted from JSON bodies or URL parameters—`JwtAuthFilter` populates `UserPrincipal` exclusively from the cryptographically verified JWT.
2. Every group, expense, balance, and settlement endpoint calls `groupService.ensureMember(groupId, principal.id())`, throwing `403 Forbidden` if the authenticated user is not in `group_members` for that `groupId`.

### Scenario 3: An attacker steals a user's `accessToken` via XSS on a frontend. What happens and how do you mitigate it?
- Because JWT access tokens are stateless, the server cannot invalidate an already-issued JWT before its `exp` timestamp without adding a DB/Redis blacklist.
- **Mitigations built here:** Short **15-minute** expiry limits the blast radius, and revoking the user's **refresh token** in `refresh_tokens` blocks minting new tokens. In production web apps, store tokens in **`HttpOnly; Secure; SameSite=Strict` cookies** instead of `localStorage` so JavaScript/XSS cannot read them, and enforce HTTPS everywhere.

### Scenario 4: A 4th friend joins a group *after* 10 expenses were already added. Will they accidentally owe money for past trips?
No. Each past expense only created `expense_splits` rows for the participants included at the time it was recorded. Because `BalanceService` sums `expenses` and `expense_splits` (and does not retroactively divide old expenses by current `group_members.size()`), the 4th member starts cleanly at `0.00`.

### Scenario 5: Two users try to register with the same email at the exact same millisecond. Both pass `existsByEmail(...)` before either commits. What happens?
PostgreSQL enforces `email VARCHAR(255) NOT NULL UNIQUE`. The second transaction fails with `DataIntegrityViolationException`, which `GlobalExceptionHandler` catches and converts into a clean RFC 7807 **`409 Conflict`** `ProblemDetail` response instead of an unhandled `500 Internal Server Error`.

### Scenario 6: A group grows to 50,000 expenses, making `GET /balances` slow because it scans every expense and split row. How would you scale it?
Maintain a **pre-aggregated `group_member_balances` table** (`(group_id, user_id, net_balance)`). Whenever `ExpenseService.addExpense` or `SettlementService.recordSettlement` runs, update the affected members' `net_balance` inside the **same `@Transactional` DB transaction** (using row-level locking ordered by `user_id` to prevent deadlocks). Then `GET /balances` becomes an $O(N)$ read on just the $N$ group members instead of scanning 50,000 historical rows, and can be cached in Redis with cache invalidation on new expenses/settlements.

### Scenario 7: You want to support deleting or editing an existing expense. What edge cases must you handle?
- Editing `amount` or `splitType` must atomically recalculate and replace `expense_splits` inside `@Transactional` (and update pre-aggregated balances if using Scenario 6).
- In financial/accounting systems, **immutable ledger entries** (soft-delete + compensating reversal entry) are often preferred over hard `UPDATE`/`DELETE` so settlement history and audit trails stay explainable.

