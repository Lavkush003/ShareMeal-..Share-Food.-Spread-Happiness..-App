# ShareMeal Backend

Node.js/Express/MongoDB REST API for ShareMeal. Android remains the client; MongoDB is the authoritative shared data store. Do not claim production readiness until this API and the Android app have been tested together against a real deployment.

## Requirements

- Node.js 20+
- MongoDB 6+ replica set for transactions and parallel allocation safety
- npm 10+

## Run locally

```powershell
cd backend
npm install
copy .env.example .env
npm run dev
```

Set `MONGODB_URI` in `.env` to a local MongoDB replica set, for example `mongodb://127.0.0.1:27017/sharemeal?replicaSet=rs0`. Health check: `GET http://localhost:3000/health`.

All REST routes are mounted at both `/api` and `/api/v1`.

## Test

```powershell
npm test
npm run openapi:check
```

Tests use `mongodb-memory-server` as a replica set, so no external MongoDB instance is required for the HTTP test suite. `npm test` runs `node --test tests`.

## Environment

Copy `.env.example` to `.env` and set real values. Never commit `.env`.

Important variables:

- `PORT`: HTTP port, default `3000`.
- `MONGODB_URI`: MongoDB replica set connection string.
- `JWT_ACCESS_SECRET`, `JWT_REFRESH_SECRET`: long random secrets.
- `ACCESS_TOKEN_TTL`, `REFRESH_TOKEN_TTL`: token lifetimes.
- `CORS_ORIGINS`: comma-separated allowed origins.
- `RATE_LIMIT_WINDOW_MS`, `RATE_LIMIT_MAX`: request rate limit.
- `UPLOAD_DIR`, `MAX_UPLOAD_BYTES`: local upload settings.
- `STORAGE_PROVIDER`: `local` or `s3`.
- `ALLOW_LOCAL_STORAGE_IN_PRODUCTION`: must be `true` only for a deliberate local-production setup.
- `S3_BUCKET`, `S3_REGION`, `S3_ACCESS_KEY_ID`, `S3_SECRET_ACCESS_KEY`, `S3_ENDPOINT`, `S3_PUBLIC_BASE_URL`: S3 settings.
- `EMAIL_PROVIDER`: currently `none`; password reset returns `503 UNAVAILABLE` until an email provider is implemented.
- `FOOD_SAFETY_RULE_SOURCE`, `FOOD_SAFETY_META`, `FOOD_SAFETY_RULES_JSON`: external safety rule configuration. Default is `NONE_CONFIGURED`.
- `ADMIN_BOOTSTRAP_EMAIL`, `ADMIN_BOOTSTRAP_PASSWORD`, `ADMIN_BOOTSTRAP_NAME`: creates the first admin on startup. Existing non-admin users are never escalated.
- `TRUST_PROXY`: set to `1` behind one trusted reverse proxy.

## API summary

- Auth: register, login, refresh, logout, forgot/reset password, `GET /auth/me`.
- Donations: create, list own, get, update, delete, cancel, list requests.
- NGO: profile, verification submission/status, nearby published donations.
- Requests: create, list/get own, approve, reject, cancel; legacy create under donations.
- Pickup/distribution: schedule, confirm, collect, complete, distribution record; legacy create under requests.
- Complaints: create, list own, get; admin review/resolve/dismiss.
- Admin: NGO verification decisions, complaint queue, donation/report views, audit log.
- Uploads: authenticated image upload and public storage-key read.
- Config: `GET /config/food-safety`.
- Notifications: list, mark read, mark all read.

See `openapi.yaml` for the documented contract. Error shape is `{ "error": { "code": "string", "message": "string", "details": [] } }`. Mutating requests that support safe retries accept an `Idempotency-Key` header.

## Security notes

- Passwords are hashed with bcryptjs; refresh tokens are stored as SHA-256 hashes and rotated on use.
- `ADMIN` cannot be self-assigned through registration.
- Ownership and role checks are enforced server-side on every protected route.
- Helmet, CORS allowlisting, rate limiting, request validation, and centralized error handling are enabled.
- Uploads require authentication and validate image magic bytes, not only file extensions.
- Local storage is disabled in production unless explicitly allowed; use S3-compatible storage for deployment.

## Android local connection

For an emulator, run the API on the host and set the Android debug base URL to `http://10.0.2.2:3000/api/`. Cleartext HTTP is acceptable only for this local emulator setup; production Android builds must use HTTPS. The shared server contract supports both `/api` and `/api/v1` prefixes.
