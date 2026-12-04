# API Contract and Naming Conventions

## 1. Purpose

This document defines the shared API contract and naming conventions for the AI-Powered Collaborative Trip Planner.

All backend modules and frontend API calls should follow these conventions so that Accounts, Trips, Itinerary, Map, Weather, Concurrency, AI Draft, AI Review, Expenses, and Budget use a consistent interface.

This document defines:

- API endpoint path conventions
- HTTP method conventions
- request DTO naming conventions
- response DTO naming conventions
- shared response format
- shared error response format
- HTTP status code conventions
- authentication conventions
- date, time, identifier, and field naming conventions
- the initial project endpoint catalogue

Detailed request and response fields may be refined after the database schema and module-specific models are agreed by the team.

---

## 2. Base API Path

All application API endpoints must start with:

```text
/api
```

Examples:

```text
/api/auth/register
/api/auth/login
/api/trips
/api/trips/{tripId}
/api/trips/{tripId}/activities
```

External third-party service URLs must not be exposed directly to the frontend.

Map, Weather and LLM services are called through the backend.

---

## 3. URL Naming Conventions

### 3.1 General Rules

API paths must:

- use lowercase letters
- use plural nouns for resource collections
- use hyphens only when a multi-word path is unavoidable
- not use verbs for normal CRUD resource endpoints
- use path variables for resource identifiers
- use query parameters for filtering or searching

Correct:

```text
/api/trips
/api/trips/{tripId}
/api/trips/{tripId}/activities
```

Avoid:

```text
/api/getTrips
/api/createTrip
/api/trip/getById
```

### 3.2 Resource IDs

Path variables use camelCase names:

```text
{tripId}
{activityId}
{expenseId}
```

Example:

```text
GET /api/trips/{tripId}
```

---

## 4. HTTP Method Conventions

| Method | Purpose |
| --- | --- |
| `GET` | Retrieve resources without modifying data |
| `POST` | Create a resource or trigger a non-idempotent operation |
| `PUT` | Replace or update an existing resource |
| `PATCH` | Partially update an existing resource when appropriate |
| `DELETE` | Remove a resource or relationship |

Examples:

```text
POST   /api/trips
GET    /api/trips/{tripId}
PUT    /api/trips/{tripId}/activities/{activityId}
DELETE /api/trips/{tripId}/members/{userId}
```

---

## 5. JSON Naming Convention

All JSON request and response fields use `camelCase`.

Correct:

```json
{
  "startDate": "2026-09-10",
  "groupSize": 4,
  "tripId": 12
}
```

Avoid:

```json
{
  "start_date": "2026-09-10",
  "GroupSize": 4
}
```

---

## 6. DTO Naming Conventions

Backend request DTOs use the following naming format:

```text
<Action><Resource>Request
```

Examples:

```text
RegisterRequest
LoginRequest
CreateTripRequest
CreateActivityRequest
RecordExpenseRequest
```

Response DTOs use:

```text
<Resource>Response
```

Examples:

```text
UserResponse
TripResponse
ActivityResponse
WeatherResponse
ExpenseResponse
BudgetResponse
```

DTOs must be used instead of exposing JPA entities directly through controllers.

### 6.1 Initial DTO Field Definitions

The following fields define the initial request and response shapes agreed at project level.

These fields may be refined when the database schema and module-specific models are finalised, but field names must remain consistent across frontend and backend once agreed.

#### Trip DTOs

`CreateTripRequest`

```text
name: string
destination: string
destinationLocation: DestinationLocation | null
startDate: date
endDate: date
groupSize: integer
groupBudget: number | null
personalBudget: number
interests: string | null
```

Validation:

- `name` is required.
- `destination` is required and must not exceed 255 characters.
- `destinationLocation` is optional, and is the city the member selected from the
  destination search (`GET /api/destinations/cities`):

  ```text
  name: string           (required, at most 100 characters)
  region: string | null  (at most 120 characters)
  countryCode: string    (required, two upper-case letters)
  latitude: number       (required, -90 to 90)
  longitude: number      (required, -180 to 180)
  providerId: integer    (required, positive; the GeoNames id)
  ```

  The server does not trust it as sent. It looks the city up again by name and country,
  keeps the result whose `providerId` matches, and stores the provider's own name, region and
  coordinates in place of the client's. When present, `destination` is replaced by the city's
  display label. A city that cannot be matched again is `422`, and a provider that cannot be
  reached is `503`; in both cases no trip is created (`FR-T50`). Without it the trip is
  created as before, from the typed `destination` alone.
- `startDate` is required.
- `endDate` is required and must not be earlier than `startDate`.
- `groupSize` is required and must be at least `1`.
- `groupBudget` is optional and, when provided, must be greater than or equal to `0`.
- `personalBudget` is required, must be between `0` and `9999999999.99`, and must use at most two decimal places.
- `interests` is optional.
- The authenticated user is used as `createdBy`; the client must not supply the creator user ID.

The Sprint 1 contract intentionally represents `interests` as a free-text `string | null` rather than `array<string>`. This matches the current trip model and allows users to provide flexible interest context for itinerary planning. Any future change to structured interests must be reflected consistently across the frontend, backend DTOs, and this contract.

`TripResponse`

```text
id: integer
createdBy: integer
name: string
destination: string
startDate: date
endDate: date
groupSize: integer
groupBudget: number | null
interests: string | null
budgetAllocations: object
hasCoverImage: boolean
owner: boolean
createdAt: datetime
updatedAt: datetime
```

`TripResponse` also carries `destinationLocation: DestinationLocation | null`, in the shape
above, or `null` for a trip whose destination was typed or created before identities existed.
The trip overview reads it to offer the owner *Confirm destination* or *Change destination*
(`PUT /api/trips/{tripId}/destination`, `FR-T51`), and the forecast, the draft and the review
read its coordinates server-side (`FR-W6`, `FR-D2`).

The last three were added with the features that needed them and are recorded here after the
fact:

- `budgetAllocations` holds the category allocations described at the end of this document, keyed
  by the exact `FR-E16` labels. It is `{}` rather than `null` for a trip with none.
- `hasCoverImage` says whether `GET /api/trips/{tripId}/cover` will return an image (`UC-T8`).
  The image itself is never inlined in this response; a client renders it from that endpoint.
- `owner` is **relative to the caller**: true when the authenticated user created this trip. It
  is what a client uses to decide whether to offer owner-only controls, and it is the only field
  in `TripResponse` whose value depends on who asked. `createdBy` remains the fact; `owner` is
  the convenience.

#### Activity DTOs

`CreateActivityRequest`

```text
name: string
activityType: string
activityDate: date
startTime: time | null
locationName: string
latitude: number | null
longitude: number | null
notes: string | null
```

Validation:

- `name` is required.
- `activityType` is required.
- `activityDate` is required.
- `locationName` is required.
- `startTime` is optional.
- `latitude` is optional.
- `longitude` is optional.
- `notes` is optional.
- `activityDate` must be within the trip start and end dates.

`UpdateActivityRequest`

```text
name: string
activityType: string
activityDate: date
startTime: time | null
locationName: string
latitude: number | null
longitude: number | null
notes: string | null
version: integer
```

Validation:

- `name` is required.
- `activityType` is required.
- `activityDate` is required.
- `locationName` is required.
- `version` is required.
- Omitting `version` returns `400 Bad Request`.
- `startTime`, `latitude`, `longitude`, and `notes` are optional.
- `activityDate` must be within the trip start and end dates.
- If the submitted `version` does not match the current activity version, the server returns `409 Conflict`.

`ReorderActivitiesRequest`

```text
orderedActivityIds: array<integer>
versions: object<activityId, integer>
```

Validation:

- `orderedActivityIds` is required and must not be empty.
- At least two activities are required for reordering.
- Activity IDs must not contain duplicates.
- All activities must belong to the specified trip.
- All activities must belong to the same day.
- The confirmed order must include every activity for that day.
- `versions` is required; omitting the field returns `400 Bad Request`. It must contain the current version of every activity in `orderedActivityIds`; incomplete or stale markers return `409 Conflict`.

`ActivityResponse`

```text
id: integer
name: string
activityType: string
activityDate: date
startTime: time | null
locationName: string
latitude: number | null
longitude: number | null
notes: string | null
sortOrder: integer
version: integer
```


#### Expense DTOs

`RecordExpenseRequest`

```text
amount: number
description: string
category: string
payerId: integer
participantIds: array<integer>
activityId: integer | null
```

Validation:

- `amount` is required, must be greater than `0`, and may have at most two decimal places.
- `description` is required and must not exceed 255 characters.
- `category` is required and must be exactly one of `Transport`, `Accommodation`, `Food & Dining`, `Activities`, `Shopping` (`FR-E16`). Any other value returns `400 Bad Request`.
- `payerId` is required and must identify a current member of the trip.
- `participantIds` is required, must not be empty, must not contain duplicates, and every ID must identify a current member of the trip.
- `activityId` is optional and, when provided, must identify an activity belonging to the same trip.
- The payer does not have to be one of the participants, and does not have to be the authenticated user.

`description` is required because `expenses.description` is `NOT NULL` in the schema.

`ExpenseResponse`

```text
id: integer
description: string
amount: number
category: string
payerId: integer
participantIds: array<integer>
shares: array<ExpenseShareResponse>
activityId: integer | null
createdAt: datetime
budgetExceeded: boolean | null
```

`participantIds` and `shares` are ordered by user ID.

`budgetExceeded` is evaluated only when an expense is recorded. It is `true` when total recorded spending for the trip exceeds the trip's group budget after this expense, and `false` otherwise, including when the trip has no group budget. The expense is recorded in both cases (`FR-E7`). In `List Expenses` responses it is `null`, because it describes the trip at the moment of recording rather than the expense itself.

`ExpenseShareResponse`

```text
userId: integer
shareAmount: number
```

`BalanceResponse`

```text
userId: integer
totalPaid: number
totalShare: number
netBalance: number
outstandingBalance: number
```

`netBalance` is `totalPaid - totalShare`. A positive value means the member is owed money; a negative value means the member owes the group.

**The two figures answer different questions, and a trip can have both at once.** `netBalance` is
the expense ledger alone and always equals `totalPaid - totalShare`, so it does not move when a
transfer is settled. `outstandingBalance` is what is still owed once the transfers confirmed
through `UC-E3` are taken off, and it is the figure to act on: what to ask someone for, and what
to warn about before a member leaves or is removed. They are equal until something is settled.

A client showing one number should show `outstandingBalance`. `netBalance` is there because the
ledger it describes is the thing the expense use cases are about, and a member who has settled up
is still a member who paid for dinner.

#### Budget DTOs

`BudgetResponse`

```text
groupBudget: number | null
totalSpent: number
remainingBudget: number | null
categories: array<CategoryBudgetResponse>
members: array<MemberBudgetResponse>
```

`groupBudget` and `remainingBudget` are `null` when the trip has no group budget (`FR-B4`). `remainingBudget` is negative when spending has passed the group budget, and is not clamped to zero (`FR-B3`).

`CategoryBudgetResponse`

```text
category: string
allocatedAmount: number | null
spent: number
remaining: number | null
overAllocation: boolean
```

`categories` always carries one entry for each of the five categories defined by `FR-E16`, in that order, including categories with no spending. `allocatedAmount` and `remaining` are `null` where the trip has no allocation for the category, which is the case for every trip until allocations can be recorded (`FR-T26`). `overAllocation` is `true` only where an allocation exists and spending has passed it (`FR-B7`).

`MemberBudgetResponse`

```text
userId: integer
displayName: string | null
personalBudget: number
share: number
remaining: number
exceeded: boolean
totalPaid: number
```

`members` carries one entry per current member, owner first, then in join order. `share` is the member's share of the recorded spending and `totalPaid` is what they have paid on the group's behalf (`FR-B11`). `remaining` is `personalBudget - share` and may be negative; `exceeded` marks a member whose share has passed their personal budget and blocks nothing (`FR-B9`).

Personal budgets are independent of the group budget; neither is derived from the other (`FR-B10`).

Spending recorded by someone who has since left the trip still counts towards `totalSpent` and the category figures, but former members carry no personal budget and are not listed in `members`.

#### AI Draft Request

`GenerateDraftRequest`

```text
brief: string | null
```

`AcceptDraftRequest`

```text
selectedActivities: array
version: integer
```

#### Account DTOs

`RegisterRequest`

```text
email: string
password: string
displayName: string | null
```

Validation:

- `email` is required and must be a valid email address.
- `password` is required.
- `displayName` is optional.

`LoginRequest`

```text
email: string
password: string
```

Validation:

- `email` is required and must be a valid email address.
- `password` is required.

`UserResponse`

```text
id: integer
email: string
displayName: string | null
```

`AuthResponse`

```text
id: integer
email: string
displayName: string | null
```

`UserResponse` and `AuthResponse` intentionally share the same fields in the current Sprint 1 implementation but represent different API semantics. `UserResponse` is the general account representation returned by user/account operations, while `AuthResponse` represents the result of authentication. They remain separate DTOs so authentication-specific response fields can evolve independently if required.

Passwords and password hashes must never be included in API responses.

`TripMemberResponse`

```text
userId: integer
displayName: string | null
isOwner: boolean
```

`TripMemberResponse` describes a current member of a trip. `isOwner` is `true` for the member who created the trip. These fields are intended to remain stable when member management (`UC-T5`) is built on the same endpoint.

#### Weather DTOs

`WeatherResponse`

```text
status: string
destination: string | null
days: array<WeatherDayResponse>
```

`status` is one of:

```text
OK
DESTINATION_NOT_SET
DESTINATION_UNRESOLVED
SERVICE_UNAVAILABLE
```

`WeatherDayResponse`

```text
date: date
available: boolean
minTemp: number | null
maxTemp: number | null
condition: string | null
description: string | null
icon: string | null
```

All four weather statuses are returned with `200 OK` and `success: true`, because weather is supplementary to the itinerary and a provider failure must not be intercepted by the client’s error handling. The `status` field in `WeatherResponse` communicates whether forecast data is available or why it could not be produced.

When `status` is `OK`, `days` contains one entry per date in the trip's range, in order. Dates beyond the provider's forecast window are present with `available: false` and the remaining fields null.

When `status` is not `OK`, `days` is empty.

#### External-Service DTOs

The detailed fields for the following DTOs remain subject to module-level agreement:

```text
DraftItineraryResponse
ItineraryReviewResponse
```

Their final fields must be added to this section once the corresponding AI Draft and AI Review models are agreed.


---

## 7. Standard API Response

All API responses that contain a response body should use the shared:

```java
ApiResponse<T>
```

General structure:

```json
{
  "success": true,
  "message": "Trip created successfully",
  "data": {}
}
```

Where:

| Field | Type | Description |
| --- | --- | --- |
| `success` | boolean | Whether the request completed successfully |
| `message` | string | Human-readable result message |
| `data` | object / array / null | Response payload |

Example:

```json
{
  "success": true,
  "message": "Trip retrieved successfully",
  "data": {
    "id": 12,
    "destination": "Sydney"
  }
}
```

For operations where no response body is required, `data` may be `null`.

---

## 8. Standard Error Response

Errors must use the same `ApiResponse<T>` structure.

Example:

```json
{
  "success": false,
  "message": "Trip not found",
  "data": null
}
```

Validation errors must clearly identify the invalid field when possible.

Example:

```json
{
  "success": false,
  "message": "startDate: must not be in the past",
  "data": null
}
```

An error may carry a `data` payload when the client can act on it. The envelope is unchanged
and the payload is produced centrally, not by the controller. The one case in use today is a
duplicate activity (`FR-I14`), where the client needs to be able to link to the activity in the
way:

```json
{
  "success": false,
  "message": "An activity with the same name already exists on this date",
  "data": {
    "conflictingActivityId": 42,
    "conflictingActivityName": "Kiyomizu-dera",
    "conflictType": "NAME"
  }
}
```

`conflictType` is `NAME` or `START_TIME`. A client that does not read `data` is unaffected: the
status and the message carry the same meaning they did before.

Controllers should not create inconsistent custom error structures.

Application exceptions should be handled centrally through:

```text
GlobalExceptionHandler
```

---

## 9. HTTP Status Code Conventions

| Status | Usage |
| --- | --- |
| `200 OK` | Successful GET, PUT or normal operation |
| `201 Created` | Resource created successfully |
| `204 No Content` | Successful deletion where no response body is needed |
| `400 Bad Request` | Invalid request or validation failure |
| `401 Unauthorized` | Authentication is required or credentials are invalid |
| `403 Forbidden` | Authenticated user does not have permission |
| `404 Not Found` | Requested resource does not exist |
| `409 Conflict` | Duplicate resource or concurrency conflict |
| `500 Internal Server Error` | Unexpected server-side failure |
| `502 Bad Gateway` | External service returned an unusable failure |
| `503 Service Unavailable` | Required external service is temporarily unavailable |

`502` and `503` apply where the affected feature cannot be delivered without the external service. Where a module degrades gracefully instead, the failure is reported inside a `200 OK` response so that the rest of the view is not suppressed by the client's error handling. Weather does this; see Section 6.1 and Section 13.5.

---

## 10. Authentication and Authorization

Public endpoints include:

```text
POST /api/auth/register
POST /api/auth/login
```

All other user-specific and trip-specific endpoints require authentication unless explicitly documented otherwise.

The application uses session-based authentication.

After a successful login, the backend stores the authenticated user's ID in the HTTP session:

```text
authenticatedUserId
```

For subsequent authenticated requests, the client must send the session cookie issued by the backend.

> **CSRF protection:** Session-cookie authentication uses session-backed CSRF tokens. Before POST, PUT, PATCH or DELETE (including registration, login and logout), call `GET /api/auth/csrf` with cookies and send the returned `data.token` in the `X-CSRF-TOKEN` header. Missing or invalid tokens return 403 with `data.code = "CSRF_INVALID"`. Login clears the old token and logout invalidates the session. See [CSRF.md](CSRF.md) for the response and test workflow.

The backend uses the authenticated session to establish the current user's authentication context. User identity must not be accepted from client-supplied identifiers such as custom `X-User-Id` headers.

Unauthenticated access to protected API endpoints returns:

```text
401 Unauthorized
```

Authenticated users must only access trips they belong to.

Owner-only operations must verify that the authenticated user is the owner of the target trip.

Passwords must never be returned by an API.

Passwords must be stored using BCrypt hashing.

Authentication credentials must not be placed in URL query parameters.

---

## 11. Date and Time Formats

Dates use ISO 8601:

```text
YYYY-MM-DD
```

Example:

```text
2026-09-10
```

Date-time values should use ISO 8601 format:

```text
2026-09-10T14:30:00
```

The API must not use inconsistent formats such as:

```text
10/09/2026
09-10-2026
```

---

## 12. Null and Optional Fields

Required request fields must be validated by the backend.

Optional values may be omitted or represented as `null` when appropriate.

The meaning of an omitted field and a `null` field must not differ unless this is explicitly documented for that endpoint.

---

## 13. API Endpoint Catalogue

The following endpoint catalogue is the initial project-level contract.

Exact DTO fields may be refined when the database schema and module models are finalised.

### 13.1 Accounts

Owner: Jialin Zheng

#### Register

```text
POST /api/auth/register
```

Purpose: Create a new user account.

Request:

```text
RegisterRequest
```

Response:

```text
ApiResponse<UserResponse>
```

Relevant use case:

```text
UC-A1 Register
```

#### Log In

```text
POST /api/auth/login
```

Purpose: Authenticate a registered user.

Request:

```text
LoginRequest
```

Response:

```text
ApiResponse<AuthResponse>
```

Relevant use case:

```text
UC-A2 Log In
```

#### Current User

```text
GET /api/auth/me
```

Purpose: Return the authenticated user, so a client can restore a session it already holds
without asking for credentials again.

Response:

```text
ApiResponse<AuthResponse>
```

The same payload as logging in. Sent with `Cache-Control: no-store`, so a shared cache cannot
answer one member's request with another's identity. Returns `401` when there is no session.

#### Log Out

```text
POST /api/auth/logout
```

Purpose: Invalidate the session.

**This is the one endpoint that does not use the standard envelope of §7.** It answers `204 No
Content` with no body, because there is nothing to report and the session that would have carried
a message is the thing being destroyed. Also sent with `Cache-Control: no-store`.

Needs a CSRF token like any other state-changing request, and a session to end: without one the
call is answered `401` rather than treated as already logged out. See §10.

### 13.2 Trips

Owner: Jialin Zheng

#### Create Trip

```text
POST /api/trips
```

Purpose: Create a trip and make the authenticated user its owner.

Request:

```text
CreateTripRequest
```

Response:

```text
ApiResponse<TripResponse>
```

Relevant use case:

```text
UC-T1 Create Trip
```


The trip model follows the current database schema and includes a trip name, destination, start and end dates, group size, an optional group budget, and optional interests. The authenticated user is recorded as the trip creator.

The creator's `personalBudget` is provided during trip creation but is stored as membership-level data in `trip_members`, rather than as a field of the trip itself.


#### List User's Trips

```text
GET /api/trips
```

Purpose: Return only trips that the authenticated user belongs to.

Response:

```text
ApiResponse<List<TripResponse>>
```

Relevant use case:

```text
UC-T3 View Trip
```

#### View Trip

```text
GET /api/trips/{tripId}
```

Purpose: Open a specific shared trip workspace.

Response:

```text
ApiResponse<TripResponse>
```

Access is denied when the authenticated user is not a member of the trip.

#### List Trip Members

```text
GET /api/trips/{tripId}/members
```

Purpose: Return the current members of a trip, for any authenticated member of that trip.

Response:

```text
ApiResponse<array<TripMemberResponse>>
```

The owner is listed first, followed by the other members in the order they joined. Former members are not included.

A missing trip returns `404 Not Found`, and an authenticated user who is not a member of the trip receives `403 Forbidden`.

#### Create / Retrieve Invitation

```text
POST /api/trips/{tripId}/invitations
```

Purpose: Create or obtain a shareable invitation link. All authenticated trip members may use this endpoint. It returns the existing valid invitation when available, otherwise creates one. `data` contains `id`, `tripId`, `token`, `revoked`, `expiresAt` (nullable), and `createdAt`.

Creation is serialized per trip so simultaneous requests reuse the same valid invitation rather than creating additional links.

The frontend builds the join URL from its own origin and `/invitations/{token}`. It must not create invitations automatically when loading Trip Detail.

Relevant use case:

```text
UC-T2 Invite Member
```

#### Revoke Invitation

```text
DELETE /api/trips/{tripId}/invitations/{invitationId}
```

Purpose: Revoke an existing invitation. Only the trip owner may revoke; ordinary members receive 403. Revoking does not remove existing members.

Trip responses (create, list, detail) include `owner`: a boolean computed against the authenticated user. This supports frontend button visibility; backend authorization remains mandatory.

Owner-only access applies where required by the use case.

#### Preview Invitation

```text
GET /api/invitations/{token}
```

Purpose: Validate an invitation before joining and return the basic trip information required by the Join Trip flow.

Response:

```text
ApiResponse<InvitationPreviewResponse>
```

`InvitationPreviewResponse`:

```text
tripId: integer
name: string
destination: string
startDate: date
endDate: date
alreadyMember: boolean
```

Business rules:

- Authentication is required.
- This endpoint does not create or modify trip membership.
- If `alreadyMember` is `true`, the client may open the existing trip workspace directly.
- Invalid, revoked, or expired invitations return `404 Not Found`.
- Invalid invitations must not expose trip information.

Relevant use case:

```text
UC-T4 Join Trip
```

#### Join Trip

```text
POST /api/invitations/{token}/redeem
```

Purpose: Confirm joining a trip using a valid invitation and create the authenticated user's membership.

Request:

```text
RedeemInvitationRequest
```

`RedeemInvitationRequest`:

```text
personalBudget: number
```

Validation:

- `personalBudget` is required.
- `personalBudget` must be between `0` and `9999999999.99` and must use at most two decimal places.
- Membership is granted only after a personal budget has been provided.

Response:

```text
ApiResponse<TripResponse>
```

Business rules:

- Authentication is required.
- The invitation must be valid, not revoked, and not expired.
- A new member's supplied `personalBudget` is stored in `trip_members`.
- If the authenticated user is already a member, no duplicate membership is created.
- Redeeming an invitation must not overwrite an existing member's personal budget.
- Invalid, revoked, or expired invitations return `404 Not Found`.

Relevant use case:

```text
UC-T4 Join Trip
```


#### Remove Member

```text
DELETE /api/trips/{tripId}/members/{userId}
```

Purpose: Remove a member from a trip.

Relevant use case:

```text
UC-T5 Remove Member
```

Owner-only authorization applies.

Business rules:

- Only the trip owner may remove another member.
- The trip owner cannot be removed.
- Removal requires a zero `outstandingBalance` and no transfer involving the member awaiting
  confirmation or under dispute; otherwise the server returns `409` and keeps the membership.
- Existing activities, expenses and balances contributed by the removed member are retained.
- A removed member loses access to the trip.

#### Set or Replace the Cover Image

```text
POST /api/trips/{tripId}/cover
```

Purpose: Attach an image to a trip, or replace the one it has.

Request: `multipart/form-data` with a single part named `file`. This is the only endpoint in the
project that does not take JSON.

Response:

```text
ApiResponse<TripResponse>
```

The updated trip, with `hasCoverImage` true. The image bytes are not returned; the client fetches
them from the endpoint below.

Relevant use case:

```text
UC-T8 Set a Trip Cover Image
```

Business rules:

- Owner only. A member who is not the owner receives `403` (`AC-T41`).
- At most 2 MB, measured on the uploaded bytes. A larger file is refused with `400` stating the
  limit, and one over the servlet's own 10 MB ceiling is refused with `413` before the handler
  runs.
- JPEG or PNG only, decided by decoding the bytes rather than by the part's declared type. A
  format the decoder recognises but the rule does not — a GIF or a BMP — is refused with `400`
  like anything unreadable, so a client should not offer them.
- At most 25 million source pixels, refused with `400`. This is a decoding cost, independent of
  the 2 MB limit: a highly compressed image can be small as a file and very large once decoded.
- The stored image is re-encoded as JPEG with its longest side capped at 1200 px, so what is
  stored is not byte-identical to what was uploaded, and a PNG's transparency becomes white
  rather than being preserved. `UC-T8` A2: replacing an image discards the previous one rather
  than keeping a history.
- A refusal leaves any existing cover image in place (`UC-T8` E1).

#### Fetch the Cover Image

```text
GET /api/trips/{tripId}/cover
```

Purpose: Return the stored image itself.

**Returns the raw bytes, not the envelope of §7**, because the response is an image: `image/jpeg`
with an `ETag` and `Cache-Control: private, must-revalidate`. A request carrying a matching
`If-None-Match` is answered `304 Not Modified` with no body.

Business rules:

- Any member of the trip may fetch it; a non-member receives `403`.
- `404` when the trip does not exist, and `404` when it exists but has no cover image. A client
  that reads `hasCoverImage` from `TripResponse` first does not need to rely on the second.
- The `ETag` is derived from the image's own bytes, so it changes when the image is replaced and
  not when anything else about the trip changes.

#### Shared Trip Album

Recorded here as built and merged (PR #64, with title and date added in PR #63). Every endpoint
requires membership of the trip; a non-member receives `403`, and an unknown trip or image
`404`.

```text
GET    /api/trips/{tripId}/album
POST   /api/trips/{tripId}/album              multipart/form-data
GET    /api/trips/{tripId}/album/{imageId}
DELETE /api/trips/{tripId}/album/{imageId}
```

`GET /album` returns `ApiResponse<array<AlbumImageResponse>>`:

```text
id: integer
uploadedBy: integer
createdAt: datetime
canDelete: boolean        (true only for the member who added it)
caption: string | null
photoDate: date | null
```

`POST /album` takes the parts:

```text
file: image          (required; the same type and size rules as the cover image)
caption: string      (optional, at most 150 characters; blank is stored as none)
photoDate: date      (optional, ISO yyyy-MM-dd, within the trip's dates)
```

and returns `201 Created` with the new `AlbumImageResponse`. A caption over the limit, or a date
outside the trip, is `400` with the reason, and nothing is stored (`UC-T9` E3, `FR-T52`).

`GET /album/{imageId}` returns the image bytes rather than the envelope, with
`Cache-Control: private, no-store`.

`DELETE /album/{imageId}` returns `204`. Only the member who added the image may remove it;
anyone else, the owner included, receives `403` (`UC-T9` E2, `AC-T45`). The client offers the
control only where `canDelete` is true.

Relevant use case:

```text
UC-T9 Share a Trip Album
```

### 13.3 Itinerary

Owner: Shutong Cai

#### View Itinerary

```text
GET /api/trips/{tripId}/activities
```

Purpose: Retrieve all itinerary activities for the specified trip, ordered by activity date and sort order.

Response:

```text
ApiResponse<array<ActivityResponse>>
```

#### Add Activity

```text
POST /api/trips/{tripId}/activities
```

Request:

```text
CreateActivityRequest
```

Response:

```text
ApiResponse<ActivityResponse>
```

Relevant use case:

```text
UC-I1 Add Activity
```

Activity information includes a name, activity type, activity date, optional start time, location name, optional coordinates, and optional notes.

The activity date must fall within the trip period.

An activity may not share a name, compared without regard to case or surrounding spaces, or a start
time with another activity already on that day of the trip. Either clash returns `400 Bad Request`,
with `An activity with the same name already exists on this date` or `Another activity already uses
this start time on this date` respectively. Editing applies the same rule and does not compare an
activity against itself. Activities submitted without a start time are checked on name only.

#### Edit Activity

```text
PUT /api/trips/{tripId}/activities/{activityId}
```

Request:

```text
UpdateActivityRequest
```

The request must include the `version` previously received by the client.

If the submitted version is stale, the server returns:

```text
409 Conflict
```

Response:

```text
ApiResponse<ActivityResponse>
```

Relevant use cases:

```text
UC-I2 Edit Activity
UC-C1 Optimistic Concurrency Control for Itinerary Editing
```

#### Reorder Activities

```text
PUT /api/trips/{tripId}/activities/order
```

Request:

```text
ReorderActivitiesRequest
```

Request structure:

```text
orderedActivityIds: array<integer>
versions: object<activityId, integer>
```
The confirmed ordering must include every activity for the same day and its last received
version. Reordering activities from different days is not allowed. Omitting the `versions`
field returns `400 Bad Request`; an incomplete or stale versions map rejects the entire
reorder with `409 Conflict`.

Response:

```text
ApiResponse<array<ActivityResponse>>
```

Relevant use case:

```text
UC-I3 Reorder Activity
```

#### Delete Activity

```text
DELETE /api/trips/{tripId}/activities/{activityId}?version={version}
```

Query parameter:

```text
version: integer
```

Purpose: Delete an activity only if the submitted version matches the current stored version.

If the submitted version is stale, the server returns:

```text
409 Conflict
```

Response:

```text
ApiResponse<Void>
```

Relevant use cases:

```text
UC-I4 Delete Activity
UC-C1 Optimistic Concurrency Control for Itinerary Editing
```


### 13.4 Map

Owner: Junyang Chen

#### View Map Data

```text
GET /api/trips/{tripId}/map?date={date}
```

Query parameter:

```text
date: YYYY-MM-DD
```

Purpose: Retrieve location data required to display itinerary activities for the selected date on the map.

Response: `ApiResponse<MapDayResponse>`, where `MapDayResponse` contains `date` and
`activities: array<ActivityResponse>` in visit order. Activities without coordinates are
included so the interface can flag them while showing the remaining markers.

Relevant use case:

```text
UC-M1 View Daily Itinerary on Interactive Map
```

#### Search Places

```text
GET /api/places/search
```

Possible query parameter:

```text
?q=<searchTerm>
```

Relevant use case:

```text
UC-M2 Search Places and Autocomplete POI
```

The backend communicates with the external Map / POI service.
The search result is `ApiResponse<array<PlaceCandidate>>`; each candidate has `name`,
`description`, `latitude`, and `longitude`. An empty match is a successful empty array,
while a provider failure returns `503 Service Unavailable`. Results are cached for three
hours. `MAP_POI_BASE_URL` can override the default Photon endpoint.

#### POI Resolution and Caching

`UC-M3 Geocode and Cache POI Metadata` is a shared backend capability used by Map search and AI Draft.

It does not require a separate public frontend endpoint unless the team later identifies such a requirement.

The backend service is responsible for:

- resolving destination or search terms
- retrieving candidate places and coordinates
- caching valid POI data
- distinguishing no results from external-service failure

Relevant use case:

```text
UC-M3 Geocode and Cache POI Metadata
```

The detailed implementation and cache structure must be aligned with the Map and AI Draft owners.

Weather already resolves a destination to coordinates through the `GeocodingService` interface in Sprint 1, backed by its own implementation. If `UC-M3` delivers POI-based geocoding, it can supply an alternative implementation of that interface rather than a second resolution path. See `EXTERNAL-SERVICE-PATTERN.md`.

### 13.5 Weather

Owner: Molin Li

#### Check Weather

```text
GET /api/trips/{tripId}/weather
```

Response:

```text
ApiResponse<WeatherResponse>
```

Relevant use case:

```text
UC-W1 Check Weather
```

The backend derives destination and trip dates from the trip and communicates with the external Weather Service.

External-service failure must not prevent the itinerary itself from being displayed.

A missing trip returns `404 Not Found`, and an authenticated user who is not a member of the trip receives `403 Forbidden`.

Weather-provider failures and unavailable forecast data are represented inside `WeatherResponse.status` and still return `200 OK`, because weather is supplementary and must not prevent the itinerary from loading.

### 13.6 AI Draft

Owner: Molin Li

Both endpoints are recorded here as built and merged. The paths lost the `/ai` segment during
implementation — they are `/draft` and `/draft/accept` — and the response types were named
`DraftProposalResponse` and `ActivityResponse[]` rather than the `DraftItineraryResponse` this
section first predicted. The contract has been corrected to the served shapes rather than the
other way round: the endpoints are in production behind the trip workspace, and renaming a live
path to recover a prefix would cost a frontend change for nothing a member can see.

#### Generate Draft Itinerary

```text
POST /api/trips/{tripId}/draft
```

Purpose: Propose activities for a trip without writing anything to the shared itinerary.

Request:

```text
GenerateDraftRequest
```

```text
brief: string | null                  (at most 1000 characters)
recommendationContext: string | null  (at most 6000 characters)
```

The body is optional in full: a request with no body at all is a draft without a brief
(`UC-D1` A1). `recommendationContext` is sent only when the trip was just created from a
recommended destination (`UC-D1` A6); it carries that recommendation's day-by-day outline and
cost assumptions, which the draft treats as preferences and never as authority over the trip's
destination, dates or coordinates (`FR-D12`). `POST` rather than `GET` because generating spends provider quota and is neither
safe nor idempotent. Regenerating (`A3`) is this same request again, so it has no endpoint of its
own, and discarding a proposal (`A4`) is simply not sending the next one.

Response:

```text
ApiResponse<DraftProposalResponse>
```

```text
itineraryVersion: string
activities: array of ProposedActivity
```

`ProposedActivity`, which is also the shape sent back on acceptance:

```text
activityDate: date       (required)
startTime: time | null
name: string             (required)
activityType: string     (required)
locationName: string     (required)
latitude: number | null
longitude: number | null
notes: string | null
```

`name` and `notes` never carry the numbers the prompt gives places (`[13]`), and are written in
English with a place's own name kept as supplied (`FR-D15`). For a regional plan (`UC-D1` A7),
`notes` ends with the driving assumption and the estimated drive from the previous stop.

Nothing is stored. The proposal is not visible to other members and the server keeps no copy of
it; the client holds it until the member accepts (`FR-D3`).

Coordinates come from the retrieved place data and never from the model's answer (`FR-D2`). A
model will give a plausible latitude for a place that is not there, and a proposal carrying one
would put a pin in the sea.

A provider that cannot be reached, and one whose answer cannot be read, are answered the same
way:

```text
503 Service Unavailable
```

with the message *"Drafting is temporarily unavailable. You can still edit the itinerary
yourself."* One outcome covers `UC-D1` E1, E2 and E3 because the member is in the same position
in all three — nothing was written, and manual editing is still there.

The other refusals are not temporary, so they are not `503`:

```text
400 Bad Request           the trip spans more than 14 days
422 Unprocessable Entity  the destination identifies no city, or more than one (UC-D1 E5)
422 Unprocessable Entity  no places were found for a destination the provider does not know
422 Unprocessable Entity  the proposal failed a check (UC-D1 E6): fewer than two places that
                          distinguish the destination could be verified, the proposal left
                          them out, a draft from a recommendation left a day uncovered, or a
                          regional plan exceeded its driving limits
```

Each `422` names what failed and, where retrying can help, says so; none of them writes
anything. A `422` for the destination tells the member to choose it from the destination
search, which only the owner can then do (`FR-T51`).

Relevant use case:

```text
UC-D1 Generate Draft Itinerary
```

#### Accept AI Draft

```text
POST /api/trips/{tripId}/draft/accept
```

Purpose: Write the activities the member chose into the shared itinerary.

Request:

```text
AcceptDraftRequest
```

```text
itineraryVersion: string               (required; the marker the proposal carried)
activities: array of ProposedActivity  (at least one)
```

The accepted list may be a subset of what was proposed (`FR-D5`). The same `ProposedActivity`
shape goes back in, so what is written is demonstrably what was previewed.

Response:

```text
201 Created
ApiResponse<ActivityResponse[]>
```

The created activities exactly as the itinerary endpoints return them, ids included, so a client
does not have to re-read the itinerary to show what it just added.

Business rules:

- Each accepted activity is created through the same path as a hand-entered one, so the same
  rules apply: the date must fall inside the trip, and two activities on one day may not share a
  name or a start time (`FR-I14`, decision 32). A violation is `400` and names the clash.
- Every field is validated on the way in. Accepting a draft is not a way past the checks the
  manual form applies.
- `itineraryVersion` is checked before anything is written. If another member changed the
  itinerary while the proposal was being read, or the owner changed the trip's destination,
  the whole acceptance is rejected with `409 Conflict` and nothing is created (`FR-D10`). The
  marker covers the destination's identity as well as the activities for that reason: a
  proposal built for one city must not be accepted into a trip that is now somewhere else
  (`AC-D20`).
- Accepting adds. It never replaces or removes an existing activity (`FR-D6`).

Relevant use cases:

```text
UC-D1 Generate Draft Itinerary
UC-C1 Optimistic Concurrency Control for Itinerary Editing
```


### 13.7 AI Review

Owner: Molin Li

Recorded here as built and merged. Two names in the first edition of this section were never
served: the path lost its `/ai` segment, as the draft endpoints did, and the response type is
`ReviewReportResponse` rather than `ItineraryReviewResponse`. The contract has been corrected to
the served shapes.

#### Review Itinerary

```text
POST /api/trips/{tripId}/review
```

Purpose: report the problems in a trip's existing itinerary. Nothing is written, in this request
or ever — `AC-R2` is satisfied by there being no write path rather than by a rule not to take one.

Request: no body.

`POST` despite the review changing nothing: a safe-looking endpoint gets prefetched, retried and
fired again by a double render, and this one spends provider quota and takes the better part of
twenty seconds. Asking again after an edit is this same request repeated, so re-review needs no
endpoint of its own.

Response:

```text
ApiResponse<ReviewReportResponse>
```

```text
outcome: FINDINGS | SOUND | NOTHING_TO_REVIEW
itineraryVersion: string
findings: array of ReviewFinding
weatherAssessed: boolean
datesWithoutForecast: array of date
activitiesNotAssessed: array of integer
```

`ReviewFinding`:

```text
date: date                       (required)
category: TRAVEL_TIME | OVERLOADED_DAY | EMPTY_DAY | WEATHER
summary: string
activityIds: array of integer
```

`outcome` is carried explicitly rather than inferred from an empty `findings` array, because
"nothing is wrong" and "there was nothing to look at" are different answers and a client should
not have to guess which one an empty array meant. `NOTHING_TO_REVIEW` is `AC-R7`: the itinerary
has no activities and the LLM Service was not called.

`date` on a finding is never null — `AC-R1` requires every finding to name the day it affects, so
a finding that cannot be tied to one is dropped rather than shown without one. `activityIds` are
real activity ids: the model answers with the position numbers the prompt gave it and they are
translated back here, so a finding can only ever point at an activity that exists. The array is
empty for a finding about a day rather than about activities, such as an empty day.

`weatherAssessed` is `false` when the Weather Service could not be reached at all (`E3`); the
review still ran on distance and scheduling grounds. `datesWithoutForecast` is empty in that
case, because the report says so once rather than listing every date of the trip (`AC-R5`).
`activitiesNotAssessed` names the activities with no coordinates, which no distance could be
measured against — the counterpart of `datesWithoutForecast`, for the same reason: a member told
their itinerary looks sound is entitled to know what was not checked.

`itineraryVersion` is **returned but not read by our own client**. Here it describes the
activities alone: a digest over every activity's id and version. It is **not** the value a draft
proposal carries, even for the same itinerary. A draft's marker also covers the trip's chosen
destination, prefixing its provider id and coordinates when the trip has a
`destinationLocation` (§13.6), so the two agree only for a trip with no chosen city. And unlike in
`UC-D1`, where the marker is sent back on accept and decides `FR-D10`'s conflict check, here it
is descriptive.
The review panel computes its own marker from the activity ids and versions it already holds and
compares that, rather than reproducing a SHA-256 in JavaScript and committing two implementations
of one marker to agreeing forever. The field is for a reader that is not that panel: a report is
about one state of a shared itinerary, and without it a report that is kept, logged or fetched by
another client has nothing saying which state it describes.

Failures:

```text
400 Bad Request          the itinerary spans more days than a review covers (UC-R1 E5)
503 Service Unavailable  the LLM Service is unavailable, timed out, or returned a response
                         that could not be read as a review (UC-R1 E1, E2)
```

A `503` carries the message `Review is temporarily unavailable. Your itinerary is unchanged and
still editable.` A review whose every finding was discarded for naming a day or an activity the
itinerary does not have is a `503` as well, not a `SOUND` report (`AC-R10`).

At most twenty findings are returned (`AC-R9`), and a review covers at most thirty days
(`AC-R8`).

AI Review is a should-have requirement, and is built.

### 13.8 Expenses

Owner: Yashi Zhu

#### Record Expense

```text
POST /api/trips/{tripId}/expenses
```

Request:

```text
RecordExpenseRequest
```

Response:

```text
ApiResponse<ExpenseResponse>
```

Relevant use case:

```text
UC-E1 Record Expense
```

An expense records an amount, a description, a category, a payer and the participants who share it. It may optionally be associated with an activity.

A successful record returns `201 Created`. A missing trip returns `404 Not Found`, and an authenticated user who is not a member of the trip receives `403 Forbidden`. Validation failures, including a malformed amount, return `400 Bad Request` and record nothing.

When recording takes total spending past the group budget, the expense is still recorded and `budgetExceeded` is `true` (`FR-E7`).

#### List Expenses

```text
GET /api/trips/{tripId}/expenses
```

Purpose: Retrieve recorded expenses for the trip, most recent first.

Response:

```text
ApiResponse<array<ExpenseResponse>>
```

#### View Balances

```text
GET /api/trips/{tripId}/balances
```

Purpose: Retrieve each member's running balance across all recorded expenses.

Response:

```text
ApiResponse<array<BalanceResponse>>
```

The list contains every current member of the trip, including members with no expenses, and any former member who paid or shared a recorded expense (`FR-E15`). Entries are ordered by user ID.

Relevant use cases:

```text
UC-E1 Record Expense
UC-E2 Calculate Share
```

#### Expense Share Calculation

`UC-E2 Calculate Share` is an internal backend capability invoked when an expense is recorded.

It has no endpoint of its own. The shares it produces are returned in `ExpenseResponse.shares`, and the resulting balances are available through `View Balances`.

When an expense is successfully recorded, the backend is responsible for:

- calculating each participant's share
- ensuring that all calculated shares account for the full expense amount
- updating each participant's running balance
- making the updated balance information available to the trip

The amount is divided evenly in cents (`FR-E2`). Any cents left over are assigned one each to the participants with the lowest user IDs, so the shares always add up to the full amount and the result does not depend on the order in which participants were submitted.

Example: `100.00` shared by users `3`, `5` and `7` gives `33.34`, `33.33` and `33.33` respectively.

Relevant use case:

```text
UC-E2 Calculate Share
```

### 13.9 Budget

Owner: Yashi Zhu

#### View Budget Summary

```text
GET /api/trips/{tripId}/budget
```

Response:

```text
ApiResponse<BudgetResponse>
```

Relevant use case:

```text
UC-B1 View Budget Summary
```

Response:

```text
ApiResponse<BudgetResponse>
```

The summary covers two independent levels, as defined in `Requirements-Specification.md` §9:

- the **group budget**: the trip's agreed total, the amount spent, what remains, and spending in each category against that category's allocation
- each member's **personal budget**: their own share of the spending, what remains of their personal budget, and what they have paid on the group's behalf

Presenting the summary modifies nothing (`FR-B5`).

A missing trip returns `404 Not Found`, and an authenticated user who is not a member of the trip receives `403 Forbidden`.

#### Revise your own personal budget

```text
PUT /api/trips/{tripId}/budget/personal
```

```json
{
  "personalBudget": 1200.00
}
```

The member is taken from the session. There is no path to anyone else's figure
and no request field that names one (`FR-B12`).

- 200: `ApiResponse<BudgetResponse>` — the refreshed summary, so the caller
  does not need a second request to learn what is now left of their budget.
- 400: `personalBudget` missing, negative, over `9999999999.99`, or carrying
  more than two decimal places. The same bounds as creating or joining a trip.
- 401: unauthenticated.
- 403: the caller is not a member of this trip.
- 404: the trip does not exist.

This writes one column of one `trip_members` row. Expenses, expense splits and
the balances between members are untouched (`FR-B13`): a personal budget is
read in one place only, where it produces "remaining" and "exceeded", so
raising it cannot write off a debt and lowering it cannot create one.

### 13.10 Concurrency

Owner: Junyang Chen

Concurrency behaviour is defined in Section 15.

`POST /api/trips/{tripId}/presence?since={revision}` is the itinerary heartbeat. It
returns `ApiResponse<PresenceResponse>` with the current revision, other active members,
and whether another member committed a change after `since`. The first heartbeat omits
`since`; the client repeats it every ten seconds. `DELETE /api/trips/{tripId}/presence`
withdraws the caller when they leave. A missing heartbeat expires after thirty seconds.
Presence is kept in memory on the running application server and is independent of the
database version checks.

Relevant use cases:

```text
UC-C1 Optimistic Concurrency Control for Itinerary Editing
UC-C2 Conflict Resolution UI
UC-C3 Real-Time Edit Presence & Notification Badge
```
---

## 14. Search and Query Parameters

Query parameters should be used for search, filtering and optional view configuration.

Example:

```text
GET /api/places/search?q=Opera%20House
```

Parameter names use camelCase.

Avoid placing sensitive information in query parameters.

---

## 15. Concurrency

Updates that may conflict with another user's changes must detect stale data rather than silently overwrite newer changes.

A concurrency conflict should return:

```text
409 Conflict
```

Example error:

```json
{
  "success": false,
  "message": "Activity 42 was modified by another user",
  "data": null
}
```

### 15.1 Version Marker

Optimistic concurrency control is applied only to itinerary operations that currently support version checking.

The version field is named:

```text
version
```

Responses for versioned mutable itinerary resources must include the current `version`.

For operations that perform version checking, clients must submit the version they last received.

For Update Activity, `version` is included in `UpdateActivityRequest`.

For Delete Activity, `version` is supplied as a query parameter because the endpoint does not use a request body.

If the submitted version does not match the current stored version, the operation is rejected with:

```text
409 Conflict
```

Reorder Activity submits a `versions` map alongside `orderedActivityIds`. Every activity
in the day is checked before any new order is stored. Omitting the map is a malformed request
and returns `400 Bad Request`; an incomplete or stale marker rejects the whole operation with
`409 Conflict`.

**`itineraryVersion` is a different marker from this one and the two should not be confused.**
`version` belongs to one activity; `itineraryVersion` describes the itinerary as a whole and is
used by drafting (§13.6), because a proposal only adds and so has no activity of its own to
version. It is opaque: a short digest over every activity's id and version, prefixed, for a trip
with a chosen destination, by that destination's provider id and coordinates, so that a proposal
built for one city is not accepted after the destination changes. A client returns it unchanged
rather than reading anything out of it, and must not compare it with the activity-only marker a
review report carries (§13.7). A stale one is rejected with `409
Conflict` in the same way.

Relevant use case:

```text
UC-C1 Optimistic Concurrency Control for Itinerary Editing
```


### 15.2 Conflict Recovery

A concurrency conflict response must provide enough information for the frontend to identify the affected resource and retrieve the latest stored version.

The frontend must not silently overwrite the newer server state.

Relevant use cases:

```text
UC-C1 Optimistic Concurrency Control for Itinerary Editing
UC-C2 Conflict Resolution UI
```

### 15.3 Presence and Change Notifications

The project includes real-time itinerary presence and change notification behaviour.

Relevant use case:

```text
UC-C3 Real-Time Edit Presence & Notification Badge
```

The transport mechanism is not yet fixed and may use polling, Server-Sent Events, or WebSocket.

The selected mechanism must be agreed with the Concurrency and frontend owner before implementation.
---

## 16. External Services

The frontend must not directly call:

- Map / POI Service
- Weather Service
- LLM Service

All external service requests go through the Spring Boot backend.

API keys must remain server-side.

External-service failures must use consistent handling and should degrade gracefully when the affected feature is non-critical.

The external-service calling pattern is defined separately by the responsible Infrastructure task, and is documented in:

```text
docs/EXTERNAL-SERVICE-PATTERN.md
```

---

## 17. Controller Naming

Spring Boot controllers should use:

```text
<Resource>Controller
```

Examples:

```text
AuthController
TripController
ActivityController
WeatherController
MapController
AiController
ExpenseController
BudgetController
```

---

## 18. Service Naming

Service classes should use:

```text
<Resource>Service
```

Examples:

```text
AuthService
TripService
ActivityService
WeatherService
ExpenseService
```

---

## 19. Repository Naming

Spring Data repositories should use:

```text
<Resource>Repository
```

Examples:

```text
UserRepository
TripRepository
ActivityRepository
ExpenseRepository
```

---

## 20. Package Structure

Backend application code follows the agreed package structure:

```text
controller/
service/
repository/
model/
dto/
config/
exception/
```

Responsibilities:

| Package | Responsibility |
| --- | --- |
| `controller` | HTTP endpoints and request handling |
| `service` | Business logic |
| `repository` | Database access |
| `model` | JPA entities and domain models |
| `dto` | Request and response DTOs |
| `config` | Spring and security configuration |
| `exception` | Application and global exception handling |

DTOs that map an external provider's payload rather than this project's own API are placed under `dto/external/`, so that a change of provider is contained to that package.

---

## 21. Open Items

The following items remain to be confirmed with the relevant module owners before the API contract is considered final:

- pagination requirements
- invitation token representation
- Map / POI search parameters
- detailed AI Review finding structure

These items should be updated in this document once their corresponding module implementation or interface design is confirmed.

Closed since this list was written: the **AI Draft response structure** is in §13.6, taken from
the merged endpoint rather than predicted; **category allocations at trip creation** are
documented at the end of this document and carried by `TripResponse.budgetAllocations` (§6.1).

---

## 21a. Settlement transfer states (`UC-E3`)

A settlement transfer is returned with `id`, `payerId`, `recipientId`, `amount`, `status`,
`sentAt` and `receivedAt`. `status` is one of `PROPOSED`, `PENDING` or `SETTLED`.

**There is no `DISPUTED` status, and a disputed transfer is not a fourth state.** `AC-E13` says a
disputed transfer *returns to proposed*, and the money returns to the outstanding balances with
the payer's claim to have sent it kept on the record. A client therefore recognises one as:

```
status == "PROPOSED" && sentAt != null
```

A proposal nobody has acted on has `sentAt == null`. The distinction matters beyond display: a
transfer with `sentAt` set is not replaced when the settlement view recomputes its proposals,
because a party has already acted on it.

Rejected: adding a `DISPUTED` status. The use case's own state model has three states and `A4`
describes a return to an existing one, so a fourth would be a requirements change before it was a
schema one.

**A withdrawn claim clears `sentAt`, so a withdrawn transfer is indistinguishable from a fresh
proposal — deliberately, because that is what it is** (`AC-E16`). A client should not keep its own
record of a claim it has seen in order to tell them apart: once the payer has withdrawn it, there
is no claim, and a transfer with `sentAt == null` is available to the recomputation again. What
does not change is the amount, which stays in the outstanding balances; a withdrawal says the
money did not move, not that the debt is gone.

So the three statuses carry five situations a client can distinguish, and all of them from these
two fields:

| `status` | `sentAt` | What it is | Who can act next |
| --- | --- | --- | --- |
| `PROPOSED` | `null` | A proposal nobody has acted on, or one whose claim was withdrawn | the payer, by marking it sent |
| `PROPOSED` | set | Disputed: sent once, and the recipient says it has not arrived | the recipient, by confirming; the payer, by marking it sent again or by withdrawing |
| `PENDING` | set | The payer has claimed it; the recipient has not answered | the recipient, by confirming or disputing; the payer, by withdrawing |
| `SETTLED` | set | Confirmed received; out of the outstanding balances | nobody — settled is final |
| `SETTLED` | `null` | Does not occur | — |

---

## 21b. Settlement endpoints (`UC-E3`)

**All five are served.** `/withdraw` and confirming a disputed transfer arrived with PR #59;
earlier copies of this section described them as not yet mapped. A client talking to a backend
from before that merge gets `404` from `/withdraw`, and `409` with "This transfer has not been
marked as sent yet" from `/confirm` on any transfer at `PROPOSED`, disputed or not.

All five are under `/api/trips/{tripId}/settlement` and all require trip membership. Each of the
four actions returns the single transfer it changed, in the shape §21a describes; `GET` returns
the whole settlement. Every response uses the standard envelope (§2).

| Method | Path | Who may call it | What it does |
| --- | --- | --- | --- |
| `GET` | `/settlement` | any member | Returns each member's net position and the current proposed transfers (`AC-E7`) |
| `POST` | `/settlement/transfers/{id}/sent` | the payer only | Marks a proposal as sent; the transfer becomes `PENDING` and the amount stays in the balances (`AC-E8`). Also accepts a disputed transfer, which returns to `PENDING` with `sentAt` set to the new claim's time |
| `POST` | `/settlement/transfers/{id}/confirm` | the recipient only | Confirms the money arrived; the transfer becomes `SETTLED` and leaves the balances (`AC-E11`). Accepts a transfer the recipient had disputed, which is at `PROPOSED` with `sentAt` set (`AC-E15`) |
| `POST` | `/settlement/transfers/{id}/dispute` | the recipient only | States the money has not arrived; a `PENDING` transfer returns to `PROPOSED` with `sentAt` kept (`AC-E13`) |
| `POST` | `/settlement/transfers/{id}/withdraw` | the payer only | Withdraws the payer's own claim; the transfer returns to `PROPOSED` and `sentAt` is cleared, with the amount still in the balances (`AC-E16`) |

`GET /settlement` returns:

```text
nothingToSettle: boolean
members: array<{ userId: integer, displayName: string, outstandingBalance: number }>
transfers: array<SettlementTransferResponse>
```

`nothingToSettle` is true when every member is already square, and the UI shows that instead of a
transfer list (`AC-E9`); `transfers` is then empty of proposals, because a proposal nobody acted
on no longer applies once the balance behind it is gone.

**This field was renamed, and a client written against the old name must change.** Until
PR #59 it was `members[].netBalance`; it is now `members[].outstandingBalance`. The value did not
change — only the name did. Code still reading `netBalance` here reads nothing at all and will
show an empty or zero position rather than failing loudly, so the field access has to be updated
rather than left to break visibly.

**Why the name moved.** The figure is computed with the settled transfers already taken off, so it
is the same measure §6 calls `outstandingBalance`. It was never
`BalanceResponse.netBalance`, which is the expense ledger alone; the two are equal until something
settles and then they are not. One name covering both measures was a trap for anyone reading both
endpoints, and renaming this one was the cheaper correction: at the time of the rename no client in
`frontend/src` called `GET /settlement`, so the break cost nothing then and would have cost
something later. The settlement page PR #65 added is now its client, and it reads
`members[].outstandingBalance`.

None of the four actions takes a request body: the actor is the session and the transfer is the
path. They are not idempotent in the HTTP sense — repeating one on a transfer that has already
moved is refused rather than ignored, so that a double click cannot settle something twice
(`UC-E3` E2).

Failures, all with the envelope's `success: false` and a message naming the reason:

| Status | When |
| --- | --- |
| `409` | The transfer is not in a state the action applies to: confirming one nobody has sent, disputing one that is not `PENDING`, withdrawing one with no claim on it, or acting on a `SETTLED` transfer |
| `403` | The caller is not a member of the trip, or is a member but not the party entitled to this action (`AC-E12`) |
| `404` | No such trip, no such transfer, or the transfer belongs to another trip |

**`409` and not `400`, because the request is not malformed — the transfer has moved.** A client
that sees one has not sent something wrong; it is holding a settlement that is out of date,
usually because another member acted first. The thing to do with a `409` is therefore to re-read
`GET /settlement` and show the member what the transfer is now, not to correct the request. This
is the status `InvalidSettlementActionException` is mapped to and the one the backend tests
assert; nothing in this group of endpoints returns `400`.

A transfer id is only ever valid within its own trip: the path's `tripId` is checked against the
transfer, so a member of one trip cannot act on another trip's transfer by guessing an id.

---

## 22. Team Review

Before INFRA-3 is marked complete:

- all module owners should review this document
- endpoint naming conflicts should be resolved
- frontend HTTP client usage should be checked against this contract
- database-dependent DTO fields should be aligned with the agreed schema
- any agreed changes should be committed to this document

This API contract is the shared reference for all frontend-backend communication in the project.

### Create Trip: category budget allocations (FR-T26)

`POST /api/trips` accepts optional `budgetAllocations`, an object whose keys are the exact FR-E16 labels (`Transport`, `Accommodation`, `Food & Dining`, `Activities`, `Shopping`) and whose values are non-negative amounts with up to two decimal places, at most 9999999999.99. Example:

```json
{
  "name": "Sydney weekend",
  "destination": "Sydney",
  "startDate": "2026-10-01",
  "endDate": "2026-10-05",
  "groupSize": 3,
  "groupBudget": 1000,
  "personalBudget": 250,
  "budgetAllocations": {
    "Transport": 100.25,
    "Accommodation": 500,
    "Food & Dining": 150
  }
}
```

Omitted, null or empty allocations mean no allocation rows. A blank category field is omitted, while an explicit zero is persisted as zero. Nonempty allocations require a group budget. Unknown category labels, null/negative/over-precision/out-of-range amounts and sums above the group budget produce HTTP 400. Group budget also observes DECIMAL(12,2) precision. The new implementation convention allows partial allocation (sum below group budget); FR-T26 itself does not prescribe an exact-sum rule.

Trip, owner membership and category allocations are written in one transaction. The owner's personal budget remains independent. Create, list and detail responses include `budgetAllocations`; legacy trips return an empty object. Existing trip membership checks apply before returning a trip's allocations. The list endpoint fetches allocations in a batch.

The Budget owner can consume the response field or `BudgetAllocationRepository.findByTripId`. This change covers creation and storage, not the UC-B1 spending summary or overrun calculations.

### SCRUM-108 — Remove member

The existing `GET /api/trips/{tripId}/members` remains unchanged.

**GET /api/trips/{tripId}/members/{memberId}/removal-preview**

Owner only. Returns an `ApiResponse<BalanceResponse>` with `userId`,
`totalPaid`, `totalShare`, `netBalance` and `outstandingBalance`. Reading this
endpoint does not change membership. A positive balance means the member is
owed money; negative means they owe the group.

**The figure that decides a removal is `outstandingBalance`, not `netBalance`.** The two differ as
soon as anything has been settled through `UC-E3` (see `BalanceResponse` in §6). `netBalance` is
what the expense ledger records; settlement does not change it. `outstandingBalance` is what
is still owed after settled transfers are applied. A member can therefore have a non-zero
`netBalance` and a zero `outstandingBalance`. Removal also requires that no transfer involving
the member is awaiting confirmation or under dispute; a zero outstanding balance alone is
not sufficient.

**DELETE /api/trips/{tripId}/members/{memberId}**

Owner only; the owner cannot remove themselves. No request body.

- 204: membership removed; activity and expense records are retained.
- 401: unauthenticated.
- 403: caller is not the owner, or target is the owner.
- 404: trip or current target membership does not exist.
- 409: the member is not finished with the trip's money. Either their
  `outstandingBalance` is not zero, or they are party to a transfer that is
  awaiting confirmation (`PENDING`) or under dispute (`PROPOSED` carrying a
  `sentAt`). The message says which, and names the amount. Finish it through
  `UC-E3` — confirm it, or have the payer withdraw the claim — then remove
  them.

  The second condition is not implied by the first. A member who marked a
  transfer sent, and whom a later expense then left owed the same amount,
  reads as a zero balance with that transfer still open.

The server recomputes the balance on every attempt, so the preview is advice
to the owner rather than a figure the client asserts back — an expense
recorded between the preview and the removal counts. The UI shows the
outstanding amount and disables the confirm button rather than offering a way
past it. Removal is not restricted by trip dates. Balances reuse
`ExpenseService.getBalances` rather than a separate removal ledger.


### SCRUM-152 — Leave trip

**GET /api/trips/{tripId}/membership/leave-preview**

Authenticated non-owner members only. Returns an
`ApiResponse<BalanceResponse>` for the caller with `userId`, `totalPaid`,
`totalShare`, `netBalance` and `outstandingBalance`. This read does not change
membership. Positive balance means the caller is owed money; negative means
they owe money.

Leaving requires a zero `outstandingBalance` and no transfer involving the caller awaiting
confirmation or under dispute, on the same terms as removal.

**DELETE /api/trips/{tripId}/membership**

Leaves the trip as the authenticated caller. No target user ID is accepted, and
no request body.

- 204: caller's membership deleted. Activities, expenses, splits and the trip's
  spending totals remain; other members are unaffected.
- 401: unauthenticated.
- 403: the trip owner cannot leave, including through a direct API request.
- 404: trip or caller's membership no longer exists.
- 409: the caller is not finished with the trip's money — a non-zero
  `outstandingBalance`, or a transfer of theirs awaiting confirmation or under
  dispute, on the same terms as removal above. Finish it, then leave.

Leaving is held to the same rule as removal on purpose: if it were the looser
of the two, a member who owed money and could not be removed could let
themselves out instead. Preview has the same 401/403/404 rules. The client
shows the outstanding amount and disables the confirm button. Cancelling makes
no DELETE request. On success or 404 it returns to My Trips with a status
message. The trip is absent from the departed member's list and trip access is
denied. Leaving has no date restriction, and a valid invitation permits joining
again.

Balances reuse `ExpenseService.getBalances`, including former members' expense
history, and reflect what settlement has already cleared. Removal and voluntary
departure acquire the shared trip lock before rechecking the current outstanding
balance and unfinished transfers, and retain it through membership deletion.
These checks and deletion are serialized with expense recording and settlement
updates for the same trip. Preview responses remain advisory; a successful
preview does not reserve permission to remove or leave.

### Required query parameters

Authenticated requests missing a required query parameter return HTTP `400` with the standard error envelope and message `Missing required request parameter: <name>`. This includes `date` for `GET /api/trips/{tripId}/map` and `q` for `GET /api/places/search`.


## Destination recommendation (UC-T10)

Authenticated, session-based endpoints; POST requires the shared CSRF token.

- `GET /api/destinations/recommendations/status`: data `{ available, message }`.
  Available indicates configuration, not a live provider health check.
- `POST /api/destinations/recommendations`: request `{ departure, groupSize,
  startDate, endDate, budget, country, currency }`. Country may be null; currency
  is AUD and budget is the total for all travellers.
- Success: data `{ options }` containing exactly three `{ destination, reason,
  budgetMin, budgetMax, currency, route }` objects. Route is a short string list,
  not persisted itinerary activities. Estimates are total group costs, not quotes.
- Errors: 400 invalid brief/country; 401 unauthenticated; 403 invalid CSRF;
  422 no three feasible options returned; 429 generation limit; 502 invalid or
  geographically unverified model output; 503 unavailable; 504 provider timeout.
- Choosing an option uses the existing `POST /api/trips`, with the user's original
  dates, group size and budgets. Generation creates no trip or stored draft.



## Account settings extension

All endpoints below require authentication. Identity is always the current
session user. Writes use the shared CSRF mechanism. The response `currency` is always `"AUD"`, the application currency. It is not a stored or editable per-account setting and is retained for response compatibility.

| Method | Path | Request | Response |
| --- | --- | --- | --- |
| GET | `/api/account` | — | ApiResponse with `id`, `email`, `displayName`, `departureCity`, `interests` (array), `currency`, `hasAvatar` |
| PUT | `/api/account` | `{ "displayName": "Jialin", "departureCity": "Sydney, Australia", "interests": ["Food"] }` | Same account response |
| POST | `/api/account/avatar` | Multipart `file`, JPEG/PNG up to 2 MiB | 204 |
| GET | `/api/account/avatar` | — | Current user's JPEG, `Cache-Control: no-store`; 404 if unset |
| DELETE | `/api/account/avatar` | — | 204 |
| POST | `/api/account/password` | `{ "currentPassword": "...", "newPassword": "...", "confirmPassword": "..." }` | 204; current session invalidated and prior sessions revoked on their next request |

`PUT /account` does not change email or password. Unsupported interests, blank
names, oversized fields, invalid images, an incorrect current password, password
reuse or mismatched confirmation return 400 through the existing ApiResponse
error envelope. Missing authentication returns 401; missing/invalid CSRF returns
403. The existing multipart transport limit is handled by the shared oversized
upload handler. GET/PUT account responses are `no-store`.

Login and `/api/auth/me` now additionally expose `hasAvatar`; they never expose
`authVersion` or `passwordHash`. Photo updates are saved independently of profile
fields.


### UC-T10 daily recommendation extension

`POST /api/destinations/recommendations`: maximum 14 inclusive travel days. Existing Option
fields remain; add `days: [{day, summary}]` (one per requested day, ordered from 1) and
`costs: [{category, min, max, basis}]` (five whole-group AUD estimates, categories
RETURN_TRANSPORT / ACCOMMODATION / MEALS / LOCAL_TRANSPORT / ACTIVITIES).
`budgetMin` and `budgetMax` are backend-computed category sums, not independent LLM totals.
No real-time price guarantee. Existing invalid-response 502 and no-match 422 apply.

`POST /api/trips/{tripId}/draft` accepts optional `recommendationContext` (max 6000 chars)
in addition to existing optional `brief` (max 1000). Context is advisory, not authority for
trip fields or coordinates. Recommendation-origin drafts must contain at least one grounded
activity per trip day or return the existing drafting failure. Generation never writes activities.
Creation/generation/acceptance remain separate requests; retrying generation reuses the trip ID.

## Destination identity extension

Authenticated `GET /api/destinations/cities?q=Sydney&country=AU` returns the standard `ApiResponse` with an array of city identities (country filter optional). Each identity is `{name, region, countryCode, latitude, longitude, providerId}`; provider IDs are GeoNames IDs returned by Open-Meteo.

`POST /api/trips` accepts optional `destinationLocation` with that shape; trip responses and recommendation options expose it. Server verification resolves the provider ID and replaces client-supplied region/coordinates. The canonical display label is city, region, country. Existing requests without it remain valid.

Owner-only `PUT /api/trips/{tripId}/destination` requires CSRF and the same identity object. Returns its verified value in `data`. Invalid fields: 400; unauthenticated: 401; non-owner: 403; missing trip: 404; unknown/ambiguous city identity: 422; provider failure: 503. No activities or budgets are changed. Saved draft previews become stale if the destination identity changes (acceptance returns 409).




## Explore budget alternatives — revised acceptance rule

This rule supersedes earlier statements that every recommendation must fit the
group budget or that over-budget estimates are rejected/re-generated.

Return exactly three distinct, verified destinations with complete daily outlines
and all five cost categories. Prefer realistic options within the group budget;
when fewer than three can be proposed, include the closest realistic over-budget
alternatives among the generated candidates. Do not claim a globally cheapest result.
The server preserves all estimates and sorts by max(0, budgetMax - request.budget),
stably retaining the provider order for in-budget options. Country, city identity,
dates, traveller count, cost totals and completeness checks remain mandatory.

The client labels budgetMax <= budget as within budget; budgetMin > budget as
over budget; otherwise as possibly over budget. It shows the upper-bound excess
in AUD and as a percentage. Estimates are not live quotes. Creating a trip always
uses the entered group budget, never an inflated model estimate.
No automatic second LLM generation occurs solely because costs exceed the budget.
The response fields are unchanged; warnings are derived from the submitted brief.

Acceptance: three in-budget options retain their order; mixed options show
in-budget options first; all-over-budget options sort by smallest upper-bound excess;
an upper estimate equal to the budget is within budget; selecting an over-budget
option preserves entered group and personal budgets.
