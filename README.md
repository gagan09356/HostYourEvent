# 🎉 hostYourEvent

<div align="center">

  <img src="https://readme-typing-svg.demolab.com?font=Fira+Code&weight=600&size=26&duration=3000&pause=1000&color=6366F1&center=true&vCenter=true&width=600&lines=Plan+Events.+Book+Venues.;Invite+Guests.+Create+Memories.;One+Platform+for+Every+Celebration!" alt="Typing SVG" />

  ### 🥳 Your Events, Your Venues, Your Memories.

  **A smart event and venue booking platform built with Spring Boot.**

  <br/>

  ![Java](https://img.shields.io/badge/Java-17-orange?style=for-the-badge&logo=openjdk)
  ![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.x-6DB33F?style=for-the-badge&logo=springboot)
  ![MySQL](https://img.shields.io/badge/MySQL-Database-4479A1?style=for-the-badge&logo=mysql)
  ![JWT](https://img.shields.io/badge/Security-JWT-black?style=for-the-badge&logo=jsonwebtokens)

  ![Status](https://img.shields.io/badge/Project-In%20Development-yellow?style=flat-square)
  ![Authentication](https://img.shields.io/badge/Auth-Implemented-success?style=flat-square)
  ![License](https://img.shields.io/badge/License-TBD-lightgrey?style=flat-square)

</div>

---

## 🌟 About the Project

**hostYourEvent** is a venue booking platform designed to simplify organizing parties, weddings, birthdays, corporate events, and other celebrations.

The goal is to connect people looking for venues with venue owners, making the entire event booking and guest management process seamless.

### 💡 The Vision

Imagine managing your entire event from one place:

1. 🏛️ **Discover & Book** — Find venues and book them based on availability and guest capacity.
2. 🤝 **Owner Approval** — Venue owners review, accept, or reject booking requests.
3. 💌 **Invite Guests** — Send invitations through Email or WhatsApp.
4. 🎨 **Beautiful Invitations** — Generate personalized invitations with QR codes.
5. 📲 **Smart Check-in** — Verify guest entry by scanning QR codes at the venue.

> 🚧 These are planned features. Development is incremental, with one feature delivered at a time.

---

## 🚀 Current Features

### 🔐 Authentication & Authorization

The authentication foundation is currently implemented.

| Feature | Description | Status |
|:---|:---|:---:|
| 📝 Local Signup | Email and password registration | ✅ |
| 🔑 Local Login | Secure login using BCrypt | ✅ |
| 🌐 Google Authentication | Google ID token verification | ✅ |
| 🎟️ JWT Authentication | Access token (1h) + Refresh token (7d) | ✅ |
| 👤 Role Management | USER, HOST, ADMIN | ✅ |
| 🪪 User Profile | Retrieve authenticated user via `/auth/me` | ✅ |
| 🔄 Token Refresh API | Refresh endpoint | 🔜 |

**Role-based access**

- `USER` — Default role assigned during signup.
- `HOST` — Venue owner role.
- `ADMIN` — Administrative role.

⚠️ `HOST` and `ADMIN` cannot be self-assigned during registration.

---

## 🔌 API Documentation

Base URL:

```text
http://localhost:8080
```

### 1️⃣ Register a User

`POST /auth/signup`

**Request:**

```json
{
  "email": "you@example.com",
  "password": "secret123",
  "fullName": "John Doe"
}
```

**Response:** `201 Created`

### 2️⃣ Google Signup / Login

Send the Google ID token obtained from the frontend.

```json
{
  "provider": "GOOGLE",
  "idToken": "<google-id-token>"
}
```

### 3️⃣ Login

`POST /auth/login`

**Local authentication:**

```json
{
  "email": "you@example.com",
  "password": "secret123"
}
```

**Google authentication:**

```json
{
  "provider": "GOOGLE",
  "idToken": "<google-id-token>"
}
```

**Response:** `200 OK`

```json
{
  "accessToken": "<jwt>",
  "refreshToken": "<jwt>"
}
```

### 4️⃣ Get Current User

`GET /auth/me`

**Headers:**

```http
Authorization: Bearer <accessToken>
```

**Response:** `200 OK`

```json
{
  "id": 1,
  "email": "you@example.com",
  "fullName": "John Doe",
  "role": "USER"
}
```

### 📊 HTTP Response Codes

| Status | Meaning |
|:---:|:---|
| `200` | Request successful |
| `201` | User created successfully |
| `400` | Validation errors |
| `401` | Invalid credentials or JWT |
| `409` | Email already registered |

### 🔎 JWT Token Information

| Property | Access Token | Refresh Token |
|:---|:---|:---|
| Expiration | 1 hour | 7 days |
| Purpose | API authentication | Future token renewal |
| `token_type` | `access` | `refresh` |

Both tokens contain:

- `sub` — User ID
- `email` — User email
- `role` — User role
- `token_type` — Token type

> ⚠️ Refresh tokens are currently issued but `/auth/refresh` has not been implemented. Use access tokens for protected endpoints.

---

## 🛠️ Technology Stack

| Technology | Purpose |
|:---|:---|
| ☕ Java 17 | Backend programming language |
| 🍃 Spring Boot 4.x | Application framework |
| 🌐 Spring Web MVC | REST API development |
| 🔐 Spring Security | Authentication & authorization |
| 🗄️ Spring Data JPA | Database persistence |
| 🐬 MySQL | Relational database |
| 🎟️ JJWT | JWT generation and validation |
| 🌍 Google Identity | Google ID token verification |
| 🧪 JUnit | Backend testing |

---

## 🏗️ Project Architecture

```text
com.hostyourevent
│
├── controller
│   └── AuthController
│
├── service
│   ├── AuthService
│   └── JwtService
│
├── repository
│   └── UserRepository
│
├── entity
│   ├── User
│   ├── Role
│   └── AuthProvider
│
├── config
│   ├── SecurityConfig
│   ├── JWT Filter
│   └── UserPrincipal
│
├── dtos
│
├── exceptions
│
└── utils
    └── GoogleTokenVerifier
```

### 🔄 Authentication Flow

```mermaid
flowchart TD
    A["👤 User"] --> B{"Choose Login Method"}
    B -->|Email & Password| C["🔐 Spring Security"]
    B -->|Google| D["🌐 Google ID Token"]
    D --> E["✅ Verify Google Token"]
    E --> C
    C --> F["🗄️ User Repository"]
    F --> G["🎟️ Generate JWT Tokens"]
    G --> H["🚀 Authenticated User"]
    H --> I["📄 GET /auth/me"]
```

---

## ⚙️ Getting Started

Follow these steps to run the backend locally.

### 📋 Prerequisites

Make sure you have:

- ☕ JDK 17+
- 🐬 MySQL installed and running
- 🧰 Git
- 🖥️ IntelliJ IDEA (recommended)

### 1️⃣ Clone the Repository

```bash
git clone <your-repository-url>
cd hostYourEvent
```

### 2️⃣ Create the Database

```sql
CREATE DATABASE hostyourevent;
```

Make sure your database schema is compatible with the `users` entity.

The application currently uses:

```properties
spring.jpa.hibernate.ddl-auto=validate
```

### 3️⃣ Configure Environment Variables

Configure the following environment variables:

| Variable | Description |
|:---|:---|
| `SPRING_DATASOURCE_URL` | MySQL JDBC connection URL |
| `SPRING_DATASOURCE_USERNAME` | Database username |
| `SPRING_DATASOURCE_PASSWORD` | Database password |
| `APP_JWT_SECRET` | JWT signing secret |
| `APP_GOOGLE_CLIENT_ID` | Google OAuth client ID |

Example:

```bash
export SPRING_DATASOURCE_URL="jdbc:mysql://localhost:3306/hostyourevent"
export SPRING_DATASOURCE_USERNAME="root"
export SPRING_DATASOURCE_PASSWORD="your_password"
export APP_JWT_SECRET="your_secret_key"
export APP_GOOGLE_CLIENT_ID="your_google_client_id"
```

🔒 **Security tip:** Never commit real passwords, JWT secrets, or Google credentials to GitHub.

### 4️⃣ Run the Application

Start Spring Boot:

```bash
./mvnw spring-boot:run
```

### 5️⃣ Run Tests

```bash
./mvnw test
```

🎉 Your backend is now ready!

---

## 🗺️ Development Roadmap

The project is being developed incrementally.

- [x] 🔐 Authentication foundation
- [x] 📝 Local signup and login
- [x] 🌐 Google authentication
- [x] 🎟️ JWT access and refresh token generation
- [x] 👤 User roles and profile API
- [ ] 🏛️ Venue management
- [ ] 📅 Venue availability management
- [ ] 📦 Booking management
- [ ] 🤝 Owner booking approval / rejection
- [ ] 💌 Email and WhatsApp invitations
- [ ] 🎨 QR-based invitation templates
- [ ] 📲 Guest QR check-in
- [ ] 📊 Event analytics and dashboard

---

## 📚 Project Documentation

Architecture diagrams, technical decisions, and delivery tasks are maintained in the project Notion hub.

📁 Configuration reference:

```text
.cursor/notion-hub.json
```

---

## 🤝 Contributing

Contributions, suggestions, and ideas are welcome!

1. Fork the repository.
2. Create a feature branch.
3. Implement your changes.
4. Add or update tests.
5. Submit a pull request.

---

<div align="center">

  ## ❤️ Built for Every Celebration

  **hostYourEvent — From booking a venue to welcoming your guests.**

  🎉 🥳 💍 🎂 🎊

  <sub>Building something special, one feature at a time.</sub>

</div>
