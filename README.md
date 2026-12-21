# CatchU backend

The Java and Spring Boot server for the [CatchU Android app](https://github.com/Stalongiles-Philip/CatchU-Android).
So far it serves the read-only calls behind the app's screens: profile, city search, friends and meetings.

| Path | What it holds |
|---|---|
| `java-spring/` | The server: Java 21, Spring Boot 3.4, Spring Data JPA, Flyway, PostgreSQL 16. Port **8080** |
| `contract/openapi.yaml` | The part of the API this server implements. The full contract is `docs/api/openapi.yaml` in the Android repo |
| `contract/demo_data.sql` | Demo people, friends and meetings, loaded on every start in development |
| `docker-compose.yml` | The Postgres database for local development, on port **5433** |

## API

| Call | Returns |
|---|---|
| `GET /health` | Whether the server is up and can reach its database. Needs no token |
| `GET /v1/me` | The signed-in user. `onboardingComplete` is `false` until they have a name and city |
| `GET /v1/cities?query=ben` | Up to 20 cities whose name starts with the query |
| `GET /v1/friends?scope=city` or `scope=all` | Your friends in your own city, or all of them |
| `GET /v1/meetings?filter=upcoming` or `filter=past` | Meetings you take part in |

Every `/v1` call needs a token. A missing or unknown one gets `401`, and a bad parameter gets `400`.
Errors use the [problem details](https://www.rfc-editor.org/rfc/rfc9457) format.

There is no login call yet. In development, send one of these demo tokens:

| `Authorization` header | Who you are |
|---|---|
| (none) | Signed out |
| `Bearer dev-new` | Signed in, no name or city yet |
| `Bearer dev-asha` | Asha in Bengaluru, with 3 friends and 3 meetings |
| `Bearer dev-ravi` | Ravi, one of Asha's friends |

The demo tokens and demo data are switched on only by `application-local.yml`, which `bootRun` uses.

## Run it

You need [Docker Desktop](https://www.docker.com/products/docker-desktop/) and JDK 21.

**1. Start the database** (from this folder)

```bash
docker compose up -d --wait
```

**2. Start the server**

```bash
cd java-spring
./gradlew bootRun          # Windows: gradlew.bat bootRun
```

Open http://localhost:8080/swagger-ui.html, press **Authorize** and enter `dev-asha`.

Start the server with `bootRun`, not with the IDE's run button on `CatchuApplication`. `bootRun` is
what selects the `local` settings with the database address and demo tokens.

**3. Stop**

Press Ctrl+C in the server's terminal, then run `docker compose down`. The data is kept for next time;
`docker compose down -v` deletes it.

## Connect the Android app

The server only accepts connections from this computer. The app reaches it like this:

| App running on | Base URL |
|---|---|
| Emulator | `http://10.0.2.2:8080/` |
| Phone over USB | Run `adb reverse tcp:8080 tcp:8080`, then use `http://localhost:8080/` |

Android blocks plain `http` unless the app allows it, so debug builds need a network security config
that permits cleartext traffic to `10.0.2.2` and `localhost`.

## Tests

```bash
cd java-spring
./gradlew check
```

The tests start their own throwaway Postgres through Docker (Testcontainers), so Docker must be running,
but the database from `docker compose` is not needed.

- `ApiTest` calls every endpoint and checks the answers, the `400` and `401` errors, and the demo users.
- `ModularityTest` checks that the modules only use each other's public types and have no cycles.

GitHub Actions runs `./gradlew check` on every pull request and every push to `main`
([`.github/workflows/ci.yml`](.github/workflows/ci.yml)).

## Code layout

Each feature is a module in its own package under `com.catchu`: `auth`, `user`, `city`, `friends`,
`meeting`, and `shared` for errors and common types. Only the types another module needs are public;
the rest are package-private.

Flyway creates the tables from `java-spring/src/main/resources/db/migration` when the server starts.
Hibernate only checks that the entities match them. To change the schema, add a new migration file
and never edit one that has already run.

## Production settings

`application.yml` holds the settings for every environment. The database comes from these
environment variables, and there are no demo tokens or demo data:

| Variable | Example |
|---|---|
| `CATCHU_DB_URL` | `jdbc:postgresql://db.example.com:5432/catchu` |
| `CATCHU_DB_USER` | `catchu` |
| `CATCHU_DB_PASSWORD` | (secret) |

## Making a change

1. If the API changes, update `contract/openapi.yaml` first, then the code and `ApiTest`.
2. Branch `feat/dNN-<slug>` off `main` and open a pull request titled `[DNN] <title>`.
3. Merge once CI is green.

## Deploy on Render

The server runs on Render as a **Web Service** with the Docker runtime (Render has no native Java runtime).

| Setting | Value |
|---|---|
| Runtime | Docker |
| Dockerfile path | `./java-spring/Dockerfile` (build context: repository root) |
| Health check path | `/health` |

Environment variables:

| Variable | Value |
|---|---|
| `CATCHU_DB_URL` | `jdbc:postgresql://<host>:5432/<database>` (Render's internal hostname for its Postgres) |
| `CATCHU_DB_USER` / `CATCHU_DB_PASSWORD` | From the Render Postgres page |
| `SPRING_PROFILES_ACTIVE` | `demo` for a test server that loads the demo data and accepts the demo tokens; leave unset otherwise |

Render sets `PORT`, and the server listens on it. Free web services sleep after 15 minutes without
traffic, and a Java server takes a while to wake up, so use a paid instance for a server that stays up.
