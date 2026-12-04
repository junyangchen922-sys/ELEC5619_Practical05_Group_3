# Test Conventions

**Owner:** Yashi Zhu · Sprint 1 · Ref: SCRUM-91

**Updated:** Sprint 3 — component testing is now possible, and two traps
found while writing the cross-module tests ([INFRA-10]) are recorded below.

## Testing Stack

- Backend: JUnit 5 + Mockito (via `spring-boot-starter-test`)
- Frontend, plain modules: Node's built-in test runner (`node:test` +
  `node:assert/strict`)
- Frontend, components and pages: Vitest + jsdom, added in Sprint 3

`npm test` runs both: `node --test src/**/*.test.js && vitest run`.

## Directory Structure & Naming

**Backend**
Tests live directly in the same top-level package as the main code
(`com.elec5619.tripplanner`), not mirrored into per-layer subpackages
(`controller/`, `service/`, etc.) and not split into separate `unit/` /
`integration/` folders. Unit vs. integration is distinguished by file name only —
this matches what's already in the repo:
```
src/test/java/com/elec5619/tripplanner/
├── AuthControllerIntegrationTest.java   (integration test)
└── AuthServiceTest.java                 (unit test)
```
Naming: `<ClassName>Test.java` for unit tests, `<ClassName>IntegrationTest.java`
for integration tests.
Test method naming: `should_<expected behavior>_when_<condition>`, or the
`methodName_shouldX_whenY` style already in use (e.g.
`register_shouldCreateUser_whenRequestIsValid`) — either is acceptable as long
as it's consistent within a file.

Both layouts are now in use, and this document does not pick one. Thirteen
files sit in subpackages: `account/` (2), `service/` (3), and `destination/`
(8), the last added with UC-T7 and UC-T10, where grouping a new feature's
tests together was a deliberate choice rather than drift. The flat layout
is what the rest of the tree does. Follow whichever the code you are
testing already uses, and if the team wants one rule, that is a decision
to make together rather than here.

**Frontend**
Tests are co-located flat next to the file they test, matching the current
`src/` layout (no per-component subfolders, no `__tests__/integration/`).

The extension decides which runner picks the file up, so it is the choice
to get right:

- `.test.js` — plain modules, run by `node --test`. `node --test` cannot
  import `.jsx` at all; it fails on the import before any JSX is parsed.
  So a `.test.js` file may not import a component.
- `.test.jsx` — components and pages, run by Vitest with jsdom. Vitest is
  configured in `vite.config.js` to take `src/**/*.test.jsx` and nothing
  else.

```
src/
├── api/
│   ├── httpClient.js
│   └── httpClient.test.js        (plain module — node --test)
├── components/
│   ├── BudgetNavigation.jsx
│   └── BudgetNavigation.test.jsx (component — vitest)
└── testing/
    └── mountComponent.jsx        (shared mounting scaffolding)
```

Prefer a `.test.js` where the logic can be pulled out into one: a pure
function is cheaper to test and the test says more. Reach for `.test.jsx`
for what only mounting can show — what the component renders, what a click
does, and lifecycle faults.

**Mount through `src/testing/mountComponent.jsx`** rather than hand-rolling
a root. It mounts under `StrictMode` and a `MemoryRouter` by default.
StrictMode matters: development runs under it, and its extra
setup/cleanup/setup pass is what catches an effect that cannot survive
being torn down and started again. A flag set once at declaration and
cleared on cleanup is the classic version of that fault, and it renders a
blank page in development while every helper test stays green.

## Coverage Expectation

- Service layer / core business logic (e.g. Calculate Share): must cover
  the main flow plus at least one exception flow
- Controller / API layer: cover the main success path plus key error
  responses (400/401 etc.)
- Frontend components: cover correct rendering plus key interactions
  (click/input), not every style branch
- No fixed percentage target — the goal is "every core path has a test",
  not a coverage number to hit

**Assert behaviour, not arrangement.** A test that pins the order of the
links in a navigation bar goes red when someone reorders them, which is
not a defect. Assert that the link labelled "Settle Up" goes to the
settlement route, and reordering costs nothing.

**See a test fail before trusting it.** The cheapest way is to break the
behaviour in the source, run the test, and put the source back. A test
that has never been observed failing is not yet evidence of anything. A
worked example from this repo: a check that a request was refused used
`is4xxClientError()`, which a 404 from a mistyped path satisfies just as
well as a refusal does, so the test would have stayed green while
testing nothing. Asserting the exact status made it fail when the path
was renamed, which is the point.

The same applies to claims made *about* tests. An earlier version of
this document said `isEmpty()` on a filter expression passes whatever
the response contains, and that two assertions in the repo were
therefore verifying nothing. Neither was true. The behaviour had been
inferred from `.value(List.of(...))`, which does fail against correct
data, rather than run — and when it was run, against a row that was
present, the emptiness assertion failed exactly as it should. Review
caught it before this document was merged.

## Two traps worth knowing

### `jsonPath()` and filter expressions

Filter expressions — `$.data[?(@.userId == 5)]` — work with the usual
matchers, with one exception. Verified against this codebase rather
than assumed:

| Assertion on a filter expression | Behaviour |
| --- | --- |
| `.value(120.00)`, where the filter selects one value | works |
| `.isEmpty()`, `.doesNotExist()` | correct — fails when the row is there |
| `.exists()` | correct |
| `.value(List.of(120.00))` | **fails against correct data** |

The exception is the last one: a `List` given as the expected value is
compared against `null` and fails even when the response is right. It
fails loudly, so nothing passes silently, but the message —
`expected:<[120.0]> but was:<null>` — points at the data rather than at
the assertion, which is what makes it cost time.

So assert a single selected value with `.value(x)` directly. To assert
on several, read them and use AssertJ:

```java
List<Object> rows = JsonPath.read(result.getResponse().getContentAsString(),
        "$.data[?(@.userId == " + id + ")]");
assertThat(rows).hasSize(1);
```

Definite paths (`$.data.totalSpent`, `$.data.transfers[0].amount`) need
none of this and are fine as they are.

`CrossModuleFlowIntegrationTest` reads filters through JsonPath
throughout, for consistency and because it wants the match count
asserted as well as the value — not because the matchers are unusable.

### The test database has no foreign keys

`application-test.properties` runs H2 with `ddl-auto=create-drop`, so the
schema comes from the JPA entities — `docs/database/schema-v2.sql` is
never applied. No entity in this codebase maps an association (`@ManyToOne`,
`@JoinColumn`); every one holds a plain `Long` id. Hibernate therefore
creates **none** of the schema's twenty foreign key references — sixteen
written as `FOREIGN KEY` clauses and four inline on the column —
including:

- `ON DELETE CASCADE` on eight references to `trips(id)` and one to `expenses(id)`
- `ON DELETE SET NULL` on `expenses.activity_id`

So in those tests, a reference whose target is deleted behaves however
H2 without constraints behaves, which is not what production does. Leave
such assertions out of them and say why, as
`deletingAnActivity_shouldNotTakeTheExpenseWithIt` does.

**Where that behaviour is tested instead.**
`SchemaConstraintsIntegrationTest` is a `@DataJpaTest` slice that loads
`schema-v2.sql` itself rather than letting Hibernate generate one:

```java
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:schema_v2;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=file:../docs/database/schema-v2.sql",
})
```

All of it is needed, including the datasource. `Replace.NONE` keeps
Spring from substituting an embedded database, and a `@DataJpaTest` does
not pick up the `test` profile, so without those four lines the slice
connects to the PostgreSQL URL in `application.properties` and fails to
start. Copying the annotations off `SchemaConstraintsIntegrationTest` is
the safe way to begin a second one.

H2 already runs in `MODE=PostgreSQL`, and it accepts the file as written:
twelve tables, all twenty foreign keys, eighteen check constraints. Put
a test for anything the database itself enforces — a cascade, a set-null,
a check constraint — in that slice, and drive it with SQL rather than
through the services, since the point is the schema and not the code
above it.

One thing to know: `schema-v2.sql` lives outside the source set, so
Gradle would call the tests up to date after it changed and skip the
ones that would have noticed. `build.gradle` declares it as an input to
the test task to prevent that. Anything else loaded from outside
`src/` needs the same line.

## Running Tests

- Backend: `./gradlew test` (from `backend/`)
- Frontend: `npm test` (from `frontend/`) — runs `node --test` and Vitest