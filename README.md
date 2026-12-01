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
