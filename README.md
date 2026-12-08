# hostYourEvent

Spring Boot backend for booking venues for parties, marriages, and similar events — built **step by step**.

## Vision (later stages)

1. Users book a **venue** for a specific event with a **people / guest limit**.
2. The **venue owner** can **accept** (or manage) the booking.
3. After confirmation, the booker **invites guests** via **email** or **WhatsApp**.
4. Invites include a **QR code** with a **designed template**.
5. Venue owners can later **verify guest presence** when invitees arrive (QR check-in).

These features are **not implemented yet**. We ship one slice at a time.

---

## What exists today (auth foundation)

| Capability | Details |
|------------|---------|
| Local signup / login | Email + password (BCrypt) |
| Google signup / login | Client sends Google **ID token**; server verifies |
| JWT | `accessToken` (1h) + `refreshToken` (7d) |
| Roles | `USER` (default on signup), `HOST`, `ADMIN` |
| Profile | `GET /auth/me` with Bearer access token |

`HOST` / `ADMIN` exist as roles but are **not** self-assignable at signup.

### API

**`POST /auth/signup`** → `201`

```json
{ "email": "you@example.com", "password": "secret123", "fullName": "Optional" }
```

Google:

```json
{ "provider": "GOOGLE", "idToken": "<google-id-token>" }
```

**`POST /auth/login`** → `200`

```json
{ "email": "you@example.com", "password": "secret123" }
```

or Google (`provider` + `idToken`).

Response:

```json
{
  "accessToken": "<jwt>",
  "refreshToken": "<jwt>"
}
```

**`GET /auth/me`** → `200`  
Header: `Authorization: Bearer <accessToken>`

```json
{
  "id": 1,
  "email": "you@example.com",
  "fullName": "Optional",
  "role": "USER"
}
```

| Status | When |
|--------|------|
| `400` | Validation errors |
| `401` | Bad credentials, invalid Google token, missing/invalid access JWT |
| `409` | Email already registered |

**Notes**

- Use the **access** token for protected routes. Refresh tokens are issued but there is **no** `/auth/refresh` endpoint yet.
- Claims on both JWTs: `sub` (user id), `email`, `role`, `token_type` (`access` \| `refresh`).

---

## Stack

- Java 17, Spring Boot 4.x
- Spring Web MVC, Spring Security, Spring Data JPA
- MySQL
- JWT (JJWT), Google ID token verification

### Package layout

```
com.hostyourevent
├── controller      # AuthController
├── service         # AuthService, JwtService
├── repository      # UserRepository
├── entity          # User, Role, AuthProvider
├── config          # SecurityConfig, JWT filter, UserPrincipal
├── dtos
├── exceptions
└── utils           # GoogleTokenVerifier
```

---

## Run locally

### Prerequisites

- JDK 17+
- MySQL with a database (default name: `hostyourevent`)
- Schema compatible with the `users` entity (`spring.jpa.hibernate.ddl-auto=validate`)

### Config

Set via env or override in `src/main/resources/application.properties`:

| Variable | Purpose |
|----------|---------|
| `SPRING_DATASOURCE_URL` | JDBC URL (default `jdbc:mysql://localhost:3306/hostyourevent`) |
| `SPRING_DATASOURCE_USERNAME` | DB user |
| `SPRING_DATASOURCE_PASSWORD` | DB password |
| `APP_JWT_SECRET` | JWT signing secret (override the local placeholder before real use) |
| `APP_GOOGLE_CLIENT_ID` | Google OAuth client ID for ID-token verification |

### Commands

```bash
./mvnw spring-boot:run
./mvnw test
```

---

## Roadmap (high level)

- [x] Auth foundation (signup / login / JWT / roles / `/auth/me`)
- [ ] Venues & availability
- [ ] Bookings with guest limits + owner accept/reject
- [ ] Guest invites (email / WhatsApp) + QR + templates
- [ ] On-site QR verification

---

## Docs

Architecture diagrams and delivery tasks live in the project Notion hub (see `.cursor/notion-hub.json`).
