# Auth & Product Service

Spring Boot REST API plus an Express.js frontend implementing the **Backend Developer Task & Machine Test**:

- JWT authentication with **in-memory users** (BCrypt-hashed passwords)
- Sign-up validation, **country restriction** (Syria, Afghanistan, Iran, …) and **OTP verification**
- Role management: only **Administrator** can reach `/api/settings`
- Logout that **revokes** the JWT (it stops working immediately)
- **Product CRUD** (embedded H2 by default, PostgreSQL optional) with pagination, sorting and filtering
- Swagger / OpenAPI docs, global error handling, input validation, tests, Postman collection

## Stack

Java 17+ · Spring Boot 3.5 · Spring Security · Spring Data JPA · H2 (default) / PostgreSQL · jjwt 0.12 · springdoc-openapi · JUnit 5 / MockMvc

## Quick start

### Backend (Eclipse, nothing else to install)

Prerequisite: JDK 17+ and internet access (Maven downloads dependencies; the sign-up country check calls a geolocation service).

1. **File > Import > Maven > Existing Maven Projects**, pick this folder.
2. Right-click the project, **Maven > Update Project** (tick *Force Update*) and wait for dependencies to download.
3. Right-click `AuthProductServiceApplication.java > Run As > Java Application`.

The API starts on <http://localhost:8080> using an embedded **H2** database stored in `./data` (products survive restarts).
Swagger UI: <http://localhost:8080/swagger-ui.html>. The sign-up OTP is printed in the Eclipse Console.

Command line instead: `mvn spring-boot:run`. Run the tests with `mvn verify`.

### Using PostgreSQL instead

```bash
docker compose up -d                      # or use any local PostgreSQL with a database named productdb
mvn spring-boot:run -Dspring-boot.run.profiles=postgres
```

In Eclipse: Run Configurations > Arguments > Program arguments: `--spring.profiles.active=postgres`.
Connection settings: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (defaults in `application-postgres.yml`).

### Frontend (Express.js)

Prerequisite: Node.js 18+. Start the backend first.

```bash
cd frontend
npm install
npm start                    # http://localhost:3000
```

The Express server serves the UI and proxies `/api/*` to the backend (`BACKEND_URL`, default `http://localhost:8080`), so there are no CORS issues.
Screens: sign up, OTP verification, sign in, dashboard, settings (administrators only), product list with search/sort/pagination, add/edit/delete, sign out.
`npm test` runs the Express server tests.

## Try it (curl)

```bash
# 1. Sign up. The OTP is printed in the application console: "[DEV ONLY] OTP for user ...: 123456"
curl -s -X POST localhost:8080/api/auth/signup -H 'Content-Type: application/json' -d '{
  "username":"john_smith","email":"john_smith@example.com","password":"Passw0rd!","userType":"Standard User"}'

# 2. Verify the OTP
curl -s -X POST localhost:8080/api/auth/verify-otp -H 'Content-Type: application/json' \
  -d '{"username":"john_smith","otp":"123456"}'

# 3. Log in -> returns {"token": "..."}
TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"john_smith","password":"Passw0rd!"}' | python3 -c 'import sys,json;print(json.load(sys.stdin)["token"])')

# 4. Dashboard -> {"message":"Welcome john_smith"}
curl -s localhost:8080/api/dashboard -H "Authorization: Bearer $TOKEN"

# 5. Products
curl -s -X POST localhost:8080/api/products -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"name":"Keyboard","price":89.99,"quantity":25,"category":"Accessories"}'
curl -s "localhost:8080/api/products?sortBy=price&direction=desc&size=5" -H "Authorization: Bearer $TOKEN"

# 6. Logout -> {"message":"john_smith Logged Out"}; the token is then rejected with 401
curl -s -X POST localhost:8080/api/auth/logout -H "Authorization: Bearer $TOKEN"
```

A ready-made Postman collection is in [`postman/`](postman/auth-product-service.postman_collection.json)
(import it, run requests in order; the Login request stores the JWT automatically).

## Endpoints

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/api/auth/signup` | public | Register (validation + country check + OTP issued) |
| POST | `/api/auth/verify-otp` | public | Activate the account with the 6-digit OTP |
| POST | `/api/auth/resend-otp` | public | Issue a new OTP |
| POST | `/api/auth/login` | public | Returns a JWT; failure → `401 "Login Failed"` |
| GET | `/api/error` | public | Error endpoint → `"Login Failed"` |
| GET | `/api/dashboard` | any user | `"Welcome <Username>"` |
| GET | `/api/settings` | **Administrator** | `403` for Standard Users |
| POST | `/api/auth/logout` | any user | `"<Username> Logged Out"`; revokes the token |
| POST | `/api/products` | any user | Create |
| GET | `/api/products` | any user | List: `page`, `size`, `sortBy`, `direction`, `name`, `category`, `minPrice`, `maxPrice` |
| GET | `/api/products/{id}` | any user | Read |
| PUT | `/api/products/{id}` | any user | Update |
| DELETE | `/api/products/{id}` | any user | Delete (`204`) |

## Validation rules (sign-up)

| Field | Rule |
|---|---|
| `username` | 8–50 characters |
| `email` | valid email that contains both `@` and `_` |
| `password` | 8–12 characters with ≥1 uppercase, ≥1 lowercase, ≥1 digit, ≥1 special character |
| `userType` | exactly `Standard User` or `Administrator` |

Errors share one shape: `{ timestamp, status, error, message, path, fieldErrors? }`.

## Design notes & assumptions

- **Users are in memory** (per the problem statement); products are in the database (H2 by default, PostgreSQL via the `postgres` profile). Restarting the app clears users, and JWTs issued before the restart stop working.
- **Passwords**: BCrypt via `BCryptPasswordEncoder`. Never stored or logged in plain text.
- **JWT**: HS256, claims `iss`, `sub`, `role`, `jti`, `iat`, `exp` (default 30 min, `JWT_EXPIRATION_MINUTES`). Signature, issuer and expiry are checked on every request.
- **Logout**: the token's `jti` goes on a blacklist until it would have expired anyway (expired entries are purged every minute), so a logged-out token gets `401` everywhere.
- **"Login Failed on the Error endpoint"**: a failed login returns `401` with `message: "Login Failed"` and `errorUrl: "/api/error"`; `GET /api/error` serves the same message. The response is identical for unknown user and wrong password (no username enumeration).
- **Country restriction**: the caller's IP is resolved to a country through ipapi.co (`app.geo.*`), and codes in `GEO_BLOCKED_COUNTRIES` (default `SY,AF,IR,KP,CU`) are rejected with `403` **before** any account is created.
  - From `localhost`/private IPs the provider is asked to geolocate this machine's public IP, so local development works.
  - If the provider is unreachable the sign-up is rejected with `503` (**fail closed**). Set `GEO_FAIL_OPEN=true` to allow it instead, or `GEO_ENABLED=false` to disable the check.
  - `X-Forwarded-For` is ignored unless `GEO_TRUST_FORWARD_HEADERS=true` (only behind a trusted proxy), because clients can forge it.
- **OTP**: 6 digits, `SecureRandom`, stored BCrypt-hashed, expires after 5 min, max 5 wrong attempts. With no mail/SMS provider in the project, `LoggingOtpSender` writes it to the **console (development only)**; implement `OtpSender` for real delivery. Set `OTP_REQUIRED=false` to activate accounts immediately after sign-up.
- **Injection safety**: all DB access is via JPA Criteria/Spring Data (parameterized), `LIKE` wildcards in the name filter are escaped, sort fields are whitelisted, page size is capped at 100.
- **Schema**: `spring.jpa.hibernate.ddl-auto=update` creates the `products` table automatically for convenience; use Flyway/Liquibase for production.

## Configuration

All values have local-dev defaults in `application.yml`; override with environment variables:

| Variable | Default |
|---|---|
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | embedded H2 in `./data` / `sa` / empty (PostgreSQL defaults apply with the `postgres` profile) |
| `JWT_SECRET` | dev-only value, **must be ≥ 32 bytes; change it outside local dev** |
| `JWT_EXPIRATION_MINUTES` | `30` |
| `GEO_ENABLED`, `GEO_BLOCKED_COUNTRIES`, `GEO_FAIL_OPEN`, `GEO_TRUST_FORWARD_HEADERS`, `GEO_LOOKUP_URL`, `GEO_SELF_LOOKUP_URL`, `GEO_TIMEOUT_MS` | see `application.yml` |
| `OTP_TTL_MINUTES`, `OTP_MAX_ATTEMPTS`, `OTP_REQUIRED` | `5`, `5`, `true` |
| `PORT` | `8080` |

## Project layout

```
src/main/java/com/example/authsystem
├── config/      AppProperties, OpenApiConfig, PasswordConfig
├── security/    SecurityConfig, JwtService, JwtAuthenticationFilter, TokenBlacklist, RestErrorWriter
├── store/       InMemoryUserStore
├── model/       UserAccount, UserType
├── service/     AuthService, OtpService, OtpSender (+ LoggingOtpSender)
├── geo/         GeoLocationService, HttpGeoLocationService, GeoRestrictionService
├── web/         AuthController, DashboardController, ErrorMessageController, ClientIpResolver
├── product/     Product, ProductRepository, ProductService, ProductController, DTOs, specifications
├── dto/         auth DTOs and ApiError
└── exception/   ApiException, LoginFailedException, GlobalExceptionHandler
src/test/java    JwtServiceTest, SignupRequestValidationTest, ApiIntegrationTest (full API flow)
frontend/        Express.js server + single-page UI (public/)
postman/         Postman collection
```
