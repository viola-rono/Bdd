# Telefam backend deployment

The API is the Go service in `backend/go/cmd/telefam-api`. It links to the C++ engine in `core-engine`; the repository-root `Dockerfile` builds both components and runs the API on Railway's assigned `PORT` (with `/healthz` available for health checks).

## Railway setup

Deploy from the repository root using the included Dockerfile. Attach a Railway PostgreSQL service and set the API service's `TELEFAM_DATABASE_URL` to a reference to that database's `DATABASE_URL` (Railway variable reference syntax is `${{Postgres.DATABASE_URL}}` if the database service is named `Postgres`). Do not paste a database URL into source control.

Before first use, apply `backend/sql/rls_policies.sql` once to the new database using its administrative connection. This creates the tables and roles and enables and forces RLS. The script is intended for an initial bootstrap; do not run it on every container start because PostgreSQL policy creation is not idempotent. Keep a protected backup of the schema and database URL.

## Environment variables

- `TELEFAM_DATABASE_URL`: Railway PostgreSQL connection URL. Without it, the API can start but database-backed endpoints will not work.
- `TELEFAM_MASTER_KEY_HEX`: **Required for durable/prod data.** Supply a stable, randomly generated 32-byte key as 64 hexadecimal characters. The program currently falls back to an ephemeral key if unset; data encrypted with that fallback becomes unreadable after a restart.
- `PORT`: supplied by Railway; used when `TELEFAM_LISTEN_ADDR` is unset.
- `TELEFAM_LISTEN_ADDR`: optional explicit bind address; normally leave unset on Railway.
- `GOOGLE_WEB_CLIENT_ID`: optional Google OAuth Web Client ID used by the Google Sign-In endpoint.
- `TELEFAM_PUBLIC_URL`: optional public API base URL used when forming auth links.
- `TELEFAM_FCM_PROJECT_ID` and `TELEFAM_FCM_SERVICE_ACCOUNT_JSON`: optional Firebase Cloud Messaging configuration.
- `TELEFAM_TRUST_PROXY`: set to `true` only when deployed behind a trusted reverse proxy that sets forwarding headers.
- `TELEFAM_TLS_CERT` and `TELEFAM_TLS_KEY`: optional local TLS files; Railway normally terminates HTTPS at its proxy, so leave unset.

Generate the master key outside the repo, for example with `openssl rand -hex 32`, and enter it only in Railway's secret-variable UI. Treat it as a long-lived encryption secret: back it up securely and do not rotate it without a data re-encryption plan.

## Build locally

```sh
cmake -S core-engine -B core-engine/build -DCMAKE_BUILD_TYPE=Release
cmake --build core-engine/build --parallel
cd backend/go
go test ./...
go build -o telefam-api ./cmd/telefam-api
```

The repository-root Dockerfile performs these build steps in a clean Linux container. Erlang sources under `backend/erlang` are not currently linked into the Go API binary; deploying the API does not build or start a separate Erlang process.
