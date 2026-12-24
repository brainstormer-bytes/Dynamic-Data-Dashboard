# Dynamic Data Dashboard Builder (Axlero)

Multi-tenant analytics platform with a Spring Boot 4 / Java 21 REST API (`/api/v1`) and a React + TypeScript + Vite frontend (`frontend/`).  
The API contract follows **`openapi_v2_6.yaml`** as the single source of truth.

## Quick Start (Docker Compose)

1. Copy the environment template:
   ```bash
   cp .env.example .env
   ```
2. Set a strong Base64 `JWT_SECRET` in `.env` (`openssl rand -base64 32`).
3. Start the full stack (PostgreSQL, Redis, MailHog, backend, frontend):
   ```bash
   docker compose up --build
   ```
4. Open:
   - Frontend: `http://localhost:5173`
   - Backend health: `http://localhost:8080/actuator/health`
   - MailHog inbox (password reset links): `http://localhost:8025`

Under the default `sample-client` profile, registering a new account automatically attaches the user as a `VIEWER` to **Axlero Demo Workspace** with the pre-seeded **Sales Overview** dashboard (240 deterministic rows).

## Local Development

### Backend
Requires Java 21, PostgreSQL, Redis, and SMTP (or MailHog). Export the variables from `.env.example` and run:
```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=sample-client
```

### Frontend
```bash
cd frontend
cp .env.example .env
npm install
npm run dev
```
The Vite dev server runs at `http://localhost:5173`. Set `VITE_API_BASE_URL=http://localhost:8080` (direct CORS) or leave it blank to use the Vite proxy for `/api` routes.

## Notes on OpenAPI v2.6 Alignment
- `ChartType` is `BAR`, `LINE`, and `KPI` per `openapi_v2_6.yaml`.
- Workspace role (`ADMIN`, `EDITOR`, `VIEWER`) is returned directly on `WorkspaceResponse.role`.
- Password reset links use `#token=<token>` by default to keep tokens out of server logs and `Referer` headers. The frontend supports both `#token=` and `?token=`.
- Scheduled jobs (`TrashPurgeJob`, `RefreshTokenCleanupJob`, `PasswordResetTokenCleanupJob`) automatically clean up expired records.
- Proxy-aware rate limiting uses `ClientIpResolver` and `APP_RATE_LIMIT_TRUSTED_PROXIES`.
- See `REPO_RULES.md` for team branching and PR conventions.
