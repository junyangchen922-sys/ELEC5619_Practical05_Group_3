# AI-Powered Collaborative Trip Planner

> **Portfolio copy:** This is a snapshot of a five-person University of Sydney course project. The original repository and its commit history remain on the university GitHub; this copy starts with one import commit, so its GitHub contributor count does not represent the team's contributions. Junyang Chen worked on the map, concurrency, and React application skeleton, as described in the project documentation.

**ELEC5619 Object-Oriented Application Frameworks — Semester 2**

|                 |                                                                    |
| --------------- | ------------------------------------------------------------------ |
| **Group**       | ELEC5619_Practical05_Group_3                                       |
| **Repository**  | 2026S2-Object-Oriented-App-Frameworks/ELEC5619_Practical05_Group_3 |
| **JIRA Board**  | https://uni-team-h8bgpn1k.atlassian.net/jira/software/projects/SCRUM/boards/1 |
| **Team**        | Shutong Cai, Yashi Zhu, Jialin Zheng, Junyang Chen, Molin Li       |
| **Deliverable** | Final project submission                                           |

---

## 1. The Real-World Problem

Group trips are meant to strengthen friendships, yet they routinely strain them. The arguments that sour a trip are rarely about the destination. They are about money that was never made transparent, plans that one person made on everyone's behalf, and expectations that were never stated out loud.

Not every cause can be addressed by software. Differences in energy, temperament and travel style are human problems. But three of the most common sources of friction are, at root, **information problems** — and information problems are what an application can fix.

| Friction | What travellers say | Underlying information failure |
|---|---|---|
| **Money** | "I keep paying for things and no one is keeping track." | Spending is recorded in a separate app, disconnected from the plan, so no one can see who owes what until the trip is already over. |
| **Voice** | "Nobody asked me where I wanted to go." | The itinerary lives in one person's document, so planning authority concentrates on whoever happens to hold the file. |
| **Alignment** | "This isn't the trip I thought we were taking." | Plans are assembled from tools that share no state, so the group never sees one agreed version of what is actually happening. |

Existing tools make these worse rather than better. A group typically keeps the itinerary in a shared document, checks routes in Google Maps, looks up forecasts in a weather app, asks a general-purpose AI assistant for suggestions, and settles the money in a separate expense-splitting app. Each tool is competent on its own, but because none of them share state, the coordination cost — and the friction it produces — grows with the size of the group.

## 2. Our Solution

The AI-Powered Collaborative Trip Planner is a full-stack web application that keeps the itinerary, the map, the weather forecast, the AI assistant and the expense ledger on **one shared data model**. A group creates a trip, invites members, co-authors a day-by-day itinerary, sees it on a map alongside the forecast, and records shared expenses as they are paid.

Because everything sits on one model, the system attacks all three frictions at once. **Money** becomes visible to everyone as it is spent rather than reconciled afterwards. **Voice** is distributed, because every member holds equal editing rights on the same itinerary instead of depending on whoever owns the document. **Alignment** follows from there being exactly one version of the plan, with the map and forecast attached to it.

**What makes it more than a shared document:** the AI component is grounded in the group's own trip data rather than operating as a detached chatbot. It reads the destination, dates, group size, budget, stated interests, the activities already scheduled and their coordinates. It can therefore generate a draft consistent with what the group has already decided, and critique an existing plan against real constraints — flagging, for example, that Bondi Beach, the Blue Mountains and the Opera House on the same day is not geographically realistic. AI output is always advisory: generated activities are previewed and written to the shared itinerary only after a member accepts them.

## 3. Key Requirements

Each requirement traces back to a source of friction identified in Section 1.

| Requirement | Description | Addresses |
|---|---|---|
| **Accounts** | Users can register, authenticate, and access only trips they belong to. | Foundation |
| **Trips** | A user can create a trip — destination, dates, group size, budget and stated interests. Any member can invite others, who then share one workspace; the creator can revoke an invitation link and remove members. | Voice |
| **Itinerary** | Every member can add, edit and delete activities on the shared itinerary. Each day is ordered by start time, with unscheduled activities shown last. | Voice |
| **Concurrency** | Conflicting simultaneous edits are detected and reported rather than silently overwritten, never merged. Members also see who else has the itinerary open and are told when it changes. | Alignment |
| **Map** | Itinerary activities are displayed on an interactive map; places can be searched and added directly. | Alignment |
| **Weather** | Conditions and forecasts for the trip dates are shown alongside the itinerary. | Alignment |
| **AI Draft** | The assistant drafts an itinerary from the trip's stored parameters and a natural-language brief. | Voice, Alignment |
| **AI Review** *(should-have)* | The assistant reviews an existing itinerary and reports distance, scheduling and weather problems. | Alignment |
| **Expenses** | Members record shared expenses; the system calculates each participant's share and running balances, then reduces those balances to the fewest transfers that clear them. Money moves outside the system, so both parties record a transfer: the payer marks it sent and the recipient confirms it arrived. | Money |
| **Budget** | The system reports total budget, spending, remaining budget, a per-category breakdown, and each member against their own personal budget. | Money |

All requirements are must-have except **AI Review**, which was a should-have and was delivered in Sprint 3.

**Non-functional:** core API endpoints respond within 500 ms under normal load; passwords are stored as BCrypt hashes and all third-party API keys are held server-side; external-service failures degrade gracefully without breaking the rest of the application; the interface is responsive across desktop, tablet and mobile.

**Out of scope:** real-time operational-transform co-editing and live cursors, payment processing and settlement, booking of flights or accommodation, native mobile applications, and scraping of social-media platforms.

## 4. Technology Stack

| Layer | Technology |
|---|---|
| Front end | React |
| Back end | Java, Spring Boot |
| Database | PostgreSQL |
| External services | Map / place API, weather API, LLM API |
| Tooling | Git, GitHub, JIRA |

All external services are called from the back end so that credentials never reach the client and failure handling stays in one layer.

## 5. Team Roles and Responsibilities

Work is divided by feature slice rather than by technical layer. Each member owns their modules end to end — database, API and interface — so no one is blocked waiting on another layer, and every module has one clear owner. Shared infrastructure is distributed rather than assigned to a single person.

| Member       | Owns                                     | Also responsible for                                                                               |
| ------------ | ---------------------------------------- | -------------------------------------------------------------------------------------------------- |
| Jialin Zheng | **Accounts**, **Trips**                  | API contract and conventions, security configuration, Sprint coordination and GitHub branch policy |
| Shutong Cai  | **Itinerary**                            | First draft of the database schema, reviewed by the whole team before it is fixed                  |
| Junyang Chen | **Map**, **Concurrency**                 | React application skeleton, routing, shared components and the HTTP client wrapper                 |
| Molin Li     | **Weather**, **AI Draft**, **AI Review** | The external-service calling pattern — timeouts, retries, key handling and graceful failure        |
| Yashi Zhu    | **Expenses**, **Budget**                 | Integration testing, test conventions and demonstration preparation                                |

Four deliberate choices behind this split:

- **Concurrency sits with the front-end owner.** Conflict handling spans both ends — a version check server-side, and a refresh-and-recover flow in the interface — so it belongs to one person rather than being split. Presence and change notification sit with it for the same reason. It also falls in Sprint 2, once the React skeleton that everyone depends on is finished.
- **Weather sits with the AI modules.** The assistant needs forecast data anyway, and the weather API is the simplest external integration — it lets that member establish the calling pattern in Sprint 1 and reuse it for the far riskier LLM integration later.
- **The schema author is the person who uses it most deeply.** The `Activity` table is the junction between the itinerary, the map, the AI assistant and the expense ledger, so its author drafts it but the whole team reviews before it is fixed.
- **Unit tests belong to whoever wrote the code.** Each member tests their own modules, while cross-module integration testing is owned centrally so that the seams between modules have one named owner rather than none.

## 6. Project Goals

1. Deliver a working full-stack web application that a group can use to plan a real trip end to end.
2. Keep itinerary, map, weather, AI and expense data on a single model so the group works from one source of truth.
3. Make AI a grounded part of the planning workflow rather than a separate chatbot.
4. Build a modular, layered and testable system that can be extended after the unit ends.

## 7. Development Approach

The project follows Agile Scrum across four sprints. Each requirement above becomes a JIRA epic of the same name, so a board card, a branch and a requirement always share one label.

| Sprint | Focus |
|---|---|
| Sprint 0 | Repository, branch protection, JIRA board, README and requirement brainstorming |
| Sprint 1 | Accounts, Trips, Itinerary, Weather |
| Sprint 2 | Map, Expenses, Concurrency |
| Sprint 3 | AI Draft, AI Review, Budget, testing and hardening |

The map uses OpenLayers with an OpenFreeMap basemap based on OpenStreetMap data, and the Photon place-search API.
The backend calls Photon, caches valid search results, and distinguishes empty matches
from provider failure. `MAP_POI_BASE_URL` can point to another compatible Photon server.
The public Photon service is intended for light coursework/demo use and may throttle or
change without an uptime guarantee. Presence and change notifications use a ten-second
heartbeat on one application server; version checks remain authoritative even if that
heartbeat is unavailable.

Each member develops on a feature branch and opens a pull request. The `main` branch is protected: direct pushes are blocked and a change merges only after another member has reviewed and approved it.

## 8. Running the Project Locally

The project uses PostgreSQL for local development. A Docker Compose configuration is provided so that all team members can run the same database environment locally.

### Prerequisites

- Docker Desktop
- Docker Compose
- JDK 17 (the Gradle wrapper in `backend/` downloads Gradle itself)
- Node.js 20.19 or later, or 22.12 or later, and [pnpm](https://pnpm.io/installation)

### 1. Configure the local database environment

Copy the example environment file:

```text
.env.example
```

and create a local file named:

```text
.env
```

The default configuration is:

```env
POSTGRES_DB=tripplanner
POSTGRES_USER=postgres
POSTGRES_PASSWORD=tripplanner_dev
POSTGRES_PORT=5432
```

The `.env` file is ignored by Git and should not be committed. Docker Compose reads it; the backend does not, so the backend's settings are set separately in Step 4.

If port `5432` is already used by another local PostgreSQL instance, change the local port, for example:

```env
POSTGRES_PORT=5433
```

### 2. Start PostgreSQL

From the project root directory, run:

```bash
docker compose up -d postgres
```

Check the container status:

```bash
docker compose ps
```

The container should report a `healthy` status.

With the default configuration, PostgreSQL is available at:

```text
Host: localhost
Port: 5432
Database: tripplanner
Username: postgres
Password: tripplanner_dev
```

The database schema from:

```text
docs/database/schema-v2.sql
```

is automatically applied when the PostgreSQL data volume is created for the first time.

### 3. Verify the database

To list the created tables:

```bash
docker exec -it coplan-postgres psql -U postgres -d tripplanner -c "\dt"
```

The database should contain the project tables including:

```text
users
trips
trip_members
trip_invitations
activities
budget_allocations
expenses
expense_splits
```

### 4. Run the backend

The Spring Boot backend reads its database connection from `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`.

Modules that call a third-party service read their key from an environment variable as well; see Section 9. The backend starts without these keys, and the features that need them report that they are unavailable.

On Windows PowerShell, using the default PostgreSQL port:

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/tripplanner"
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD="tripplanner_dev"
$env:WEATHER_API_KEY="your-openweathermap-key"
$env:ANTHROPIC_API_KEY="your-openrouter-key"
$env:LLM_API_KEY="your-gemini-key"
$env:GEOAPIFY_API_KEY="your-geoapify-key"

cd backend
.\gradlew.bat bootRun
```

If a different local PostgreSQL port is configured in `.env`, the same port must be used in `DB_URL`.

For example, if:

```env
POSTGRES_PORT=5433
```

then use:

```powershell
$env:DB_URL="jdbc:postgresql://localhost:5433/tripplanner"
```

### 5. Run the front end

In a second terminal, from the project root directory:

```bash
cd frontend
pnpm install
pnpm dev
```

Open http://localhost:5173. The development server forwards `/api` requests to the backend on port 8080, so the backend must be running.

### 6. Run the tests

The tests replace every external service with a fake, so they need no API keys and never call a real provider. The backend tests use an H2 in-memory database, so PostgreSQL does not need to be running.

```powershell
cd backend
.\gradlew.bat test
```

```bash
cd frontend
pnpm test
```

### 7. Stop PostgreSQL

From the project root directory:

```bash
docker compose down
```

This stops the container but keeps the local database data.

### 8. Reset the local database

If the database schema changes and the local database needs to be recreated:

```bash
docker compose down -v
docker compose up -d postgres
```

`docker compose down -v` deletes the local PostgreSQL data volume. The schema will be applied again when the database is recreated.

**Warning:** This command deletes all local database data.

## 9. External Service Keys

Modules that call a third-party service read their key from an environment variable. Keys are held server-side only and are never returned to the client. Each member supplies their own; `.env.example` lists the variable names and no key is committed.

| Variable | Used by | Without it |
|---|---|---|
| `WEATHER_API_KEY` | Weather, AI Review | No forecast is available |
| `ANTHROPIC_API_KEY` | AI recommendations, AI Draft, AI Review: Claude through OpenRouter, the primary provider | Gemini answers alone, if `LLM_API_KEY` is set |
| `LLM_API_KEY` | AI recommendations, AI Draft, AI Review: Google Gemini, the backup provider | Claude answers with no backup, if `ANTHROPIC_API_KEY` is set. With neither key, the AI features are unavailable |
| `GEOAPIFY_API_KEY` | AI Draft: finding and verifying places | AI Draft searches Photon and can fall back to Overpass |

### OpenWeatherMap

Weather uses the OpenWeatherMap free plan, which covers the Current Weather, 5 day / 3 hour forecast and Geocoding endpoints at 60 calls per minute. No payment details are required.

1. Register at https://openweathermap.org and open the **API keys** tab.
2. Copy the generated key. A new key can take up to two hours to become active.
3. Set `WEATHER_API_KEY` before starting the backend, as shown in Section 8.

The backend starts without a key, but any request to `/api/trips/{tripId}/weather` then returns `status: SERVICE_UNAVAILABLE` rather than a forecast.

The pattern these keys are used under — timeouts, failure handling, degradation and caching — is documented in `docs/EXTERNAL-SERVICE-PATTERN.md`.
