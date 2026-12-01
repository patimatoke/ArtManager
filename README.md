# ArtManager

Java desktop application for artists and clients.

## Stack
- Java 21
- JavaFX desktop client
- Spring Boot REST API
- PostgreSQL database
- Maven multi-module build

## Modules
- `server` — registration/login API and PostgreSQL persistence.
- `desktop` — JavaFX Windows client.

## Requirements
- JDK 21
- Maven 3.9+
- PostgreSQL 16+

## Database
Create a PostgreSQL database named `artmanager`. Configure:
- `DB_URL` (default: `jdbc:postgresql://localhost:5432/artmanager`)
- `DB_USER` (default: `postgres`)
- `DB_PASSWORD`
- `JWT_SECRET` (reserved for token authentication planned next)

## Run
From repository root:
```bash
mvn -pl server spring-boot:run
```
In another terminal:
```bash
mvn -pl desktop javafx:run
```
Desktop client API URL defaults to `http://localhost:8080`; override with
`-Dartmanager.api=https://your-api.example`.

## Current scope
Registration and credential verification endpoints are implemented. Passwords are
stored as BCrypt hashes. The desktop UI provides registration and login forms with
artist/client role selection.

This is an initial foundation, not a production-ready application. JWT/session
authentication, authorization, orders, pricing, gallery, reference uploads, email
verification, password reset, rate limiting, HTTPS and secure file storage remain
to be implemented. Do not expose the development configuration to the public internet.


## Authentication and API security

The backend issues a signed JWT after registration or login. Send it on protected requests:

```http
Authorization: Bearer <token>
```

- `POST /api/auth/register` — create a client or artist account (role defaults to `CLIENT`).
- `POST /api/auth/login` — sign in.
- `GET /api/users/me` — get the current account; requires a valid JWT.

For local development, the default JWT secret is provided in `application.properties`. Before deploying, set a private random `JWT_SECRET` (at least 32 bytes), `DB_URL`, `DB_USER`, `DB_PASSWORD`, and `APP_ALLOWED_ORIGIN` environment variables. Never use the development secret or default database password in production.

The API is stateless: it does not store login sessions on the server. The desktop client currently keeps its access token in memory; closing the app signs the user out. Persistent, encrypted token storage will be added before release.


## Commission orders API

All order endpoints require `Authorization: Bearer <token>`.

- `POST /api/orders` — a client creates an order.
- `GET /api/orders` — clients see only their own orders; the artist sees the full queue.
- `GET /api/orders/{id}` — view one order (the artist or its owner).
- `PATCH /api/orders/{id}/status` — the artist changes an order status.

Example request body for creating an order:

```json
{
  "title": "Portrait of my character",
  "orderType": "FULL_COLOR",
  "backgroundType": "DETAILED",
  "description": "Waist-up portrait, warm lighting, calm expression.",
  "characterDetails": "Long silver hair, blue eyes; outfit reference will be attached later."
}
```

Order types: `SKETCH`, `LINEART`, `FULL_COLOR`, `FULL_ILLUSTRATION`.
Backgrounds: `NONE`, `DETAILED`.
Statuses: `NEW`, `ACCEPTED`, `IN_PROGRESS`, `WAITING_FOR_CLIENT`, `COMPLETED`, `CANCELLED`.

Reference-image upload, price calculation, comments/revisions, and richer status-transition rules are the next order features; they are not implemented yet.
