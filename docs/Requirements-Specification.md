# Requirements Specification

**ELEC5619 Object-Oriented Application Frameworks — Semester 2**
**Project:** AI-Powered Collaborative Trip Planner
**Group:** ELEC5619_Practical05_Group_3

---

## 0. Document Conventions

### 0.1 Purpose

This document states, as a checkable list, what the system shall do. It is the companion to
`Use-Case-Specification.md`, which states the same behaviour as actor-centred narrative flows.

| | `Use-Case-Specification.md` | This document |
| --- | --- | --- |
| Viewpoint | What an actor does | What the system shall do |
| Form | Main flow, alternate flows, exception flows, acceptance criteria | One numbered "shall" statement per line |
| Granularity | One use case per section | One independently verifiable statement per requirement |
| Used for | Understanding behaviour, drawing the diagram, writing acceptance criteria | Traceability, JIRA `Requirements:` lines, sprint sign-off, tutor Q&A |

Neither document is derived from the other at build time. When behaviour changes, both change in
the same pull request.

### 0.2 Numbering

| Level | Format | Example |
| --- | --- | --- |
| Functional requirement | `FR-<epic><n>` | `FR-W3` |
| Non-functional requirement | `NFR-<n>` | `NFR-2` |

Epic prefixes are the same as in `Use-Case-Specification.md` §0.2 and are unique across the whole
project. Numbering restarts within each epic. Once an identifier has been referenced from a JIRA
ticket, a branch name or the project proposal it is not reused or reassigned — if a requirement is
removed its number is retired rather than backfilled.

| Epic | Prefix | Owner | Sprint | JIRA epic |
| --- | --- | --- | --- | --- |
| Accounts | **A** | Jialin Zheng | 1 | SCRUM-15 |
| Trips | **T** | Jialin Zheng | 1 | SCRUM-16 |
| Itinerary | **I** | Shutong Cai | 1 | SCRUM-20 |
| Map | **M** | Junyang Chen | 2 | SCRUM-22 |
| Weather | **W** | Molin Li | 1 | SCRUM-27 |
| Concurrency | **C** | Junyang Chen | 2 | SCRUM-58 |
| AI Draft | **D** | Molin Li | 3 | SCRUM-37 |
| AI Review | **R** | Molin Li | 3 | SCRUM-38 |
| Expenses | **E** | Yashi Zhu | 2 | SCRUM-87 |
| Budget | **B** | Yashi Zhu | 3 | SCRUM-82 |

`Infrastructure` (SCRUM-75) and `Project Deliverables` (SCRUM-77) are JIRA epics that carry no
functional requirements of their own; see `JIRA-看板规划.md`.

### 0.3 Priority

All requirements are must-have except those in §7 (AI Review), which are should-have. Deferring
AI Review leaves the core workflow — describe a trip, generate a draft, accept it into the shared
itinerary — fully intact.

### 0.4 Level of description

Requirements state observable system behaviour. Storage design, protocol, framework and
status-code decisions are deferred to design and do not appear here.

---

## 1. Accounts

**Use cases:** `UC-A1 Register`, `UC-A2 Log In`

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-A1** | The system shall allow a visitor to create an account by submitting the required registration information. | `UC-A1` main flow |
| **FR-A2** | The system shall reject a registration that is incomplete, invalid, or uses an identity already associated with an existing account, shall identify the affected information, and shall create no account. | `UC-A1` E1, E2 |
| **FR-A3** | The system shall authenticate a registered user who submits valid credentials, and shall deny access when the credentials cannot be verified. | `UC-A2` main flow, E1 |
| **FR-A4** | The system shall require authentication before granting access to any protected function or data. | `UC-A2` postcondition |
| **FR-A5** | The system shall limit each authenticated user to the trips they belong to, both in the trips presented to them and in the trip data they can reach. | `AC-A6`, `UC-T3` E1 |

---

## 2. Trips

**Use cases:** `UC-T1 Create Trip`, `UC-T2 Invite Member`, `UC-T3 View Trip`, `UC-T4 Join Trip`,
`UC-T5 Remove Member`, `UC-T6 Leave Trip`

### 2.1 Creating a trip

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-T1** | The system shall allow an authenticated user to create a trip recording a name, a destination, a start and end date, a group size, an optional group budget and optional stated interests. | `UC-T1` main flow |
| **FR-T35** | The system shall require a name for every trip and shall not create one without it. | `UC-T1` main flow, E1, `AC-T28` |
| **FR-T37** | The system shall create a trip when no group budget and no stated interests are supplied, and shall record each absent value as unset rather than as zero or an empty string. | `UC-T1` main flow, `AC-T29`, `UC-B1` E1 |
| **FR-T26** | The system shall allow the creator of a trip that has a group budget to allocate it across the spending categories defined by `FR-E16`. The allocation may cover part of the group budget rather than all of it, and the system shall reject an allocation whose total exceeds the group budget. The system shall reject category allocations on a trip that has no group budget. | `UC-T1` main flow, `AC-T30`, `AC-T31`, `AC-B4`, `FR-E16`, decision 33 |
| **FR-T27** | The system shall record a personal budget for the creator of a trip, held against their membership and independent of the trip's group budget. | `UC-T1` main flow, `AC-T21` |
| **FR-T36** | The system shall hold a personal budget as membership data rather than as an attribute of the trip, and shall expose it through the budget summary (`FR-B8`) rather than through a trip's own representation. A trip carries as many personal budgets as it has members. | `UC-B1`, `FR-B8`, API contract §6.1 |
| **FR-T2** | The system shall make the creator of a trip a member of it with owner rights — the ability to revoke invitation links and to remove members — and shall present that trip in the creator's trip list. | `AC-T1`, `UC-T2` A2, `UC-T5` |
| **FR-T3** | The system shall validate trip information before creation, shall reject an invalid date range, and shall create no trip until the information is corrected. | `UC-T1` E1, E2, E3 |
| **FR-T4** | The system shall make a created trip's parameters available to the itinerary, map, weather, AI and expense functions. | `UC-T1` postcondition |

### 2.2 Invitation

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-T5** | The system shall allow any member of a trip to obtain a shareable invitation link for it, whether or not they created it. The system shall not deliver the link to any external channel. | `UC-T2` main flow, `AC-T4`, §0.4 |
| **FR-T6** | The system shall present the existing valid invitation link for a trip rather than producing a second one. | `UC-T2` A1 |
| **FR-T7** | The system shall allow a trip owner, and only a trip owner, to revoke an invitation link, after which the link can no longer be redeemed and existing members retain their access. | `UC-T2` A2, A3, `AC-T6`, `AC-T14` |
| **FR-T8** | The system shall leave trip membership unchanged until an invitation link is redeemed. | `AC-T5` |

### 2.3 Joining a trip

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-T9** | The system shall add an authenticated person who redeems a valid invitation link to that trip's membership, with the same editing rights as existing members. | `UC-T4` main flow |
| **FR-T28** | The system shall require a person redeeming an invitation link to set their own personal budget for the trip, and shall grant membership only once an amount has been provided. | `UC-T4` main flow, A3, `AC-T22` |
| **FR-T29** | The system shall leave an existing member's personal budget unchanged when they redeem an invitation link to a trip they already belong to. | `UC-T4` A2 |
| **FR-T10** | The system shall require an unauthenticated person redeeming an invitation link to register or log in first, and shall grant membership only once they are authenticated. | `UC-T4` A1 |
| **FR-T11** | The system shall not create a second membership when a person who already belongs to the trip redeems the link again. | `UC-T4` A2 |
| **FR-T12** | The system shall refuse membership when an invitation link is invalid or has been revoked, and shall display none of the trip's information. | `UC-T4` E1 |

### 2.4 Removing a member

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-T17** | The system shall allow a trip owner, and only a trip owner, to remove another member from a trip, at any point in the trip's life, and shall require confirmation before doing so. | `UC-T5` main flow, E1, `AC-T15`, `AC-T16` |
| **FR-T18** | The system shall deny a removed person access to the trip and shall present none of its information to them. | `UC-T5` main flow, `AC-T15` |
| **FR-T19** | The system shall decline removal of the trip owner, so that a trip always has an owner. | `UC-T5` E2, `AC-T17` |
| **FR-T20** | The system shall retain the activities and expense records contributed by a removed member, and shall keep the resulting balances visible to the trip. | `UC-T5` A2, `AC-T18` |
| **FR-T21** | The system shall decline the removal of a member who has an unsettled balance or is party to a transfer that has not been finished — one awaiting confirmation, or one under dispute — shall state what is outstanding, and shall allow the removal once nothing remains. The decision shall be made on the position as it stands when the removal is attempted, not on a figure the owner was shown earlier. | `UC-T5` A2, `AC-T19`, `FR-E10`, `FR-E12` |
| **FR-T30** | The system shall keep a member in the trip's settlement for as long as they have an unsettled balance, so that the transfers involving them can be sent and confirmed by both parties. | `UC-T5` A2, `UC-E3` A3, `AC-T23`, `FR-E15` |
| **FR-T22** | The system shall allow a removed person to become a member again by redeeming a valid invitation link. | `UC-T5` A3 |
| **FR-T25** | The system shall continue to allow invitation, joining and removal after a trip's start date has been reached. | `AC-T20`, `UC-T2`, `UC-T4`, `UC-T5` A4 |

### 2.4a Leaving a trip

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-T31** | The system shall allow a trip member who is not the trip's owner to leave a trip of their own accord, at any point in the trip's life, and shall require confirmation before doing so. | `UC-T6` main flow, `AC-T24` |
| **FR-T32** | The system shall decline an attempt by the trip owner to leave their own trip, so that a trip always has an owner. | `UC-T6` E1, `AC-T25` |
| **FR-T33** | The system shall decline the departure of a member who has an unsettled balance or is party to an unfinished transfer, shall state what is outstanding, and shall allow them to leave once nothing remains. Leaving is held to the same rule as removal, so that a member who owes money cannot let themselves out of a trip they could not be removed from. | `UC-T6` A1, `AC-T26`, `FR-E10`, `FR-E12` |
| **FR-T34** | The system shall retain the activities and expense records contributed by a member who has left, shall keep those records in the trip's spending totals, and shall allow them to rejoin by redeeming a valid invitation link. | `UC-T6` A1, A3, `AC-T27` |

### 2.5 Viewing a trip

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-T13** | The system shall list the trips an authenticated user belongs to and shall open the shared workspace of a selected trip. | `UC-T3` main flow |
| **FR-T14** | The system shall deny access to a trip the user does not belong to and shall display none of that trip's information. | `UC-T3` E1, `AC-T9` |
| **FR-T15** | The system shall not modify any trip information as a result of viewing it. | `AC-T8` |
| **FR-T16** | The system shall prompt the member to complete missing trip parameters where a dependent function requires them. | `UC-W1` A3 |

---

### 2.6 Choosing a destination

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-T38** | The system shall offer a short list of suggested destinations in the destination field before the member has entered anything, drawn from a source outside this application. | `UC-T7` main flow, `AC-T32` |
| **FR-T39** | The system shall fill the destination field from a selected suggestion and shall change no other trip parameter. | `UC-T7` main flow, `AC-T33` |
| **FR-T40** | The system shall replace the suggestions with place search results once the member begins to type, and shall create a trip normally when suggestions are unavailable. | `UC-T7` A1, E1, `AC-T34`, `AC-T35` |
| **FR-T41** | The system shall propose three candidate destinations from a member's departure city, number of travellers, travel dates of one to fourteen days, group budget and optional country filter, each identified as one city and carrying the reasons it was proposed, a summary for every day, a cost range in each of five categories whose sum is its budget range, and an outline route; shall present those within the group budget first and the closest over it after; and shall include over-budget alternatives rather than forcing three under it. | `UC-T10` main flow, A4, `AC-T36`, `AC-T48`, `AC-T49` |
| **FR-T42** | The system shall create a trip from a selected proposal for the verified city, the dates, the travellers and the group budget, with the member as owner, asking for their personal budget first if it was not given; shall then request a draft from the proposal's outline; and shall never create a trip twice, neither by repeating a creation request whose outcome is unknown nor by retrying a draft. | `UC-T10` main flow, A5, E4, `AC-T47`, `AC-T50`, decision 41 |
| **FR-T43** | The system shall confine proposals to a member's stated country when one is given. | `UC-T10` A2, `AC-T38` |
| **FR-T50** | The system shall record, with the trip, the identity of the city the member selected from the destination search — its name, region, country code, coordinates and the provider's identifier — re-read from the provider rather than taken from the client, and shall record no identity when the destination was typed rather than selected. | `UC-T1` main flow, decision 38 |
| **FR-T51** | The system shall allow the trip's owner, and only the owner, to change the trip's destination to another city from the destination search, shall change no activity or budget in doing so, and shall treat any draft preview built for the previous destination as out of date. | decision 38, `FR-D10`, `AC-D20` |
| **FR-T44** | The system shall report that recommendation is unavailable when the LLM Service cannot be reached, times out or returns a response that cannot be read as destinations, and shall keep destination entry available. | `UC-T10` E1, `AC-T39`, `NFR-4` |

> `FR-T41` proposes a destination; it does not plan one. Day-by-day activities remain `FR-D1`,
> which runs once a trip exists. The two are consecutive steps rather than alternatives, and the
> boundary matters: a brief supplied to the draft cannot change a trip's destination or dates
> (`FR-D1`), because by then the trip exists and the rest of the group can see it. Choosing where
> to go therefore has to happen before the trip does.

---

### 2.7 Trip imagery

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-T45** | The system shall allow the trip owner to attach a cover image to a trip and shall display it wherever the trip is listed or headed. | `UC-T8` main flow, `AC-T40` |
| **FR-T46** | The system shall offer the cover image controls to the trip owner alone. | `UC-T8` E2, `AC-T41` |
| **FR-T47** | The system shall refuse an image above the stored size limit, shall state the limit, and shall leave any existing cover image unchanged. | `UC-T8` E1, `AC-T42` |
| **FR-T48** | The system shall present a trip that has no cover image without loss of function. | `UC-T8` A1, `AC-T43` |
| **FR-T49** | The system shall allow any member of a trip to add images to a shared album visible to every member, and shall allow an image to be removed only by the member who added it. | `UC-T9` main flow, A1, `AC-T44`, `AC-T45` |
| **FR-T52** | The system shall allow an album image to carry a title of at most 150 characters and the date it was taken, both optional, and shall refuse a longer title or a date outside the trip's dates, adding nothing. | `UC-T9` E3, `AC-T51` |

> `FR-T49` reuses the storage and upload path established by `FR-T45`. It is specified here so
> that the dependency is recorded, and is the lowest priority in this epic: if cover images are not
> delivered, the album is withdrawn rather than built on a second storage path.

---

## 3. Itinerary

**Use cases:** `UC-I1 Add Activity`, `UC-I2 Edit Activity`, `UC-I3 Reorder Activity`,
`UC-I4 Delete Activity`

### 3.1 Activity management

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-I1** | The system shall allow a trip member to add an activity to a specific day of the shared itinerary, recording a name, a date, a start time, a location and optional notes. | `UC-I1` main flow |
| **FR-I2** | The system shall reject an activity whose date falls outside the trip period and shall create no activity until a valid date is supplied. | `UC-I1` E2, `AC-I4` |
| **FR-I3** | The system shall accept an activity with no start time and shall present it on its day as unscheduled, allowing a time to be assigned later. | `UC-I1` A1 |
| **FR-I4** | The system shall position timed activities within a day according to their start time. | `AC-I2` |
| **FR-I5** | The system shall allow a trip member to change an existing activity's name, date, time, location or notes. | `UC-I2` main flow |
| **FR-I6** | The system shall move an activity to the corresponding day when its date is changed to another day within the trip, and shall remove it from the original day. | `UC-I2` A2, `AC-I6` |
| **FR-I7** | The system shall allow a trip member to change the order of activities within a day and shall store the confirmed sequence. | `UC-I3` main flow |
| **FR-I8** | The system shall require confirmation before removing an activity, and on confirmation shall remove it and update the order of the remaining activities. | `UC-I4` main flow, A1 |
| **FR-I9** | The system shall make every confirmed itinerary change available to all members of the trip. | `AC-I1`, `AC-I5`, `AC-I9` |

### 3.2 Validation and concurrency

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-I10** | The system shall detect that an activity has been modified by another member since the current member began editing it, shall reject the overwrite, shall preserve the other member's change, shall retain the current member's unsaved input, and shall report the conflict so that the current member can review the current version before resubmitting. Nothing is merged. | `UC-I2` E4, `UC-C1` E1, `AC-I8` |
| **FR-I11** | The system shall reject a change that removes information required for an activity, and shall not save it until the information is supplied. | `UC-I2` E3 |
| **FR-I12** | The system shall report that an activity is no longer available when a member attempts to act on one that has been removed, and shall refresh the itinerary. | `UC-I2` E2, `UC-I3` E1, `UC-I4` E1 |
| **FR-I13** | The system shall discard uncommitted itinerary changes when a member cancels, restoring the previously saved state. | `UC-I1` A3, `UC-I2` A3, `UC-I3` A3 |
| **FR-I14** | The system shall reject an activity that would share a name, ignoring case and surrounding spaces, or a start time with another activity already scheduled on the same day of the same trip, and shall say which of the two applies. The rule governs both adding and editing, and an activity is not compared against itself when edited. The comparison is made against the date submitted, so moving an activity to another day is checked against that day. Activities with no start time are exempt from the start-time half. | `UC-I1` E3, `UC-I2` E5, `AC-I13`—`AC-I16`, decision 32 |

> `FR-I10` is the Concurrency requirement named in the README. It is stated here from the
> itinerary's point of view; the mechanism that realises it is `FR-C2` in §5A, and the two must
> not diverge. It is realised in Sprint 2 by Junyang Chen, while the rest of §3 is realised in
> Sprint 1 by Shutong Cai — the only place in the project where a requirement owner differs
> from the use-case owner.
>
> Realising `FR-I10` requires a version column on the activity record. It is not a Sprint 2
> addition: the column must exist in the Sprint 1 schema (INFRA-5) or the Sprint 1 tables will
> have to be altered after they were agreed.

---

## 4. Map

**Use cases:** `UC-M1 View Daily Itinerary on Interactive Map`, `UC-M2 Search Places and Autocomplete POI`, `UC-M3 Geocode and Cache POI Metadata`

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-M1** | The system shall present a selected day's located activities on a map as markers numbered in itinerary order, with the path between them. | `UC-M1` main flow, `AC-M1` |
| **FR-M2** | The system shall present a summary of an activity when its marker is selected. | `UC-M1` main flow |
| **FR-M3** | The system shall identify activities with no resolved location as having incomplete location details, shall offer a way to resolve them, and shall still present the remaining activities. | `UC-M1` A1, `AC-M2` |
| **FR-M4** | The system shall present candidate places matching a partially entered search term as the member types, and shall replace them when the term is refined. | `UC-M2` main flow, A3, `AC-M8` |
| **FR-M5** | The system shall create an activity for a selected candidate place on a chosen day, recording its location without manual entry. | `UC-M2` main flow, `AC-M4` |
| **FR-M6** | The system shall resolve a destination or search term into candidate places with coordinates, as a single shared capability serving both place search and AI drafting. | `UC-M3` main flow |
| **FR-M7** | The system shall report an empty result set distinctly from a service failure to the function that requested place data. | `UC-M3` A1, E1, `AC-M7` |
| **FR-M8** | The system shall keep the itinerary fully usable, including manual activity entry, when the map or place service is unavailable. | `UC-M1` E1, `UC-M2` E1 |
| **FR-M9** | The system shall retain resolved place data for a term and shall reuse it while it remains valid, without issuing a further request to the Map / POI Service. | `UC-M3` A2, `AC-M9` |

---

## 5. Weather

**Use case:** `UC-W1 Check Weather`

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-W1** | The system shall present the weather conditions and forecast for the trip's destination against each day of the itinerary. | `UC-W1` main flow, `AC-W1` |
| **FR-W2** | The system shall request weather data from the external Weather Service from the back end only, so that no credential reaches the client. | `UC-W1` main flow, `NFR-3` |
| **FR-W3** | The system shall reuse stored weather data for a destination and date range while it remains valid, without issuing a further request. | `UC-W1` A2, `AC-W3` |
| **FR-W4** | The system shall present an explicit no-data state for trip dates beyond the available forecast window and for destinations the Weather Service cannot resolve, while presenting the remaining dates normally; for a destination that cannot be resolved, it shall offer to confirm the destination in the trip's details. | `UC-W1` A1, E3, `AC-W2`, `AC-W6` |
| **FR-W6** | The system shall obtain the forecast for the coordinates of the city recorded with the trip where there is one, and shall resolve the destination's name only where there is not; a review's forecast (`UC-R1`) shall be obtained the same way. | `UC-W1` main flow, `UC-R1`, decision 38 |
| **FR-W5** | The system shall display the itinerary in full when the Weather Service is unavailable, times out or returns an error, shall report in the weather area that the information is temporarily unavailable, and shall offer a retry. | `UC-W1` E1, E2, `AC-W5` |

---

## 5A. Concurrency

**Use cases:** `UC-C1 Optimistic Concurrency Control for Itinerary Editing`,
`UC-C2 Conflict Resolution UI`, `UC-C3 Real-Time Edit Presence & Notification Badge`

### 5A.1 Optimistic concurrency control

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-C1** | The system shall issue a version marker with each activity it provides for editing, and shall require that marker to be returned with any change to that activity. | `UC-C1` main flow, E3 |
| **FR-C2** | The system shall reject a change whose version marker does not match the activity's stored version, shall preserve the other member's change, shall retain the submitting member's unsaved input, and shall report the conflict. | `UC-C1` E1, `AC-C1`, `AC-C2`, `AC-C3`. Same behaviour as `FR-I10` |
| **FR-C3** | The system shall not combine two concurrent versions of an activity. A stored version shall change only through an explicit resubmission by a member. | `UC-C2` main flow, `AC-C8` |
| **FR-C4** | The system shall store a change and advance the activity's version when the submitted version marker matches. | `UC-C1` main flow, `AC-C4` |
| **FR-C5** | The system shall accept a resubmission made against the current version after a conflict. | `UC-C1` A2, `AC-C5` |

### 5A.2 Conflict resolution

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-C6** | The system shall report a rejected save in terms that identify the affected activity and state that another member changed it. | `UC-C2` main flow, `AC-C6` |
| **FR-C7** | The system shall present the currently stored version of the activity alongside the member's unsaved input, and shall let the member choose between reapplying their input and discarding it. | `UC-C2` main flow, `AC-C7` |
| **FR-C8** | The system shall leave the stored version unchanged when a member discards their own input after a conflict. | `UC-C2` A1, `AC-C9` |
| **FR-C9** | The system shall report that an activity was removed, rather than offering a resubmission path, when the conflict arose from its deletion. | `UC-C2` A2, `UC-C1` E2 |

### 5A.3 Presence and change notification

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-C10** | The system shall present, to a member viewing a trip's itinerary, the other members who currently have that itinerary open. | `UC-C3` main flow, `AC-C10` |
| **FR-C11** | The system shall indicate to a member with the itinerary open that the shared itinerary has changed, and shall allow them to refresh to the current version. | `UC-C3` main flow, `AC-C11` |
| **FR-C12** | The system shall withdraw a member's presence when they leave the itinerary, and shall withdraw presence that can no longer be confirmed after a bounded interval. | `UC-C3` A2, E2 |
| **FR-C13** | The system shall keep the itinerary fully readable and editable, and shall continue to reject conflicting saves, when presence and change notification are unavailable. | `UC-C3` E1, `AC-C12`, `NFR-4` |
| **FR-C14** | The system shall not modify any itinerary data as a result of presenting or withdrawing presence. | `UC-C3` `AC-C13` |

> **Presence is not conflict protection.** `FR-C10`–`FR-C12` reduce how often members collide;
> they do not prevent collisions. Protection is `FR-C2`, which does not depend on the presence
> channel. `FR-C13` states this explicitly because it is the likeliest thing to be asked in the
> tutor Q&A.

---

## 6. AI Draft

**Use case:** `UC-D1 Generate Draft Itinerary`

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-D1** | The system shall produce a proposed day-by-day itinerary covering the trip's dates from the trip's stored parameters — destination, dates, group size, budget, stated interests and already-scheduled activities — together with an optional natural-language brief supplied by the member. | `UC-D1` main flow, A1, `AC-D1` |
| **FR-D2** | The system shall ground a draft in retrieved place data around the city the trip's destination identifies — the city recorded with the trip where there is one, otherwise the single city its name and country resolve to — before submitting the request to the LLM Service, and shall not call the LLM Service when the destination identifies no city or more than one. | `UC-D1` main flow steps 4–5, E5, `AC-D14`, `FR-T50` |
| **FR-D3** | The system shall present a proposal as a preview distinct from the shared itinerary, and shall write nothing to the shared itinerary until a member accepts it. | `AC-D2` |
| **FR-D4** | The system shall add the accepted activities to the shared itinerary on acceptance, where they become visible to every member of the trip. | `AC-D3` |
| **FR-D5** | The system shall allow a member to accept part of a proposal, and shall add only the accepted activities. | `UC-D1` A2, `AC-D5` |
| **FR-D6** | The system shall add accepted activities alongside existing ones, removing and overwriting none of them. | `UC-D1` A5, `AC-D6` |
| **FR-D7** | The system shall allow a member to regenerate or discard a proposal, leaving the shared itinerary unchanged in both cases. | `UC-D1` A3, A4 |
| **FR-D8** | The system shall not call the LLM Service when place data cannot be retrieved, and shall report that drafting is temporarily unavailable while manual itinerary editing remains available. | `UC-D1` E3, `AC-D9` |
| **FR-D9** | The system shall report that drafting is temporarily unavailable when the LLM Service is unavailable, times out or returns a response that cannot be interpreted as an itinerary, shall write nothing, and shall keep manual itinerary editing available. | `UC-D1` E1, E2, `AC-D7` |
| **FR-D10** | The system shall detect that the shared itinerary, or the trip's destination, has changed while a proposal was being previewed, and on acceptance shall report the conflict rather than overwriting, in the manner defined by `FR-C2`. | `UC-D1` E4, `AC-D8`, `AC-D20` |
| **FR-D11** | Where place verification is available, the system shall ask the LLM Service for the places that distinguish the destination, informed by the brief, the stated interests and the dates; shall keep only those the Map / POI Service finds within a stated distance of the city, taking every coordinate from that service; shall place them ahead of the other candidates; and shall present no proposal when fewer than two are found or when the proposal leaves them out. Where verification is unavailable, the system shall draft from the retrieved candidates alone. | `UC-D1` main flow step 6, A8, E6, `AC-D10`, `AC-D11` |
| **FR-D12** | When a draft is requested from a recommended destination (`FR-T41`), the system shall pass the recommendation's outline and cost assumptions to the LLM Service as preferences, shall keep the trip's destination and dates authoritative, and shall present no proposal that leaves a day of the trip without an activity, naming the days that were missing. | `UC-D1` A6, E6, `AC-D12` |
| **FR-D13** | When the places that distinguish a destination describe a region, the system shall plan for driving and say so in each activity's notes, shall state the estimated drive from the previous stop, and shall present no proposal with more than four stops or more than four hours of driving in a day, or with less than two hours at a stop beyond the drive to it. | `UC-D1` A7, E6, `AC-D13` |
| **FR-D14** | The system shall state the trip, dates and number of days a draft will cover before it is generated, and shall state afterwards which part of a supplied brief was not applied and what the member can do instead. | `AC-D15`, `AC-D16` |
| **FR-D15** | The system shall present a proposal's activity names and notes in English, keeping a place's own name as supplied; shall keep the numbering it gives places for the LLM Service out of anything a member reads; and shall credit the place and city-lookup providers in the same view as the proposal. | `AC-D17`, `AC-D18`, `AC-D19` |

---

## 7. AI Review *(should-have)*

**Use case:** `UC-R1 Review Itinerary`

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-R1** | The system shall examine a trip's scheduled activities and report the problems it identifies — activities too far apart to reach in the time allowed, overloaded or empty days, and activities scheduled against unfavourable forecasts — grouped by the day each finding affects. | `UC-R1` main flow, `AC-R1` |
| **FR-R2** | The system shall make no change to the shared itinerary as a result of a review. | `AC-R2` |
| **FR-R3** | The system shall obtain the forecast for the trip dates and take it into account when identifying problems. | `UC-R1` main flow step 3, `AC-R3` |
| **FR-R4** | The system shall report that an itinerary appears sound when no problems are found, rather than presenting an empty report. | `UC-R1` A1, `AC-R4` |
| **FR-R5** | The system shall still report distance and scheduling findings when the forecast is unavailable for some or all trip dates, and shall state which dates could not be assessed for weather. | `UC-R1` A2, E3, `AC-R5` |
| **FR-R6** | The system shall report that review is temporarily unavailable when the LLM Service is unavailable, times out or returns a response that cannot be interpreted as findings, and shall keep the itinerary fully usable. | `UC-R1` E1, E2, `AC-R6` |
| **FR-R7** | The system shall report that there is nothing to review and shall make no request to the LLM Service when the itinerary has no scheduled activities. | `UC-R1` E4, `AC-R7` |
| **FR-R8** | The system shall name the activities each finding concerns and shall let the member open each one in the itinerary from the report. | `UC-R1` A3, `AC-R11` |

---

## 8. Expenses

**Use cases:** `UC-E1 Record Expense`, `UC-E2 Calculate Share`, `UC-E3 Settle Up`

A settlement transfer moves through three states: `proposed`, computed from the current balances;
`pending`, once the payer has marked it as sent; and `settled`, once the recipient has confirmed
receipt. It counts against the outstanding balances until it is `settled`. A disputed transfer is
not a fourth state: it is back at `proposed` with the payer's claim to have sent it still on the
record, and `FR-E11` and `FR-E17` are the two ways a dispute ends.

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-E1** | The system shall allow a trip member to record a shared expense with an amount, a category, a payer and the participants who share it. | `UC-E1` main flow |
| **FR-E16** | The system shall define the set of spending categories — `Transport`, `Accommodation`, `Food & Dining`, `Activities`, `Shopping` — shall require every expense to carry exactly one of them, and shall not accept a category outside that set. | `UC-E1` main flow, E3, `AC-E14` |
| **FR-E2** | The system shall divide a recorded expense evenly among its participants such that the shares together account for the full amount. | `UC-E2` main flow, `AC-E4` |
| **FR-E3** | The system shall update each participant's running balance by their share and shall make the updated balances available to all trip members. | `UC-E1` main flow, `AC-E1` |
| **FR-E4** | The system shall allow an expense to be associated with a scheduled activity, and shall present the association wherever the expense is listed. | `UC-E1` A2, `AC-E6` |
| **FR-E5** | The system shall reject an expense whose amount is missing or is not a valid number, recording no expense and changing no balance. | `UC-E1` E1, `AC-E2` |
| **FR-E6** | The system shall require at least one participant before an expense can be recorded, and shall reject the calculation otherwise. | `UC-E1` E2, `UC-E2` E1, `AC-E5` |
| **FR-E7** | The system shall record an expense that takes total spending past the trip's group budget and shall warn the member, without blocking the entry. | `UC-E1` A3, `AC-E3` |
| **FR-E8** | The system shall determine each member's net position across all recorded expenses — what they have paid on behalf of others, less their own share — and present it as an amount owed or an amount due. | `UC-E3` main flow, `AC-E7` |
| **FR-E9** | The system shall compute a set of transfers that brings every member's balance to zero, and no set smaller than the minimum required to do so. Each transfer shall name a payer, a recipient and an amount. | `UC-E3` main flow, `AC-E7` |
| **FR-E10** | The system shall allow the payer of a proposed transfer, and only the payer, to mark it as sent, shall record it as pending, and shall continue to count the amount in the outstanding balances. | `UC-E3` main flow, E3, `AC-E8`, `AC-E12` |
| **FR-E11** | The system shall allow the recipient of a transfer its payer has marked as sent, and only the recipient, to confirm receipt — including a transfer the recipient has since disputed — shall record the transfer as settled, and shall make the change visible to all trip members. | `UC-E3` main flow, A5, E3, `AC-E11`, `AC-E12`, `AC-E15` |
| **FR-E12** | The system shall return a pending transfer to proposed when its recipient states that the money has not arrived, shall keep the amount in the outstanding balances, and shall retain the record that the payer had marked it as sent. | `UC-E3` A4, `AC-E13` |
| **FR-E13** | The system shall exclude settled transfers from the outstanding balances and shall not propose them again when the transfers are recomputed. | `UC-E3` A2, E2, `AC-E10` |
| **FR-E14** | The system shall report that there is nothing to settle when a trip has no recorded expenses or all balances are zero, and shall propose no transfer. | `UC-E3` A1, E1, `AC-E9` |
| **FR-E15** | The system shall continue to include a person who is no longer a member in the balances and the computed transfers where expenses recorded during their membership leave a balance involving them, so that the ledger stays whole. Membership cannot end while such a balance exists (`FR-T21`, `FR-T33`); this requirement holds the ledger together for records that predate that rule. | `UC-E3` A3, `FR-T20`, `FR-T34` |
| **FR-E17** | The system shall allow the payer of a transfer they have marked as sent, and only the payer, to withdraw that claim, shall return the transfer to proposed with no record of having been sent, shall keep the amount in the outstanding balances, and shall make the amount available to the recomputed transfers. | `UC-E3` A6, E3, `AC-E16`, `AC-E12` |

> **Settlement moves no money.** `FR-E10`, `FR-E11`, `FR-E12` and `FR-E17` record what each
> party says happened outside the system. The system holds no funds and integrates with no
> payment provider; see §12. Requiring both sides is deliberate: a payer's own claim does not
> clear what they owe, or a member could settle their balance by asserting a payment nobody
> received.
>
> `FR-E12` and `FR-E17` are each about one party's own statement: the recipient says the money
> has not arrived, the payer says it did not go through. Neither decides the other's, and
> neither changes what is owed — the balances come from the recorded expenses (`FR-E8`), so a
> debt is forgiven by changing what was recorded and not by withdrawing a payment claim.

---

## 9. Budget

**Use case:** `UC-B1 View Budget Summary`

A trip carries two kinds of budget. The **group budget** is the party's agreed total, optionally
allocated across the fixed set of spending categories defined by `FR-E16` (`FR-T26`), and is
measured against the shared expenses
recorded on the trip. A **personal budget** is held by each member, set when they created or
joined the trip (`FR-T27`, `FR-T28`), and is measured against that member's own share of the
spending. The two are independent: a personal budget is not a share of the group budget.

### 9.1 Group budget

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-B1** | The system shall present a trip's group budget, the amount spent, the remaining budget and the breakdown of spending by category. | `UC-B1` main flow, `AC-B1` |
| **FR-B2** | The system shall present the full group budget with an amount spent of zero and an empty category breakdown when no expenses have been recorded. | `UC-B1` A1, `AC-B2` |
| **FR-B3** | The system shall present a negative remaining group budget as an overrun rather than as zero. | `UC-B1` A2, `AC-B3` |
| **FR-B4** | The system shall present spending totals and indicate that no group budget has been set when the trip has no recorded group budget. | `UC-B1` E1 |
| **FR-B6** | The system shall present, for each of the spending categories defined by `FR-E16`, what has been spent in it against its allocation. | `UC-B1` main flow, `AC-B4`, `FR-E16` |
| **FR-B7** | The system shall mark a category whose spending exceeds its allocation as over that allocation, including where the trip as a whole remains within its group budget. | `UC-B1` A3, `AC-B4` |

### 9.2 Personal budgets

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-B8** | The system shall present, for each member of a trip, their personal budget, their share of the recorded spending and what remains of their personal budget. | `UC-B1` main flow, `AC-B5` |
| **FR-B9** | The system shall mark a member whose share of the spending exceeds their personal budget as having exceeded it, and shall block nothing as a result. | `UC-B1` A4, `AC-B5` |
| **FR-B10** | The system shall present each member's personal budget independently of the trip's group budget, deriving neither from the other. | `UC-B1` main flow, `AC-B5` |
| **FR-B12** | The system shall allow a trip member to change their own personal budget at any point in the trip's life, and shall allow no member to change another member's. | `UC-B1` A6, `AC-B8`, decision 42 |
| **FR-B13** | The system shall leave recorded expenses, the shares derived from them and the balances between members unchanged when a personal budget is changed, altering only what remains of that member's personal budget and whether they have exceeded it. | `UC-B1` A6, `AC-B8`, decision 42 |

### 9.3 Contribution and settlement position

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-B11** | The system shall present, for each member, the amount they have paid out on the group's behalf alongside their own share of the spending, and shall make both visible to every member of the trip. | `UC-B1` main flow, `AC-B6` |

### 9.4 Read-only

| ID | Requirement | Source |
| --- | --- | --- |
| **FR-B5** | The system shall not modify any trip, itinerary or expense information as a result of presenting a budget summary. Revising one's own personal budget (`FR-B12`) is an action a member takes, not a consequence of presenting the summary, and it modifies nothing beyond that figure (`FR-B13`). | `UC-B1` postcondition, `AC-B7` |

---

## 10. Non-Functional Requirements

Reproduced from `Use-Case-Specification.md` §11. This document and that one state the same five
requirements; neither is authoritative over the other.

| ID | Requirement | Verified by |
| --- | --- | --- |
| **NFR-1** | Core API endpoints respond within 500 ms under normal load. "Core" means endpoints served from the application's own data. Endpoints whose response time is bounded by an external service — `UC-M3`, `UC-W1`, `UC-T7`, `UC-D1`, `UC-R1` — are excluded and are governed by the timeout set in INFRA-6 instead. | INFRA-11, Sprint 3 |
| **NFR-2** | Passwords are stored as BCrypt hashes. | INFRA-4, Sprint 1 |
| **NFR-3** | All third-party API keys are held server-side and never reach the client. | INFRA-6 (Sprint 1), INFRA-13 (Sprint 3) |
| **NFR-4** | Failure of any external service degrades gracefully and does not break the rest of the application. | `FR-M8`, `FR-W5`, `FR-D8`, `FR-D9`, `FR-R6`, `FR-C13` |
| **NFR-5** | The interface is responsive across desktop, tablet and mobile. | INFRA-12, Sprint 3 |
| **NFR-6** | Every page belonging to a trip is reachable from every other in one step, and the page in view is identifiable. | `UI-1`, Sprint 3 |
| **NFR-7** | Colour, spacing, type and elevation are defined once and shared, so that a value cannot differ between two pages. | `INFRA-16`, Sprint 3 |

Each module records how it degrades, as step 6 of `docs/EXTERNAL-SERVICE-PATTERN.md` requires. The two shapes
below are deliberate rather than inconsistent: where the feature is supplementary, the failure is reported
inside a successful response so the rest of the view still renders; where the feature cannot be delivered at
all without the provider, the request fails.

| Module | External service | On failure |
| --- | --- | --- |
| Weather (`UC-W1`) | OpenWeatherMap | `200 OK` with `WeatherResponse.status` set to `SERVICE_UNAVAILABLE`; the itinerary still renders (`FR-W5`, `AC-W5`) |
| Map — place search (`UC-M2`, `UC-M3`) | Photon | `503 Service Unavailable`; manual activity entry stays available, so the itinerary remains usable (`FR-M8`) |
| Map — daily map (`UC-M1`) | none | served from stored activity coordinates, so no provider can fail it |
| AI Draft (`UC-D1`), AI Review (`UC-R1`) | LLM: Claude through OpenRouter, with Gemini as the backup | `503 Service Unavailable`; nothing is written and the itinerary stays fully editable (`FR-D8`, `FR-D9`, `FR-R6`). The same response covers a provider that cannot be reached and one whose answer cannot be read, because both leave the member in the same position. When Claude cannot be reached, is down or refuses the account, the same request is sent to Gemini once before this response is given; a rate limit or an unreadable answer is not passed to Gemini. Without a Claude key, Gemini answers alone. |

Presence and change notification (`UC-C3`) calls no external service, but `FR-C13` gives it the same property:
the itinerary stays fully readable and editable, and conflicting saves are still rejected, when presence is
unavailable.

---

## 11. Traceability

### 11.1 Requirement to use case

| Epic | Requirements | Use cases | Sprint | Owner |
| --- | --- | --- | --- | --- |
| Accounts | `FR-A1`–`FR-A5` | `UC-A1`, `UC-A2` | 1 | Jialin Zheng |
| Trips | `FR-T1`–`FR-T22`, `FR-T25`–`FR-T30`, `FR-T35`–`FR-T37` | `UC-T1`–`UC-T5` | 1 | Jialin Zheng |
| Trips (leaving) | `FR-T31`–`FR-T34` | `UC-T6` | 2 | Jialin Zheng |
| Trips (destination choice) | `FR-T38`–`FR-T44` | `UC-T7`, `UC-T10` | 3 | Jialin Zheng |
| Trips (imagery) | `FR-T45`–`FR-T49`, `FR-T52` | `UC-T8`, `UC-T9` | 3 | Shutong Cai |
| Itinerary | `FR-I1`–`FR-I9`, `FR-I11`–`FR-I14` | `UC-I1`–`UC-I4` | 1 | Shutong Cai |
| Itinerary (concurrency) | `FR-I10` | `UC-I2` E4 | 2 | Junyang Chen |
| Concurrency | `FR-C1`–`FR-C14` | `UC-C1`–`UC-C3` | 2 | Junyang Chen |
| Map | `FR-M1`–`FR-M9` | `UC-M1`–`UC-M3` | 2 | Junyang Chen |
| Weather | `FR-W1`–`FR-W6` | `UC-W1` | 1 | Molin Li |
| Trips (destination identity) | `FR-T50`, `FR-T51` | `UC-T1`, `UC-W1`, `UC-D1` | 3 | Jialin Zheng |
| AI Draft | `FR-D1`–`FR-D15` | `UC-D1` | 3 | Molin Li |
| AI Review | `FR-R1`–`FR-R8` | `UC-R1` | 3 | Molin Li |
| Expenses | `FR-E1`–`FR-E7`, `FR-E16` | `UC-E1`, `UC-E2` | 2 | Yashi Zhu |
| Expenses (settlement) | `FR-E8`–`FR-E15`, `FR-E17` | `UC-E3` | 3 | Yashi Zhu |
| Budget | `FR-B1`–`FR-B11` | `UC-B1` | 3 | Yashi Zhu |

**Totals:** 148 functional requirements, 7 non-functional requirements, 29 use cases.

> **How these are counted, so the next person can check rather than trust.** The functional
> total is the number of `FR-` rows in sections 1 to 9; the use case total is the number of `UC-`
> specifications in the use case document. Both figures were wrong until they were last
> recounted — 112 against the 138 rows there were then, and 27 against 29 use cases — because
> each was updated by hand when requirements were added, and more than once it was not. The
> hundred and thirty-ninth row is `FR-E17`, added here.
>
> **`FR-T23` and `FR-T24` are not missing requirements: they were never assigned.** The gap has
> been there since the requirements were first written and nothing was ever removed. These
> numbers are identifiers rather than an ordering — the rows in section 2 are grouped by subject
> and their numbers do not run in sequence — so the gap costs nothing and closing it by
> renumbering would change what existing references mean. What did cost something was the table
> above claiming `FR-T1`–`FR-T30` as a range, which implied two requirements a reader cannot
> find; it now names the two spans that exist.
>
> **`FR-I14`** was a requirement no epic claimed. It belongs to the Itinerary epic, where
> decision 32 put the rule it states.

`FR-T50` and `FR-T51` sit in section 2.6 with the rest of destination choice, but have their
own row above. The identity is written when a trip is created or its destination changed, and
read by the forecast, the draft and the review, so it spans three epics. It was built in
`UC-T10` by the Trips owner, whose name the row carries; the coordinate-only version built in
parallel for the draft was withdrawn so that the trips table has one definition (decision 38
in the Use Case Specification).

Trip imagery sits with the Itinerary owner rather than the Trips owner. `FR-T45` is largely a
schema column and an upload path, and this project has twice lost work that spanned two modules
because the requirement said what the system should do without saying who would do it — the
weather interface and `FR-M3`. A named owner is worth more here than a tidy epic boundary.

The previous edition of this document stated 78 functional requirements; the actual count was
76. The figure above is 76 + 14 (`FR-C`) + 1 (`FR-M9`) + 9 (`FR-T17`–`FR-T25`) = 100, and has
    been counted rather than carried forward. `FR-I10` and `FR-C2` state the same behaviour from two viewpoints and are
    counted once each, as separate identifiers, because both are referenced from board cards.

### 11.2 Requirements realised by infrastructure work

Some requirements are met by shared infrastructure rather than by a single feature module. These
are the requirement references used in the `Infrastructure` epic's definitions of done.

| Infrastructure story | Sprint | Owner | Requirements |
| --- | --- | --- | --- |
| INFRA-4 Security configuration | 1 | Jialin Zheng | `FR-A4`, `NFR-2` |
| INFRA-6 External-service calling pattern | 1 | Molin Li | `FR-W2`, `FR-W5`, `NFR-3`, `NFR-4` |
| INFRA-11 Performance verification | 3 | Jialin Zheng | `NFR-1` |
| INFRA-12 Responsive layout verification | 3 | Junyang Chen | `NFR-5` |
| INFRA-13 LLM key and quota handling | 3 | Molin Li | `FR-D8`, `FR-D9`, `NFR-3`, `NFR-4` |

| INFRA-14 Schema extension for Sprint 2 modules | 2 | Shutong Cai | `FR-E1`–`FR-E7`, `FR-M5` |
| Schema extension for settlement | 3 | *(unassigned)* | `FR-E10`–`FR-E13` |

> **Settlement needs storage that does not exist yet.** A transfer carries a state — proposed,
> pending, settled — and `FR-E13` requires settled ones to be excluded from later recomputation.
> Neither is possible against the Sprint 1 schema, which records each participant's share but not
> whether it has been discharged. This is not covered by INFRA-14, whose scope is the Sprint 2 modules.

> The activity version column required by `FR-C1` and `FR-I10` is delivered in the Sprint 1
> schema (INFRA-5), not in INFRA-14, because adding it later would mean altering tables the
> group had already agreed. INFRA-14 covers only what Sprint 2 introduces: the `Expense` and
> `ExpenseSplit` tables and the activity coordinate fields.

### 11.3 Sprint coverage

| Sprint | Requirements in scope |
| --- | --- |
| 1 | `FR-A1`–`FR-A5`, `FR-T1`–`FR-T30`, `FR-T35`–`FR-T37`, `FR-I1`–`FR-I9`, `FR-I11`–`FR-I13`, `FR-W1`–`FR-W5` |
| 2 | `FR-M1`–`FR-M9`, `FR-E1`–`FR-E7`, `FR-E16`, `FR-I10`, `FR-C1`–`FR-C14`, `FR-T31`–`FR-T34` |
| 3 | `FR-D1`–`FR-D15`, `FR-R1`–`FR-R8`, `FR-B1`–`FR-B11`, `FR-E8`–`FR-E15`, `FR-E17`, `FR-T38`–`FR-T52`, `FR-W6` |

---

## 12. Out of Scope

The following are explicitly not requirements of this system. They are recorded here so that a
reader does not have to infer their absence.

- Real-time operational-transform co-editing, and character-level broadcasting of what a member
  is typing. Simultaneous edits are handled by optimistic concurrency (`FR-I10`, `FR-C2`) — a
  conflicting save is rejected and reported, **never merged** (`FR-C3`).
- Live cursors. Presence itself is **in scope** (`FR-C10`–`FR-C12`): a member sees who else has
  the itinerary open and is told when it changes, but not where anyone's cursor is.
- Payment processing. The system computes what the group owes and records that a transfer has
  been made (`FR-E8`–`FR-E11`), but holds no funds, moves no money and integrates with no payment
  provider.
- Multi-city trips. A trip carries one destination, and the forecast follows it (`FR-T1`,
  `FR-W1`). An itinerary that moves between cities across the trip's days is not currently a
  requirement; see §13 item 10.
- Third-party sign-in. Accounts are created and authenticated by this system alone (`FR-A1`,
  `FR-A3`); federated identity is not a requirement.
- Generated commentary outside the two AI use cases. AI drafts an itinerary (`FR-D1`) and reviews
  one (`FR-R1`). Budget advice and spending insight are not requirements; the budget summary
  presents figures, not interpretation.
- Member-defined spending categories. The set is fixed (`FR-E16`) so that an allocation and the
  spending counted against it always refer to the same category.
- Weighted or custom expense splits. A recorded expense is divided evenly among the participants
  selected for it (`FR-E2`). Selecting who shares an expense already covers the identified cases;
  per-participant weights are not a requirement.
- Booking of flights, accommodation or activities.
- Native mobile applications.
- Scraping of social-media platforms.
- An administrator or content-moderation role. There is no back-office actor. `Trip Owner` is
  scoped to a single trip and has exactly two exclusive capabilities — revoking an invitation
  link (`FR-T7`) and removing a member (`FR-T17`).
- A member leaving a trip of their own accord. Removal is initiated by the owner only
  (`FR-T17`); see §13 item 9.
- Delivery of invitations to an external channel. An invitation is a shareable link (`FR-T5`).

---

## 13. Open Items

These affect requirements and are unresolved at the time of writing. Each should be closed before
the Week 6 project proposal.

| # | Item | Affects |
| --- | --- | --- |
| 1 | ~~`View Itinerary` is used as a relationship target but no use case carries that name.~~ **Closed.** All references now name `UC-T3 View Trip`, matching the diagram. | `UC-T3`, `UC-W1`, `UC-M1` |
| 2 | ~~`UC-C3` requires a server-to-client push mechanism.~~ **Closed.** Polling, chosen in the Sprint 2 concurrency work. The client sends a heartbeat to `POST /api/trips/{tripId}/presence?since={revision}` every ten seconds; the response carries the current revision, the other active members, and whether another member committed a change after `since`. A member is dropped thirty seconds after their last heartbeat, and `DELETE` withdraws them immediately. Presence is held in memory on the running application server, so it does not survive a restart and does not span instances — acceptable because `FR-C13` requires the itinerary to stay fully usable when presence is unavailable. | `UC-C3`, `FR-C11`, `FR-C13` |
| 3 | ~~A removed member's balance stays on the record but nothing settles it.~~ **Closed.** Membership now ends only once nothing is outstanding (`FR-T21`, `FR-T33`), so no one leaves a trip with a balance for the settlement to be unable to clear. The earlier closure — that `FR-E15` keeps a removed member party to the computed transfers — did not hold: every action on a transfer requires current membership, so a removed payer could not mark one sent and a removed recipient could not confirm one, and the transfer stayed open for good. | `FR-T20`, `FR-T21`, `FR-T33`, `FR-E15` |
| 4 | ~~There is no way for a member to leave a trip voluntarily.~~ **Closed.** See item 15. | `UC-T6` |
| 5 | ~~Confirm that only membership freezes at the start date.~~ **Closed.** Nothing freezes at the start date: editing, expense recording, invitation and removal all remain open (`FR-T25`). | `FR-T25` |
| 6 | `UC-T5` adds a seventh Trips use case to Sprint 1, all owned by Jialin Zheng, who already holds 6 of the sprint's 11 use-case stories. Confirm the sprint still fits. | Sprint 1, board |
| 7 | ~~Expense splitting is even only.~~ **Closed.** Even split only; weighted and custom shares are out of scope. Selecting who shares an expense already covers the identified cases. | `FR-E2`, §12 |
| 10 | **Single versus multi-city trips, and a destination the forecast can resolve.** `FR-T1` records one destination and `FR-W1` retrieves one forecast for it. A trip whose itinerary moves between cities, with each day's weather following the city the group is in, would change `FR-T1`, `FR-W1`–`FR-W5`, the Map requirements and the schema. Held at single-destination. **Sprint 3 added a second half to this item, measured rather than argued:** a destination is stored as text and `trips` has no coordinates, so an ambiguous name resolves to whichever city the weather provider prefers — `Sydney, Canada` returns the forecast for Sydney, Australia, while `Sydney, Nova Scotia, Canada` resolves correctly. `UC-T7`, `UC-T10` and the place autocomplete now feed names into that field from outside, which makes an ambiguous one more likely rather than less. Both halves wanted the same thing: the chosen place's coordinates stored on the trip, so that neither a forecast nor a map has to re-resolve a name. ~~Needs an owner; the schema change is INFRA's.~~ **Second half closed by `FR-T50` and decision 38** (built in `UC-T10` by Jialin Zheng), which records the identity of the selected city on the trip; `FR-W6` and `FR-D2` read its coordinates where it is present, the forecast falls back to resolving the name where it is not, and a draft requires the name to resolve to exactly one city. **The multi-city half remains open.** | `FR-T1`, `FR-T50`, `FR-W1`, `FR-W6`, `FR-M1`, `UC-T7`, `UC-T10`, schema |
| 17 | ~~`group_size` has no column and cannot be persisted.~~ **Closed.** The column landed in the Itinerary epic’s Activity PR (`ac96b66`) and the mapping in PR #19 (`ac02587`): `model/Trip.java` maps `group_size` as an `Integer`, and `CreateTripRequest`/`TripResponse` carry `groupSize`. Both are on `main`, so `FR-T1` records the value and `FR-D1` can read it. | `FR-T1`, `FR-D1`, `UC-T1` |
| 16 | ~~The schema stores a category as free text.~~ **Closed.** Enforced in both places. The `ExpenseCategory` enum restricts what the application will accept, and INFRA-14 adds `chk_expense_category` and `chk_budget_category` to the schema, so a direct SQL write cannot introduce a category outside `FR-E16` either. Note that `schema-v2.sql` is applied only when a database is created, so an existing volume must be recreated for the constraints to exist. | `FR-E16`, schema |
| 11 | ~~**Storage for settlement.**~~ **Closed.** `settlement_transfers` carries a transfer's payer, recipient, amount, status and the times it was sent and received; it landed in SCRUM-148 (PR #49) and `UC-E3`'s own actions were built on it in PR #53. The schema document holds the table. | `FR-E10`, `FR-E11`, §11.2, PR #49 |
| 12 | ~~Who may mark a transfer as paid.~~ **Closed.** The payer marks it as sent (`FR-E10`), the recipient confirms receipt (`FR-E11`), and it is settled only once both have. | `FR-E10`, `FR-E11` |
| 13 | ~~The removal window versus settlement.~~ **Closed.** Removal is open for the whole life of the trip (`FR-T25`), but an unsettled balance blocks it (`FR-T21`) and leaving is held to the same rule (`FR-T33`). A member stays in the settlement while anything is outstanding, which is what lets both sides clear it (`FR-T30`). | `FR-T21`, `FR-T25`, `FR-T30`, `FR-T33` |
| 15 | ~~Voluntary departure.~~ **Closed.** Added as `UC-T6 Leave Trip` (`FR-T31`–`FR-T34`), subject to the same balance rule as removal. | `UC-T6`, `FR-T31` |
| 14 | **Personal budgets are now required at join time** (`FR-T28`). `UC-T4` is a Sprint 1 use case and its board card does not mention this. The requirement is recorded here; aligning the board and the implementation is a separate matter. | `FR-T28`, `UC-T4`, board |
