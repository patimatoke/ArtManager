# ArtManager

Java desktop application for artists and clients.

## Stack
- Java 21
- JavaFX desktop client
- Spring Boot REST API
- PostgreSQL database
- Maven multi-module build

## Modules
- `server` — registration/login, order workflow, collaboration and file API.
- `desktop` — JavaFX Windows client.

## Requirements
- JDK 21
- Maven 3.9+
- PostgreSQL 16+

## Run locally
Create a PostgreSQL database named `artmanager`, then from repository root:

```bash
mvn -pl server spring-boot:run
```

In another terminal:
```bash
mvn -pl desktop javafx:run
```

The desktop API URL defaults to `http://localhost:8080`; override with
`-Dartmanager.api=https://your-api.example`.

## Environment variables
- `DB_URL`, `DB_USER`, `DB_PASSWORD` — PostgreSQL connection.
- `JWT_SECRET` — private random secret, at least 32 bytes.
- `APP_ALLOWED_ORIGIN` — allowed browser origin.
- `ARTIST_REGISTRATION_CODE` — invitation code for artist accounts.
- `ARTMANAGER_UPLOAD_DIR` — private directory for uploaded references.

Never use the development JWT secret or default database password in production.
Use HTTPS and a managed PostgreSQL database when deploying publicly.

## Authentication
- `POST /api/auth/register` — register a client. Artist registration additionally requires the server-side `ARTIST_REGISTRATION_CODE`.
- `POST /api/auth/login` — sign in.
- `GET /api/users/me` — current account.

Protected API calls require:
```http
Authorization: Bearer <token>
```

Passwords are stored as BCrypt hashes. The API is stateless; the desktop client currently
keeps its access token in memory and signs out when the app closes.

## Orders
- `POST /api/orders` — create an order (client only).
- `GET /api/orders` — client sees their orders; artist sees the queue.
- `GET /api/orders/{id}` — order details (artist or owner).
- `PATCH /api/orders/{id}/status` — artist changes status.

Example:
```json
{
  "title": "Portrait of my character",
  "orderType": "FULL_COLOR",
  "backgroundType": "DETAILED",
  "description": "Waist-up portrait, warm lighting, calm expression.",
  "characterDetails": "Long silver hair, blue eyes."
}
```

Order types: `SKETCH`, `LINEART`, `FULL_COLOR`, `FULL_ILLUSTRATION`.
Backgrounds: `NONE`, `DETAILED`.
Statuses: `NEW`, `ACCEPTED`, `IN_PROGRESS`, `WAITING_FOR_CLIENT`, `COMPLETED`, `CANCELLED`.

## Artist price list

- `GET /api/prices` — list active services (any signed-in user).
- `POST /api/prices` — create a service (artist only).
- `PUT /api/prices/{id}` — edit a service (artist only).
- `DELETE /api/prices/{id}` — deactivate a service without deleting past order prices (artist only).

A price item contains a title, order type, background type, price in RUB, and optional description.
When a client selects a matching item while creating an order, the server stores the selected
price and service title as a snapshot on that order. Later edits to the price list do not
change prices already attached to existing orders.

## Order conversation and revisions
- `GET /api/orders/{id}/messages` — read the order conversation.
- `POST /api/orders/{id}/messages` — add a comment or revision request.
- Message body: `{"type":"COMMENT","body":"Please clarify the pose."}`.
- Clients can submit `REVISION_REQUEST`; both participants can add `COMMENT`.
- `GET /api/orders/{id}/history` — view status change history.

## Artist gallery

- `GET /api/gallery` — view published artworks (signed-in users).
- `POST /api/gallery` — publish an artwork (artist only; multipart fields `file`, `title`, optional `description`).
- `GET /api/gallery/{id}/file` — view an artwork image (signed-in users).
- `DELETE /api/gallery/{id}` — remove your own artwork (artist only).
- Allowed formats: JPEG, PNG, WebP; maximum 10 MB per image.

The desktop app has a Gallery section for both roles. Artists can publish and remove their own works; clients can browse and open published images.

## Reference images
- `POST /api/orders/{id}/references` — multipart upload, field name `file`.
- `GET /api/orders/{id}/references` — list attached images.
- `GET /api/orders/{id}/references/{referenceId}/file` — download/view an image.
- Allowed formats: JPEG, PNG, WebP; maximum 10 MB per image.
- Files are stored outside public web paths with random server filenames. Only the artist and order owner can access them.

## Current limitations / before public launch
This is an early working desktop MVP, not a finished public product. The JavaFX client supports
account access, order creation and queue, order discussion, revision requests, reference uploads
and previews, status history, artist-managed pricing, and a shared artist gallery. Android client, production hosting,
cloud object storage, database migrations, automated integration tests, rate limiting,
email verification, password reset, refresh tokens, encrypted persistent token storage,
malware/image-content scanning, and formal status-transition rules remain future work.
The local upload folder must be on persistent storage; local disk uploads are not suitable
for ephemeral hosting instances. For production, use private object storage and a managed
database, enforce HTTPS, configure secrets, and back up the database and uploaded files.


## Mobile-ready API connectivity

The REST API is shared by the Windows desktop client and future Android clients.
Native Android apps use the same HTTPS API base URL and send the same bearer token
in the `Authorization` header; browser CORS rules do not apply to native Android
network requests.

- `GET /api/health` — public lightweight connectivity check. It returns the service
  name, API version, status and server timestamp without exposing database or
  deployment secrets.
- Set `APP_ALLOWED_ORIGINS` to a comma-separated list of exact browser origins when
  using multiple web-based clients, for example
  `https://app.example.com,https://admin.example.com`. This setting is for browser
  clients; native Android apps do not need CORS permission.
- Configure the same deployed HTTPS API base URL in each client. Do not point an
  Android release build at `localhost`: on a phone, localhost means the phone itself.

Example health response:

```json
{
  "status": "UP",
  "service": "ArtManager API",
  "apiVersion": "1",
  "timestamp": "2026-12-02T00:00:00Z"
}
```


## Android app (Java)

The native Android client lives in `android/` and uses the same REST API and accounts
as the Windows desktop application. Open `android/` in Android Studio or build with
`gradle -p android assembleDebug`.

The emulator defaults to `http://10.0.2.2:8080`. On a physical phone, enter the
computer's LAN address while both devices share Wi-Fi, or enter the deployed HTTPS API
address. The server address is editable on the sign-in screen and saved on-device.
Debug builds allow local HTTP for development; release builds require HTTPS.

The first Android version includes login, registration (client or artist), API health
check, and profile loading via the existing `/api/auth/**` and `/api/users/me` endpoints.
The access token stays in memory and is cleared when the app process ends.
