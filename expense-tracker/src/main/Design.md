🚀 **Building a Multi-User Expense & Split Tracker (Mini Splitwise) | Java 17 + Spring Boot**

I recently worked on a Multi-User Expense & Split Tracker inspired by Splitwise. The goal was to build more than basic CRUD APIs: I wanted to understand how backend systems handle authentication, relational data, financial calculations, authorization, transactions, and data consistency.

Here are some of the important engineering concepts I implemented and learned while building it.

### 1. Relational Database Design & Data Integrity

I designed a normalized PostgreSQL schema with 7 tables:

- `users` – stores user information.
- `refresh_tokens` – stores hashed refresh tokens and their lifecycle.
- `groups` – represents expense-sharing groups.
- `group_members` – maps users to groups.
- `expenses` – stores expense details and the payer.
- `expense_splits` – stores each participant's share.
- `settlements` – records repayments between users.

**Why separate `group_members`?**

A user can belong to multiple groups, and a group can contain multiple users. This is a many-to-many relationship.

I used a composite primary key `(group_id, user_id)` to prevent duplicate membership.

I also used database constraints such as:
- Foreign keys to maintain referential integrity.
- Unique constraints to prevent duplicate expense shares for the same user.
- Check constraints to reject invalid amounts.

The important learning: validation in Java is useful, but database constraints provide another layer of protection against invalid data.

### 2. Exact Financial Calculations – BigDecimal & NUMERIC

For financial calculations, I used Java `BigDecimal` and PostgreSQL `NUMERIC(12,2)` instead of `double` or `float`.

Why?

Binary floating-point calculations can introduce precision errors. For example:

`0.1 + 0.2` can produce `0.30000000000000004`.

For money, even a small precision error can cause balance inconsistencies.

I also learned an important distinction:

- `BigDecimal.equals()` compares both value and scale.
- `BigDecimal.compareTo()` compares numerical value.

For example, `10.0` and `10.00` are numerically equal, but `equals()` returns false.

### 3. Implementing Three Expense-Splitting Strategies

I implemented three ways to divide an expense:

**EQUAL SPLIT**

The expense is divided equally among participants.

Example: ₹100 among 3 people.

- Person A: ₹33.34
- Person B: ₹33.33
- Person C: ₹33.33

Why not simply divide and round?

Because rounding each share independently can make the total differ from the original expense.

I converted the amount into integer cents, divided it, and distributed the remaining cents deterministically.

**EXACT SPLIT**

The user provides each participant's exact share.

Example:
- Person A: ₹500
- Person B: ₹300
- Person C: ₹200

The application validates that the sum of all shares equals the original expense.

**PERCENTAGE SPLIT**

Each participant is assigned a percentage.

Example:
- Person A: 50%
- Person B: 30%
- Person C: 20%

I validate that the percentages total 100%. I calculate the first participants' shares using `RoundingMode.HALF_UP` and assign the remaining amount to the last participant.

This ensures:

`SUM(individual shares) = Total expense`

### 4. Authentication – Spring Security & JWT

I implemented stateless authentication using Spring Security and JWT.

The login flow:

1. The user submits email and password.
2. Spring Security's `AuthenticationManager` delegates authentication to the configured authentication provider.
3. The `UserDetailsService` loads the user.
4. `BCryptPasswordEncoder` verifies the submitted password against the stored password hash.
5. On successful authentication, the application generates an access token and refresh token.

**Access token:**
- Signed using HMAC-SHA256.
- Short-lived.
- Contains user identity claims.
- Validated by a JWT authentication filter on subsequent requests.

**Refresh token:**
- Long-lived opaque random token.
- Its hash is stored in PostgreSQL.
- Can be revoked and rotated when a new access token is requested.

Why use both?

Access tokens allow API authentication without querying the database just to validate the JWT on every request. Refresh tokens provide a way to renew access and manage token revocation.

An important distinction I learned: JWT is signed, not encrypted. Its payload should never contain passwords or secrets.

### 5. Group-Level Authorization & IDOR Prevention

Authentication answers:

**Who are you?**

Authorization answers:

**Are you allowed to access this resource?**

For example, a logged-in user should not be able to access another group's expenses just by changing the `groupId` in the API request.

I implemented group membership validation in the service layer.

Before allowing operations on a group, the application verifies that the authenticated user is a member of that group.

I use the authenticated principal rather than trusting a user ID supplied in the request body.

This helps prevent IDOR (Insecure Direct Object Reference) vulnerabilities.

### 6. Transaction Management – @Transactional

Consider creating an expense.

The application needs to:
1. Save the expense.
2. Save the individual participant shares.
3. Ensure the share total matches the expense amount.

What happens if the expense is saved successfully but saving the splits fails?

We could end up with incomplete data.

I used `@Transactional` so that the related database operations execute as one transaction.

- If everything succeeds, the transaction commits.
- If a qualifying failure occurs, the transaction rolls back.

This helps maintain consistency between expenses and their splits.

### 7. Debt Simplification – PriorityQueue

One of the interesting backend problems was calculating simplified settlements.

Instead of asking every person to repay every other person individually, the application calculates each person's net balance.

`Net Balance = Amount Paid - Total Share`

- Positive balance: the person should receive money.
- Negative balance: the person owes money.

I used two `PriorityQueue` max-heaps:

- One for people who should receive money (creditors).
- One for people who owe money (debtors).

The algorithm repeatedly matches the largest debtor with the largest creditor and settles the smaller outstanding amount.

This reduces unnecessary transactions while preserving everyone's net balance.

The implementation uses heap operations rather than repeatedly sorting the entire participant list. Its complexity is approximately O(N log N) for the bounded settlement-matching process, where N is the number of participants.

An important design distinction: a suggested simplified settlement is not the same as an actual repayment. Actual repayments are recorded separately in the `settlements` table.

### 8. Database Migrations – Flyway

I used Flyway to manage database schema changes through versioned SQL migration files.

For example:
- `V1__init.sql`
- `V2__add_group_role.sql`

I configured Hibernate with `ddl-auto: validate`.

Why?

Flyway manages schema changes, while Hibernate validates that the entity mappings match the existing database schema.

This avoids relying on Hibernate to automatically modify the production database structure.

### 9. API Error Handling – RFC 7807 ProblemDetail

Instead of returning inconsistent error responses, I used Spring's `ProblemDetail` support for structured API errors.

This helps return meaningful HTTP error responses for cases such as:
- Resource not found.
- Validation failure.
- Unauthorized access.
- Business rule violations.

It makes API errors more predictable for frontend clients and other consumers.

### 10. CSV Export & Security

I implemented CSV export functionality for expense data.

One security issue I considered was CSV formula injection.

If exported user-controlled data begins with characters such as `=`, `+`, `-`, or `@`, spreadsheet applications may interpret it as a formula.

I added escaping/sanitization to reduce this risk when exporting CSV files.

### 11. Testing

I worked with:

- **JUnit 5** – writing unit tests.
- **Mockito** – mocking dependencies and isolating business logic in unit tests.
- **MockMvc** – testing HTTP endpoints without starting a real HTTP server.
- **PostgreSQL integration tests** – validating database-related behavior against PostgreSQL.

The goal was to test not only successful scenarios but also validation failures, authorization checks, and edge cases.

### Technology Stack

- Java 17
- Spring Boot
- Spring Security
- JWT (HMAC-SHA256)
- Spring Data JPA / Hibernate
- PostgreSQL
- Flyway
- BigDecimal
- PriorityQueue
- JUnit 5
- Mockito
- MockMvc
- Docker

### Key Takeaway

This project helped me understand that backend development is not just about creating REST APIs.

It is also about:

- Maintaining data consistency.
- Handling financial precision.
- Designing relational schemas.
- Securing APIs.
- Preventing unauthorized resource access.
- Managing database transactions.
- Handling edge cases.
- Writing meaningful tests.

I'm continuing to improve this project and deepen my understanding of production-oriented backend engineering.

**GitHub:**  
https://github.com/yashaswinibl5-source/java-all-projects/tree/main/expense-tracker

#Java #SpringBoot #BackendDevelopment #SpringSecurity #PostgreSQL #SystemDesign #JWT #SoftwareEngineering #LearningInPublic
