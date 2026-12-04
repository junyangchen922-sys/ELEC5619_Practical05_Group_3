# JIRA 卡片内容清单

**ELEC5619_Practical05_Group_3** — AI-Powered Collaborative Trip Planner

这份文件是每张看板卡 description 应有的内容，供建卡和校对使用。规划层面的东西（sprint 排布、分工论证、整理事项、文档同步规则）在 `JIRA-看板规划.md`。

> **本文件由 `Use-Case-Specification.md` 生成，不要手改。**
> 验收标准改了先改规格文件，再重新生成这一份。直接改这里会造成两份文档分岔——和之前看板与文档分岔是同一类问题。

格式与既有卡片一致：纯文本，无 markdown。整段替换，不要只补改动的几条。

---

## 校对分工

| 人 | 卡片数 | 卡 |
| --- | --- | --- |
| Jialin Zheng | 11 | SCRUM-17、SCRUM-19、SCRUM-25、SCRUM-26、SCRUM-28、SCRUM-29、SCRUM-108、INFRA-3、INFRA-4、INFRA-11、Contribution log |
| Shutong Cai | 6 | SCRUM-21、SCRUM-30、SCRUM-48、SCRUM-63、INFRA-5、INFRA-14 |
| Junyang Chen | 11 | SCRUM-73、SCRUM-74、SCRUM-76、SCRUM-31、SCRUM-45、SCRUM-52、SCRUM-72、INFRA-1、INFRA-2、INFRA-12、Use-case diagram |
| Molin Li | 5 | SCRUM-44、SCRUM-59、SCRUM-66、INFRA-6、INFRA-13 |
| Yashi Zhu | 6 | SCRUM-95、SCRUM-96、SCRUM-97、INFRA-7、INFRA-10、Sprint 1 demo preparation |

---

# 一、用例卡

## Jialin Zheng

### SCRUM-17  [UC-A1] Register

Sprint 1 · Accounts · 3 条验收标准

```
Epic: Accounts
Owner: Jialin Zheng
Use Case: UC-A1

A visitor creates an account so that they can access the trip planning system.

Acceptance Criteria

AC-A1 — Successful registration

Given a visitor who does not have an account
When they submit valid registration information
Then an account is created
And the account can be used to log in

AC-A2 — Invalid information is rejected

Given a visitor completing the registration form
When required information is missing or invalid
Then the affected fields are identified
And no account is created

AC-A3 — Duplicate account is rejected

Given an identity already associated with an existing account
When a visitor submits a registration request using it
Then the registration is rejected
And no second account is created
```

### SCRUM-19  [UC-A2] Log In

Sprint 1 · Accounts · 3 条验收标准

```
Epic: Accounts
Owner: Jialin Zheng
Use Case: UC-A2

A registered user authenticates in order to reach their account and the trips available to them.

Acceptance Criteria

AC-A4 — Successful authentication

Given a registered user who is not logged in
When they submit valid credentials
Then they are authenticated
And they can reach the trips they belong to

AC-A5 — Invalid credentials are rejected

Given a user submitting credentials that cannot be verified
When the login request is processed
Then access is not granted
And the user is informed that the attempt failed

AC-A6 — Access is limited to the user's own trips

Given an authenticated user
When they view their available trips
Then only trips they belong to are listed
```

### SCRUM-25  [UC-T1] Create Trip

Sprint 1 · Trips · 3 条验收标准

```
Epic: Trips
Owner: Jialin Zheng
Use Case: UC-T1

A registered user creates a trip and records the basic information the group will plan around — destination, dates, group size, budget and stated interests. The creator becomes the trip's owner.

Acceptance Criteria

AC-T1 — Trip is created with its parameters

Given a logged-in user
When they submit a valid destination, date range, group size, budget and interests
Then a trip is created with those parameters
And the creator is a member of it with owner rights
And the trip appears in their trip list

AC-T2 — Invalid dates are rejected

Given a user creating a trip
When the entered travel dates are invalid
Then the dates are reported as invalid
And no trip is created

AC-T3 — Cancellation leaves no trace

Given a user part-way through creating a trip
When they cancel before submitting
Then no trip is created
```

### SCRUM-26  [UC-T2] Invite Member

Sprint 1 · Trips · 4 条验收标准

```
Epic: Trips
Owner: Jialin Zheng
Use Case: UC-T2

Any member of a trip obtains a shareable invitation link for it, which they pass to the people they want to plan with. The link is the invitation; the system does not deliver it. Revoking a link is reserved to the trip owner.

Acceptance Criteria

AC-T4 — Any member can produce a shareable link

Given a member viewing a trip they belong to
When they choose to invite others
Then a shareable invitation link for that trip is presented to them
And this does not depend on whether they created the trip

AC-T5 — Membership is unchanged until redemption

Given an invitation link has been produced
When no one has redeemed it
Then the trip's membership is unchanged

AC-T6 — Revocation prevents further joins

Given an invitation link that the trip owner has revoked
When someone attempts to redeem it
Then they do not become a member of the trip
And existing members retain their access

AC-T14 — Only the owner can revoke

Given a member of a trip who did not create it
When they attempt to revoke the trip's invitation link
Then the revocation is declined
And the link remains valid
```

### SCRUM-28  [UC-T3] View Trip

Sprint 1 · Trips · 3 条验收标准

```
Epic: Trips
Owner: Jialin Zheng
Use Case: UC-T3

A member views the trips they belong to and opens the shared workspace of a selected trip.

Acceptance Criteria

AC-T7 — Members see their own trips

Given a user who belongs to one or more trips
When they open their available trips
Then those trips are listed
And selecting one opens its shared workspace

AC-T8 — Viewing does not modify

Given a member viewing a trip
When they take no editing action
Then the trip's information is unchanged

AC-T9 — Non-members are denied

Given a trip the user does not belong to
When the user attempts to open it
Then access is denied
And none of the trip's information is displayed
```

### SCRUM-29  [UC-T4] Join Trip

Sprint 1 · Trips · 4 条验收标准

```
Epic: Trips
Owner: Jialin Zheng
Use Case: UC-T4

A person who has received an invitation link redeems it and becomes a member of the trip, gaining the same editing rights as everyone else in the group.

Acceptance Criteria

AC-T10 — Redeeming a link grants membership

Given an authenticated person holding a valid invitation link
When they open the link
Then they become a member of that trip
And they can open its shared workspace

AC-T11 — Authentication is required first

Given an unauthenticated person holding a valid invitation link
When they open the link
Then they are asked to register or log in
And they become a member only once authenticated

AC-T12 — Invalid links grant nothing

Given an invitation link that is invalid or has been revoked
When a person opens it
Then they do not become a member
And none of the trip's information is displayed

AC-T13 — No duplicate membership

Given a person who already belongs to the trip
When they open the invitation link again
Then no second membership is created
```

### SCRUM-108  [UC-T5] Remove Member

Sprint 1 · Trips · 6 条验收标准

```
Epic: Trips
Owner: Jialin Zheng
Use Case: UC-T5

The trip owner removes a member from the trip while the trip is still being planned. The removed person loses access to the trip's workspace. What they contributed while they were a member — activities they added, expenses they recorded — remains part of the trip's record.

Acceptance Criteria

AC-T15 — The owner can remove a member

Given a trip owner viewing the member list
When they remove another member and confirm
Then that person is no longer a member of the trip
And they can no longer open the trip's workspace

AC-T16 — Only the owner can remove

Given a member of a trip who did not create it
When they attempt to remove another member
Then the removal is declined
And the trip's membership is unchanged

AC-T17 — The owner cannot be removed

Given a trip owner
When removal of the owner is attempted
Then it is declined
And the trip still has an owner

AC-T18 — Contributions survive removal

Given a member who has added activities and recorded expenses
When they are removed from the trip
Then those activities remain on the itinerary
And those expenses and the resulting balances remain visible to the trip

AC-T19 — Removal closes once the trip starts

Given a trip whose start date has been reached
When the owner attempts to remove a member
Then the removal is declined
And the trip's membership is unchanged

AC-T20 — Inviting stays open after the trip starts

Given a trip whose start date has been reached
When a member obtains an invitation link and someone redeems it
Then that person becomes a member of the trip
```

### 待建  [UC-T7] Suggest Trending Destinations

Sprint 3 · Trips · 4 条验收标准 · 导师反馈第 5 点

```
Epic: Trips
Owner: Jialin Zheng
Use Case: UC-T7

A user beginning a trip sees a short list of destinations currently drawing attention, so that an empty field offers somewhere to start. The suggestions appear in the destination field before anything is typed; once the user types, the existing place search takes over.

The data comes from a source outside this application. Four accounts and seven trips cannot produce a meaningful trend.

Data source — decided by the owner after a one-hour feasibility check:

Amadeus has a most-booked-destinations endpoint carrying real booking trends, which is closest to what was asked for, but it needs a key and the free tier's coverage for our destinations is unverified. Check this first.

Wikipedia pageviews are free, need no key and are verified working, but measure fame rather than what is trending now. This is the fallback.

Wikipedia's global top-articles list is a dead end: the top 40 is news and entertainment with no travel destination in it.

A new external service follows the INFRA-6 pattern — shared client, timeout, failures wrapped in ExternalServiceException, and degradation that does not take the page with it.

Acceptance Criteria

AC-T32 — Suggestions appear before typing

Given a user opens the trip creation form
When the destination field is empty and has focus
Then a short list of suggested destinations is shown

AC-T33 — Selecting a suggestion fills only the destination

Given the suggestion list is shown
When the user selects one
Then the destination field holds that destination
And no other field on the form has changed

AC-T34 — Typing returns to place search

Given the suggestion list is shown
When the user types two or more characters
Then place search results replace the suggestions

AC-T35 — Unavailable suggestions do not block trip creation

Given the trending source is unavailable
When the user opens the trip creation form
Then no suggestions are shown
And the user can still enter a destination and create the trip
```

### 待建  [UC-T10] Recommend Destinations

Sprint 3 · Trips · 4 条验收标准 · 估时由负责人确定

```
Epic: Trips
Owner: Jialin Zheng
Use Case: UC-T10

A user who has not decided where to go describes their constraints — departure city, group size, travel dates, budget, optional country filter — and receives three candidate destinations, each with the reasons it was proposed, an estimated budget range and an outline route. Choosing one prefills the trip creation form for the user to confirm.

This proposes a destination; it does not plan one. Day-by-day activities remain UC-D1, which runs once a trip exists.

Reuse rather than rebuild — coordinate with Molin Li, all of this is in PR #45:

LlmService is a provider-neutral interface; GeminiLlmService implements it. Do not add a second LLM client.

PlaceSearchService takes coordinates and an OSM category tag, which is what makes it return real places rather than administrative areas.

Responses are constrained by a JSON schema during generation, which is what makes the output parseable rather than prose to be scraped.

Acceptance Criteria

AC-T36 — Three proposals, each explained

Given a user supplies a departure city, group size, dates and budget
When they request recommendations
Then three candidate destinations are returned
And each carries its reasons, an estimated budget range and an outline route

AC-T37 — Selection prefills rather than creates

Given three proposals are shown
When the user selects one
Then the trip creation form holds that destination and those dates
And no trip exists until the user confirms

AC-T38 — A stated country is respected

Given a user supplies a country filter
When proposals are returned
Then every proposal is within that country

AC-T39 — Failure leaves manual entry available

Given the LLM Service is unavailable or returns an unusable response
When the user requests recommendations
Then the failure is reported
And the user can still create a trip by entering a destination
```

## Shutong Cai

### SCRUM-21  [UC-I1] Add Activity

Sprint 1 · Itinerary · 4 条验收标准

```
Epic: Itinerary
Owner: Shutong Cai
Use Case: UC-I1

A member adds a planned activity — an attraction, a meal, an event — to a specific day of the trip's shared itinerary.

Acceptance Criteria

AC-I1 — Activity is added to the shared itinerary

Given a member viewing a trip's itinerary
When they add an activity with a name, date and time within the trip period
Then the activity appears on that day
And it is visible to all members of the trip

AC-I2 — Activities are ordered by start time

Given a day that already contains scheduled activities
When a new timed activity is added to that day
Then it is positioned according to its start time

AC-I3 — Unscheduled activities are supported

Given a member adding an activity without a start time
When they confirm it
Then it appears on the day as unscheduled
And a time can be assigned to it later

AC-I4 — Dates outside the trip are rejected

Given a member adding an activity
When the chosen date falls outside the trip period
Then the date is reported as invalid
And no activity is created
```

### SCRUM-30  [UC-I2] Edit Activity

Sprint 1 · Itinerary · 4 条验收标准

```
Epic: Itinerary
Owner: Shutong Cai
Use Case: UC-I2

A member updates an existing activity because the plan, time, location or other details have changed.

Acceptance Criteria

AC-I5 — Changes are saved and shared

Given a member editing an existing activity
When they confirm valid changes
Then the updated details are stored
And the updated itinerary is available to all members

AC-I6 — Repositioning on date or time change

Given an activity whose date is changed to another day within the trip
When the change is confirmed
Then the activity no longer appears on the original day
And it appears on the new day

AC-I7 — Cancelled edits leave no change

Given a member who has modified fields but not confirmed
When they cancel
Then the activity retains its original information

AC-I8 — Concurrent edits are not silently overwritten

Given a member editing an activity
And another member has since saved a change to the same activity
When the first member confirms their edit
Then the edit is rejected rather than applied
And the other member's change is preserved
And the first member is told the activity was modified and their unsaved input is retained
```

### SCRUM-48  [UC-I3] Reorder Activity

Sprint 1 · Itinerary · 2 条验收标准

```
Epic: Itinerary
Owner: Shutong Cai
Use Case: UC-I3

A member changes the order of activities within a day so that the itinerary reflects the intended travel sequence.

Acceptance Criteria

AC-I9 — Confirmed order is saved

Given a day containing at least two activities
When a member moves an activity and confirms the new arrangement
Then the day's activities are stored in that order
And all members see the same order

AC-I10 — Cancellation restores the saved order

Given a member who has repositioned activities but not confirmed
When they cancel
Then the previously saved order is restored
```

### SCRUM-63  [UC-I4] Delete Activity

Sprint 1 · Itinerary · 2 条验收标准

```
Epic: Itinerary
Owner: Shutong Cai
Use Case: UC-I4

A member removes an activity that is no longer part of the plan.

Acceptance Criteria

AC-I11 — Confirmed deletion removes the activity

Given a member viewing an activity they wish to remove
When they confirm the deletion
Then the activity no longer appears in the itinerary
And the remaining activities are unaffected

AC-I12 — Deletion requires confirmation

Given a member who has chosen to delete an activity
When they decline the confirmation
Then the activity remains in the itinerary
```

### 待建  [UC-T8] Set a Trip Cover Image

Sprint 3 · Trips · 4 条验收标准 · 导师反馈第 6 点

```
Epic: Trips
Owner: Shutong Cai
Use Case: UC-T8

The owner attaches an image to a trip, shown wherever the trip is listed or headed. A trip without one is presented without loss of function.

Owned here rather than by the Trips owner because it is largely a schema column and an upload path, and work spanning two modules with no name against it has gone unbuilt twice on this project.

Storage — decided in PR #44, question 2:

Store the bytes in Postgres as a bytea column, capped at about 2 MB and resized on upload. No new infrastructure, works on every member's machine, and survives a demo on a laptop. A server folder breaks as soon as two of us run the application in two places; an object store is correct and the wrong amount of work for a semester project.

Acceptance Criteria

AC-T40 — The owner can attach a cover image

Given the owner of a trip
When they attach an image within the size limit
Then the image is stored
And it appears wherever the trip is listed or headed

AC-T41 — Only the owner can change it

Given a member of a trip who is not its owner
When they view the trip
Then no control to set or replace the cover image is offered

AC-T42 — An oversized image is refused clearly

Given an image above the size limit
When the owner attempts to attach it
Then the attempt is refused
And the limit is stated
And any existing cover image is unchanged

AC-T43 — A trip without a cover image is unaffected

Given a trip with no cover image
When it is listed or opened
Then it is presented without loss of function
```

### 待建  [UC-T9] Share a Trip Album

Sprint 3 · Trips · 3 条验收标准 · 依赖 UC-T8，本 epic 中优先级最低

```
Epic: Trips
Owner: Shutong Cai
Use Case: UC-T9
Depends on: UC-T8

Members add images to a shared album for the trip, visible to everyone on it. Any member can add; only the member who added an image can remove it.

This reuses the storage and upload path UC-T8 establishes, and is the first thing to withdraw if UC-T8 is not delivered. A second storage path for the same kind of data would cost more than the feature is worth.

Acceptance Criteria

AC-T44 — Any member can add, and everyone sees

Given a member of a trip
When they add an image to the album
Then every member of that trip can see it

AC-T45 — Only the contributor can remove

Given an image added by one member
When another member views the album
Then no control to remove that image is offered to them
And the member who added it can remove it

AC-T46 — An empty album is presented as empty

Given a trip whose album holds no images
When a member opens it
Then it is shown as empty
And nothing is reported as an error
```

### 待建  [ITINERARY][BUG] Name the conflicting activity and link to it

Sprint 3 · Itinerary · 4 条验收标准 · 导师反馈第 8 点

```
Epic: Itinerary
Owner: Shutong Cai
Relates to: FR-I14, SCRUM-151

The duplicate rule added in SCRUM-151 works, but says nothing useful when it fires. ActivityService.java:505 answers "An activity with the same name already exists on this date" and :529 "Another activity already uses this start time on this date". Neither names which activity, and there is nothing to click. A member with a full day has to find the clash themselves.

Scope: the API returns the conflicting activity's id and name alongside the error; the form shows the name; the name links to that activity in the itinerary and highlights it. Both rules are covered — duplicate name and duplicate start time.

Acceptance Criteria

AC-I17 — The clashing activity is named

Given a member adds an activity whose name matches one already on that date
When the save is rejected
Then the message names the existing activity

AC-I18 — The member can reach it

Given the rejection message names an activity
When the member selects that name
Then the itinerary scrolls to that activity
And the activity is visually identified

AC-I19 — The same applies to a clashing start time

Given a member adds an activity at a start time already used on that date
When the save is rejected
Then the message names the activity holding that time
And it can be reached the same way

AC-I20 — Nothing is written on rejection

Given a save rejected for either reason
When the itinerary is next read
Then no new activity exists
And the member's unsaved input is still in the form
```

## Junyang Chen

### SCRUM-73  [UC-C1] Optimistic Concurrency Control for Itinerary Editing

Sprint 2 · Concurrency · 5 条验收标准

```
Epic: Concurrency
Owner: Junyang Chen
Use Case: UC-C1

When a member saves a change to a shared itinerary, the system checks that the affected activity has not been modified by another member since the current member retrieved it. A save that would overwrite another member's change is rejected rather than applied. This is the mechanism that realises FR-I10.

Acceptance Criteria

AC-C1 — A conflicting save is rejected

Given an activity that another member has modified since the current member retrieved it
When the current member submits their change
Then the change is not stored
And the conflict is reported to the current member

AC-C2 — The other member's change survives

Given a save that has been rejected as a conflict
When the itinerary is next read
Then the other member's change is the version present
And no part of it has been overwritten

AC-C3 — Unsaved input is retained

Given a save that has been rejected as a conflict
When the conflict is reported
Then the current member's unsaved input is still available to them
And they are not required to re-enter it from the beginning

AC-C4 — Non-conflicting saves are unaffected

Given an activity that no other member has modified since it was retrieved
When the member submits their change
Then the change is stored
And the activity's version advances

AC-C5 — Resubmission succeeds

Given a member who has retrieved the current version after a conflict
When they reapply their input and submit again
Then the change is stored
```

### SCRUM-74  [UC-C2] Conflict Resolution UI

Sprint 2 · Concurrency · 4 条验收标准

```
Epic: Concurrency
Owner: Junyang Chen
Use Case: UC-C2

When a save is rejected as a conflict, the member is shown what happened, sees the stored version alongside their own unsaved input, and chooses whether to reapply their input or discard it. The system does not decide for them and does not combine the two versions.

Acceptance Criteria

AC-C6 — The conflict is explained, not silently dropped

Given a save rejected as a conflict
When the member is notified
Then the notice identifies the affected activity
And states that another member changed it

AC-C7 — Both versions are visible

Given a conflict notice
When the member reviews it
Then the currently stored version is presented
And the member's own unsaved input is presented alongside it

AC-C8 — No automatic merging

Given a stored version and a conflicting unsaved input
When the conflict is presented
Then the system does not produce a combined version of the activity
And the stored version is changed only by an explicit resubmission from the member

AC-C9 — Discarding leaves the stored version intact

Given a member viewing a conflict notice
When they discard their own input
Then the stored version is unchanged
And the itinerary reflects the other member's change
```

### SCRUM-76  [UC-C3] Real-Time Edit Presence & Notification Badge

Sprint 2 · Concurrency · 4 条验收标准

```
Epic: Concurrency
Owner: Junyang Chen
Use Case: UC-C3

While members have the same trip's itinerary open, each sees which other members are currently on it, and is notified when the shared itinerary changes so that they know to refresh before editing. Presence is per member and per itinerary; the system does not broadcast what anyone is typing.

Acceptance Criteria

AC-C10 — Other members present are shown

Given two members with the same trip's itinerary open
When each views the itinerary
Then each is shown that the other is currently present

AC-C11 — A change raises a notification

Given a member with the itinerary open
When another member commits a change to it
Then the member is shown that the itinerary has changed
And can refresh to see the current version

AC-C12 — Presence failure does not block editing

Given the presence channel is unavailable
When a member opens the itinerary
Then the itinerary is fully readable and editable
And the presence area reports that it is temporarily unavailable
And conflicting saves are still rejected as defined by `UC-C1`

AC-C13 — Presence modifies nothing

Given members present on an itinerary
When presence is displayed or withdrawn
Then no activity is added, changed, reordered or removed
```

### SCRUM-31  [UC-M1] View Daily Itinerary on Interactive Map

Sprint 2 · Map · 3 条验收标准

```
Epic: Map
Owner: Junyang Chen
Use Case: UC-M1

A member views the activities scheduled for a day on a map, so that the geographical shape of the day — how far apart the stops are and in what order they are visited — is visible.

Acceptance Criteria

AC-M1 — Activities appear in visit order

Given a day with several located activities
When a member opens the map view for that day
Then each activity appears as a numbered marker
And the numbering follows the itinerary order

AC-M2 — Unlocated activities are flagged

Given a day containing an activity with no resolved location
When the member opens the map view
Then that activity is identified as having incomplete location details
And the remaining activities are still shown

AC-M3 — Graceful degradation

Given the map service is unavailable
When a member opens the map view
Then the member is told the map is temporarily unavailable
And the itinerary remains usable
```

### SCRUM-45  [UC-M2] Search Places and Autocomplete POI

Sprint 2 · Map · 3 条验收标准

```
Epic: Map
Owner: Junyang Chen
Use Case: UC-M2

A member searches for a place and adds it directly to a day of the itinerary, so that the location is captured without being typed by hand.

Acceptance Criteria

AC-M4 — A searched place becomes an activity

Given a member who has searched for a place
When they select a candidate and add it to a day
Then an activity for that place appears on that day
And its location is recorded without manual entry

AC-M5 — Search failure does not block planning

Given the place search service is unavailable
When a member attempts a search
Then the member is told search is temporarily unavailable
And activities can still be added manually

AC-M8 — Suggestions appear as the term is entered

Given a member entering a search term
When the term has been partially entered
Then candidate places matching the partial term are presented as suggestions
And refining the term replaces the suggestions with those for the new term
```

### SCRUM-52  [UC-M3] Geocode and Cache POI Metadata

Sprint 2 · Map · 3 条验收标准

```
Epic: Map
Owner: Junyang Chen
Use Case: UC-M3

Resolves a destination or search term into candidate places with coordinates, and retains the resolved metadata so that repeated requests for the same term do not reach the external service again. This use case has no actor of its own; it is the shared capability behind both member-initiated place search and the grounding of an AI-generated draft.

Acceptance Criteria

AC-M6 — Candidates carry locations

Given a destination or search term
When place data is retrieved
Then each candidate returned has a location

AC-M7 — Empty results are distinguished from failure

Given the service is reachable but returns no matches
When place data is retrieved
Then the invoking use case is told no matches were found
And this is reported differently from the service being unavailable

AC-M9 — Retained place data is reused

Given place data for a term that has already been resolved and is still valid
When the same term is requested again
Then the retained candidates are returned
And no new request is made to the Map / POI Service
```

### 待建  [MAP][BUG] FR-M3: offer a way to resolve unlocated activities

Sprint 3 · Map · 3 条验收标准 · 导师反馈第 8 点

```
Epic: Map
Owner: Junyang Chen
Requirements: FR-M3, AC-M2

FR-M3 requires three things: identify activities with no resolved location, offer a way to resolve them, and still present the remaining activities. MapPage.jsx:242 does the first and third. It says "3 activities need a location" and gives the member nowhere to go.

Same defect as the itinerary bug above, in a different place: a problem is detected and the member is left with it.

This routes into the edit flow that already exists. If it turns out to need a new backend workflow, re-estimate rather than absorbing it.

Acceptance Criteria

AC-M10 — The unlocated activities are listed, not just counted

Given a trip with activities that have no coordinates
When the map is opened
Then each such activity is listed by name and date

AC-M11 — Each one leads somewhere

Given the list of unlocated activities
When the member selects one
Then the edit flow for that activity opens
And the location field is ready for input

AC-M12 — The rest of the map is unaffected

Given some activities have no coordinates
When the map is opened
Then every activity that does have coordinates is shown on the map
```

### 待建  [UC-M2] Reuse place autocomplete on itinerary and trip creation

Sprint 3 · Map · 3 条验收标准 · 导师反馈第 4 点

```
Epic: Map
Owner: Junyang Chen
Use Case: UC-M2
Requirements: FR-M6

The place autocomplete already exists and works well — MapPage.jsx:95, with a 350 ms debounce, the in-flight request cancelled on each keystroke, and a provider failure degrading to "you can still add an activity manually".

It is simply not where it is needed. The add-activity form still asks members to type latitude and longitude by hand (ItineraryPage.jsx:812-839), and trip creation takes a destination as free text with no lookup at all — which is why a trip can be saved with a destination no map service recognises, and the AI draft then refuses to run for it.

This is reuse and the estimate assumes it: no new provider, no redesign of the search flow. If either turns out to need something else, re-estimate.

Acceptance Criteria

AC-M13 — Adding an activity no longer requires typing coordinates

Given a member adding an activity
When they search for a place and select a result
Then the location name and coordinates are filled in from that result
And the member does not type a latitude or longitude

AC-M14 — Trip creation resolves its destination

Given a member creating a trip
When they select a destination from the suggestions
Then the trip stores a destination the map service recognises

AC-M15 — Provider failure degrades, it does not block

Given the place search provider is unavailable
When a member adds an activity or creates a trip
Then the failure is reported
And entering the details manually remains available
```

## Molin Li

### SCRUM-44  [UC-W1] Check Weather

Sprint 1 · Weather · 6 条验收标准

```
Epic: Weather
Owner: Molin Li
Use Case: UC-W1

A member viewing a trip's itinerary also sees the weather conditions and forecast for the destination across the trip dates, so that the group can judge whether the scheduled activities are suitable.

Acceptance Criteria

AC-W1 — Forecast is shown against itinerary days

Given a trip with a destination and a date range
When a member opens the itinerary view
Then each day of the itinerary displays the weather for that date

AC-W2 — Dates beyond the forecast window

Given a trip whose date range extends beyond the available forecast window
When a member opens the itinerary view
Then dates within the window display a forecast
And dates beyond it display an explicit "no forecast available" state

AC-W3 — Valid data is reused

Given weather data for a destination and date range that is still valid
When a member opens the itinerary view again
Then the stored data is presented
And no new request is made to the Weather Service

AC-W4 — Destination not yet set

Given a trip with no destination recorded
When a member opens the itinerary view
Then the member is prompted to complete the trip parameters
And no request is made to the Weather Service

AC-W5 — Graceful degradation

Given the Weather Service is unavailable or returns an error
When a member opens the itinerary view
Then the itinerary is displayed in full
And the weather area reports that the information is temporarily unavailable
And the member is offered a retry

AC-W6 — Unrecognised destination

Given a trip whose destination cannot be resolved by the Weather Service
When a member opens the itinerary view
Then the member is told that no weather data is available for this destination
```

### SCRUM-59  [UC-D1] Generate Draft Itinerary

Sprint 3 · AI Draft · 9 条验收标准

```
Epic: AI Draft
Owner: Molin Li
Use Case: UC-D1

A member asks the assistant to draft an itinerary for the trip. The assistant works from the trip's stored parameters together with a natural-language brief supplied by the member, and returns a proposed day-by-day plan. The proposal is presented for preview; nothing is written to the shared itinerary until a member accepts it.

Acceptance Criteria

AC-D1 — Draft is grounded in trip parameters

Given a trip with a destination, dates, group size, budget and stated interests
When a member requests a draft itinerary
Then the proposal covers the trip's dates
And the proposal reflects the trip's recorded parameters

AC-D2 — Proposal is advisory until accepted

Given a proposal has been returned and is being previewed
When the member has not yet accepted it
Then the shared itinerary is unchanged
And the proposal is not visible to other members as part of the itinerary

AC-D3 — Acceptance writes to the shared itinerary

Given a proposal is being previewed
When the member accepts it
Then the accepted activities appear on the shared itinerary
And they are visible to every member of the trip

AC-D4 — No brief supplied

Given a trip with recorded parameters
When a member requests a draft without supplying a brief
Then a proposal is produced from the stored parameters alone

AC-D5 — Partial acceptance

Given a proposal containing several activities
When the member accepts some and discards others
Then only the accepted activities appear on the shared itinerary

AC-D6 — Existing activities are preserved

Given a trip that already has scheduled activities
When a member accepts a proposal
Then the accepted activities are added alongside the existing ones
And no existing activity is removed or overwritten

AC-D7 — Graceful degradation

Given the LLM Service is unavailable or returns an unusable response
When a member requests a draft
Then the member is told that drafting is temporarily unavailable
And manual itinerary editing remains available
And the shared itinerary is unchanged

AC-D8 — Conflict during preview

Given a proposal is being previewed
And another member has since modified the shared itinerary
When the member accepts the proposal
Then the conflict is reported
And the other member's changes are not overwritten

AC-D9 — No draft without place data

Given place information cannot be retrieved
When a member requests a draft
Then no request is made to the LLM Service
And the member is told that drafting is temporarily unavailable
And manual itinerary editing remains available
```

### SCRUM-66  [UC-R1] Review Itinerary

Sprint 3 · AI Review · 7 条验收标准

```
Epic: AI Review
Owner: Molin Li
Use Case: UC-R1

A member asks the assistant to examine the trip's existing itinerary and report problems with it: activities too far apart to reach in the time allowed, days that are overloaded or empty, and outdoor activities scheduled against unfavourable forecasts. The review is a report only; it does not change the itinerary.

Acceptance Criteria

AC-R1 — Findings are reported against the itinerary

Given a trip with scheduled activities
When a member requests a review
Then a report of the problems found is presented
And each finding identifies the day it affects

AC-R2 — Review does not modify the itinerary

Given a review has been produced
When the member reads the report
Then the shared itinerary is unchanged
And no activity is added, removed or rescheduled by the review

AC-R3 — Weather is taken into account

Given a trip with an outdoor activity scheduled on a day with an unfavourable forecast
When a member requests a review
Then the report identifies that activity as weather-affected

AC-R4 — A sound itinerary is reported as such

Given an itinerary with no detectable problems
When a member requests a review
Then the member is told the itinerary appears sound
And an empty report is not presented

AC-R5 — Partial forecast coverage

Given the forecast is unavailable for some or all trip dates
When a member requests a review
Then distance and scheduling findings are still reported
And the report states which dates could not be assessed for weather

AC-R6 — Graceful degradation

Given the LLM Service is unavailable or returns an unusable response
When a member requests a review
Then the member is told that review is temporarily unavailable
And the itinerary remains fully usable

AC-R7 — Empty itinerary

Given a trip with no scheduled activities
When a member requests a review
Then the member is told there is nothing to review
And no request is made to the LLM Service
```

### 待建  [UC-D1] Rank grounded places by real-world attention

Sprint 3 · AI Draft · 2 条验收标准 · UC-D1 增强

```
Epic: AI Draft
Owner: Molin Li
Use Case: UC-D1
Requirements: FR-D2

Retrieved places are currently sorted alphabetically before being given to the model, so Kiyomizu-dera and an unnamed roadside shrine carry equal weight. The draft has no basis for choosing between them beyond the model's own impression.

This attaches a real-world signal: Wikipedia pageviews, resolved from each place's coordinates. Verified working — Kiyomizu-dera 9,565 views per month against Ginkaku-ji 1,755 and Nanzen-ji 1,008, which is the right ordering. Both APIs are free and need no key.

The call is wrapped as a service so that UC-T10 reuses it rather than reaching the same provider a second way.

Acceptance Criteria

AC-D10 — Better-known places are offered first

Given a destination whose retrieved places differ widely in prominence
When the grounded set is built
Then it is ordered by real-world attention rather than alphabetically

AC-D11 — The signal failing does not fail the draft

Given the pageviews provider is unavailable or times out
When a draft is requested
Then the grounded set is still produced
And a draft is still generated
```

### 待建  [UC-D1] Let the brief influence which place categories are retrieved

Sprint 3 · AI Draft · 3 条验收标准 · 缺陷

```
Epic: AI Draft
Owner: Molin Li
Use Case: UC-D1
Requirements: FR-D1, FR-D2

Defect found while testing by hand. The field is labelled "What does the group want?" and the answer is passed to the model but not to the retrieval, so typing "show some clubs" has no effect on which places are fetched. The model cannot propose a club because no club was ever retrieved.

Category selection currently reads the trip's interests field through keyword matching, which is the wrong tool: "clubs" matches nothing, neither does Chinese, neither does "somewhere to dance".

The categories are extracted by the model, constrained to a fixed list of supported OSM categories so it cannot invent one. Bars, nightclubs, cafes, beaches and markets are added to that list. The brief still cannot change the trip's destination or dates — agreed in PR #44, question 5.

Acceptance Criteria

AC-D12 — The brief changes what is retrieved

Given a member writes a brief naming a kind of place
When a draft is generated
Then places of that kind are among those retrieved

AC-D13 — Any phrasing works, in any language

Given briefs that ask for the same kind of place in different words
When categories are extracted
Then the same category is selected

AC-D14 — Extraction failing still produces a draft

Given category extraction fails
When a draft is requested
Then the default categories are used
And a draft is still generated
```

### 待建  [UC-D1] Show which trip and dates the draft is built for

Sprint 3 · AI Draft · 2 条验收标准 · 缺陷

```
Epic: AI Draft
Owner: Molin Li
Use Case: UC-D1
Requirements: FR-D1

Defect found while testing by hand. A member wrote "perth one day trip" into the brief of a six-day Tokyo trip and received a six-day Tokyo itinerary, with nothing anywhere saying why.

The destination and dates come from the trip, not the brief — which is correct, and agreed in PR #44 — but the interface never says so, so a reasonable input is silently ignored and the member waits twenty seconds to find out.

Acceptance Criteria

AC-D15 — The panel says what it is drafting for

Given a member opens the draft panel
When they read it before generating
Then the trip's destination, dates and day count are stated

AC-D16 — Ignored input is called out

Given a brief naming a destination or duration other than the trip's
When a draft is generated
Then the panel states which part of the brief was not applied
And where to change the trip itself
```

## Yashi Zhu

### SCRUM-95  [UC-E1] Record Expense

Sprint 2 · Expenses · 3 条验收标准

```
Epic: Expenses
Owner: Yashi Zhu
Use Case: UC-E1

A member records a shared expense they have paid on behalf of the group, so that what is owed becomes visible as the money is spent rather than reconciled after the trip.

Acceptance Criteria

AC-E1 — Expense updates balances

Given a trip with at least two members
When a member records an expense with an amount, payer and participants
Then the expense is recorded
And each participant's balance reflects their share
And the updated balances are visible to all members

AC-E2 — Invalid amount is rejected

Given a member recording an expense
When the amount is missing or is not a valid number
Then the submission is rejected
And no expense is recorded
And no balance is changed

AC-E3 — Budget overrun warns but does not block

Given a trip whose recorded spending is near its budget
When an expense is recorded that takes total spending past the budget
Then the expense is still recorded
And the member is warned that the budget has been exceeded
```

### SCRUM-96  [UC-E2] Calculate Share

Sprint 2 · Expenses · 2 条验收标准

```
Epic: Expenses
Owner: Yashi Zhu
Use Case: UC-E2

Determines how much each participant owes for a recorded expense and updates their balances. This use case has no actor of its own; it is always reached from UC-E1.

Acceptance Criteria

AC-E4 — Shares are divided evenly

Given an expense with an amount and a set of participants
When the shares are calculated
Then each participant is assigned an equal share of the amount
And the shares together account for the full amount

AC-E5 — Zero participants is rejected

Given an expense with no participants selected
When the shares are calculated
Then the calculation is rejected
And no balance is changed
```

### SCRUM-97  [UC-B1] View Budget Summary

Sprint 3 · Budget · 3 条验收标准

```
Epic: Budget
Owner: Yashi Zhu
Use Case: UC-B1

A member views how the trip's money stands — the total budget, what has been spent, what remains, and how spending is distributed across categories.

Acceptance Criteria

AC-B1 — Summary reflects recorded expenses

Given a trip with a budget and recorded expenses
When a member opens the budget summary
Then the total budget, amount spent and remaining budget are presented
And spending is broken down by category

AC-B2 — Empty ledger

Given a trip with a budget and no recorded expenses
When a member opens the budget summary
Then the full budget is shown
And the amount spent is zero

AC-B3 — Overrun is shown as an overrun

Given a trip whose spending exceeds its budget
When a member opens the budget summary
Then the remaining budget is presented as an overrun
And it is not presented as zero
```

---

# 二、Infrastructure 卡

这些卡没有用例形态，因此没有验收标准，改用 Definition of Done——什么条件满足了才算关闭。
卡片内容为英文，与看板上其余卡片一致。

原编号 INFRA-8、INFRA-9 已停用，不重新分配。Sprint 2 的 schema 扩展由 INFRA-14 承接。
settlement_transfers 表为 INFRA-17（SCRUM-148，Shutong Cai），由 INFRA-15 改名而来，以避开已完成的同号 story；它阻塞 SCRUM-111。

### 待建  [INFRA-16] Apply the agreed visual design

Sprint 3 · Infrastructure · Jialin Zheng · 估时由负责人确定 · 阻塞其余四张卡

```
Epic: Infrastructure
Owner: Jialin Zheng
ID: INFRA-16
Satisfies: NFR-7

The front end has no shared visual rules. Six CSS files each decide their own spacing and greys, every surface is white on white, and the result reads as six pages rather than one application. A visual design now exists; this applies it, and puts the values somewhere they can only be written once.

Placed here because the stylesheets are already largely this owner's work — seven of the eleven CSS files, and five of the eleven commits to App.css.

Out of scope: component library, dark mode, animation, font changes.

Definition of Done

One file, frontend/src/theme.css, imported once, defining colour, spacing, radius, type scale and shadow as custom properties
Every value comes from the design; anything the design leaves unspecified is picked once and recorded rather than decided again per page
No component file contains a raw colour or an arbitrary spacing number
Applied across the trip list, trip detail, itinerary, map, expenses and auth pages
The token set is reviewed by the team and frozen; changing one afterwards is raised with the group rather than done in a feature branch
```

### 待建  [UI-1] In-trip tab navigation

Sprint 3 · Infrastructure · Junyang Chen

```
Epic: Infrastructure
Owner: Junyang Chen
ID: UI-1
Satisfies: NFR-6

There is no way to move between a trip's own pages. The top navigation has one link once signed in — Trips — and everything else hangs off a trip, reachable only through links inside the trip detail page. Getting from the itinerary to the same trip's map means going back out and in again. Five pages, no lateral movement.

Placed here because it is routing and shared components rather than visual design. Styling comes from INFRA-16; this card is the structure.

Definition of Done

One tab bar inside a trip: Itinerary, Map, Expenses, Members
Fixed in the same position across all four, always showing which is current
Every in-trip page reachable from every other in one step, with no intermediate page
A direct URL to any of the four opens that page with its tab marked current
```

### SCRUM-88  [INFRA-1] React Application Skeleton and Routing

Sprint 1 · Infrastructure · Junyang Chen

```
Epic: Infrastructure
Owner: Junyang Chen
ID: INFRA-1

Definition of Done

The React application runs
Pages are reachable through routing
The agreed directory structure is documented and visible to the group
```

### SCRUM-89  [INFRA-2] Shared Components and HTTP Client Encapsulation

Sprint 1 · Infrastructure · Junyang Chen

```
Epic: Infrastructure
Owner: Junyang Chen
ID: INFRA-2

Definition of Done

A single request wrapper exists, with one entry point for error handling
At least one module already calls through it
The wrapper's usage is documented
```

### SCRUM-79  [INFRA-3] API Contract and Naming Conventions

Sprint 1 · Infrastructure · Jialin Zheng

```
Epic: Infrastructure
Owner: Jialin Zheng
ID: INFRA-3

Definition of Done

Paths, request and response shapes, and the error format are documented
The group has reviewed and agreed them
```

### SCRUM-81  [INFRA-4] Security Configuration

Sprint 1 · Infrastructure · Jialin Zheng

```
Epic: Infrastructure
Owner: Jialin Zheng
ID: INFRA-4

Definition of Done

Passwords are stored as BCrypt hashes (NFR-2)
Unauthenticated users cannot reach protected endpoints (FR-A4)
```

### SCRUM-107  [INFRA-5] Draft Database Schema

Sprint 1 · Infrastructure · Shutong Cai

```
Epic: Infrastructure
Owner: Shutong Cai
ID: INFRA-5

Definition of Done

Written against PostgreSQL
Covers the tables for all four Sprint 1 modules
The activity table carries a version column, required by FR-C1 and FR-I10
Reviewed by the group and then fixed
```

### SCRUM-85  [INFRA-6] External-service calling pattern

Sprint 1 · Infrastructure · Molin Li

```
Epic: Infrastructure
Owner: Molin Li
ID: INFRA-6

Definition of Done

Timeout, retry, server-side key storage and graceful degradation all working on Weather
The pattern is reusable by Map, AI Draft and AI Review
```

### SCRUM-91  [INFRA-7] Test conventions and integration test scaffolding

Sprint 1 · Infrastructure · Yashi Zhu

```
Epic: Infrastructure
Owner: Yashi Zhu
ID: INFRA-7

Definition of Done

Test directory structure and naming conventions are documented
An integration test runs, even if there is only one example
```

### 待建  [INFRA-14] Schema extension for Sprint 2 modules

Sprint 2 · Infrastructure · Shutong Cai

```
Epic: Infrastructure
Owner: Shutong Cai
ID: INFRA-14

Extends the Sprint 1 schema to carry the Sprint 2 modules. Kept as one story so that the
shared schema has a single review point, rather than each feature story altering tables
that another member agreed in Sprint 1.

Definition of Done

Expense and ExpenseSplit tables are defined, supporting FR-E1 to FR-E7
The activity table carries the coordinate fields required by FR-M5 and UC-M1
The changes are written against PostgreSQL, consistent with INFRA-5
The group has reviewed the extension before any Sprint 2 feature story writes to these tables
No table agreed in INFRA-5 is altered without the group being told
```

### SCRUM-98  [INFRA-10] Cross-module integration testing

Sprint 3 · Infrastructure · Yashi Zhu

```
Epic: Infrastructure
Owner: Yashi Zhu
ID: INFRA-10

Definition of Done

The seams between all modules are covered by tests
The tests can be run repeatedly
```

### SCRUM-84  [INFRA-11] NFR-1 Performance Verification

Sprint 3 · Infrastructure · Jialin Zheng

```
Epic: Infrastructure
Owner: Jialin Zheng
ID: INFRA-11

Definition of Done

Response times for core endpoints under normal load are measured and recorded
Endpoints bounded by an external service (UC-M3, UC-W1, UC-D1, UC-R1) are excluded from the 500 ms target
Anything that misses the target is recorded
```

### SCRUM-90  [INFRA-12] Responsive Layout Verification

Sprint 3 · Infrastructure · Junyang Chen

```
Epic: Infrastructure
Owner: Junyang Chen
ID: INFRA-12

Definition of Done

Every page checked at the desktop, tablet and mobile breakpoints (NFR-5)
Issues found are recorded
```

### SCRUM-86  [INFRA-13] LLM key handling and quota management

Sprint 3 · Infrastructure · Molin Li

```
Epic: Infrastructure
Owner: Molin Li
ID: INFRA-13

Definition of Done

The API key is held server-side and never reaches the front end
Quota exhaustion degrades as defined by UC-D1 E1
```

---

# 三、Project Deliverables 卡

Sprint 2 和 Sprint 3 目前没有 demo、retrospective、贡献记录三类卡，但这三样每个 sprint 都计分。

### SCRUM-92  [DELIV] Sprint 1 demo preparation

Sprint 1 · Project Deliverables · Yashi Zhu

```
Epic: Project Deliverables
Owner: Yashi Zhu

Definition of Done

A runnable demo path has been rehearsed
Covers the 1 mark for the live demo
```

### SCRUM-93  [DELIV] Sprint 1 retrospective

Sprint 1 · Project Deliverables · 全组（Whole group）

```
Epic: Project Deliverables
Owner: Whole group

Definition of Done

The retrospective document is complete and submitted
Covers 0.25 marks
```

### SCRUM-83  [DELIV] Contribution log

Sprint 1 · Project Deliverables · Jialin Zheng

```
Epic: Project Deliverables
Owner: Jialin Zheng

Definition of Done

Each member's contribution is traceable on the JIRA board
Covers 0.25 marks for evidence of individual contributions
```

### SCRUM-100  [DELIV] Use-case diagram

Sprint 1 · Project Deliverables · Junyang Chen

```
Epic: Project Deliverables
Owner: Junyang Chen

Definition of Done

use-case-diagram.puml renders and is ready for the proposal
```

### SCRUM-94  [DELIV] Project proposal

Sprint 2 · Project Deliverables · 待指派（Unassigned）

```
Epic: Project Deliverables
Owner: Unassigned

Definition of Done

The proposal is complete and submitted
Due in Week 6
```

---

# 四、需求类卡

### SCRUM-72  [FR-I10] Concurrent Edit Conflict Detection

Sprint 2 · Itinerary · Junyang Chen。已由 SCRUM-80 合并而来并完成改名。需求条目而非用例，故无 Use Case 行。

```
Epic: Itinerary
Owner: Junyang Chen
Requirement: FR-I10

The itinerary-side statement of conflict protection. The mechanism that realises it is
UC-C1 (SCRUM-73); the two must not diverge. Requires a version column on the activity
record, delivered in the Sprint 1 schema (INFRA-5).

Definition of Done

A save based on a stale version of an activity is rejected, not applied
The other member's change survives untouched
The submitting member's unsaved input is retained
The conflict is reported to the submitting member
Nothing is merged
```
