# Use-Case Specification

**ELEC5619 Object-Oriented Application Frameworks — Semester 2**
**Project:** AI-Powered Collaborative Trip Planner
**Group:** ELEC5619_Practical05_Group_3

---

## 0. Document Conventions

### 0.1 Numbering

| Level | Format | Example |
| --- | --- | --- |
| Use case | `UC-<epic><n>` | `UC-W1` |
| Acceptance criterion | `AC-<epic><n>` | `AC-W1` |
| Alternate flow | `A<n>` (within a use case) | `A1` |
| Exception flow | `E<n>` (within a use case) | `E1` |

Epic prefixes are unique across the whole project. Numbering restarts within each
epic; it is never renumbered globally. Once an identifier has been referenced from a
JIRA ticket, a branch name or the project proposal it is not reused or reassigned —
if a use case is removed its number is retired rather than backfilled.

Each acceptance criterion names the flow it covers, e.g. `AC-W2 (A1)`.

### 0.2 Epic prefixes and ownership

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

The owner column names who owns the epic. Two use cases within Trips are owned by someone else,
and say so in their own tables: `UC-T8` and `UC-T9` sit with Shutong Cai, because trip imagery is
largely a schema column and an upload path, and this project has twice lost work that spanned two
modules without a single name against it.

Two further JIRA epics carry work that has no use-case form: `Infrastructure` (SCRUM-75)
and `Project Deliverables` (SCRUM-77). They are described in `JIRA-看板规划.md` and have no
prefix here.

The short epic names above are the canonical labels: a requirement, a board card and a
branch always share one of them. Several JIRA epics carry a longer descriptive summary on
the board (for example `Budget: Trip budget overview`); the short name remains the label
used in identifiers.

### 0.3 Actors

**Human actors**

| Actor | Description |
| --- | --- |
| `Visitor` | An unauthenticated person. Can only register or log in. |
| `Registered User` | An authenticated person. Generalises to `Trip Member`. |
| `Trip Member` | A registered user who belongs to a trip. Holds equal editing rights on that trip, and may invite others to it. |
| `Trip Owner` | A trip member who created the trip. Specialises `Trip Member`; additionally revokes invitation links and removes members. |

Generalisation: `Registered User` → `Trip Member` → `Trip Owner`.

**External system actors** — all placed outside the system boundary. Every call to them
originates from the back end so that credentials never reach the client.

| Actor | Used by |
| --- | --- |
| `Map / POI Service` | `UC-M3 Geocode and Cache POI Metadata`, which is included by Map and AI Draft |
| `Weather Service` | Weather, AI Review |
| `LLM Service` | AI Draft, AI Review |

### 0.4 Scope decisions

- **No administrator role.** There is no back-office or content-moderation actor.
- **No real-time co-editing.** Simultaneous edits are handled by optimistic concurrency —
  a conflicting save is rejected and reported, **never merged**. Operational-transform or
  CRDT-style merging of concurrent edits remains out of scope (`UC-C2`, `AC-C8`).
- **Concurrency is an epic of its own.** It is modelled as three use cases — `UC-C1`
  optimistic control, `UC-C2` conflict resolution, `UC-C3` presence and change notification
  — in §10. `UC-I2` E4 remains as the narrative exception flow, but the mechanism is
  defined in `UC-C1` and referenced from there.
- **Presence is in scope.** Members see who else currently has the trip's itinerary open,
  and are notified when the shared itinerary changes (`UC-C3`). This reverses an earlier
  decision; see §12 decision 5. Live cursors and character-level edit broadcasting remain
  out of scope — presence is per-member and per-itinerary, not per-keystroke.
- **Invitations are in-app shareable links.** No message is dispatched to an external
  channel, so no notification service actor is required.
- **Spending categories are a fixed set**, defined by the system rather than entered by members:
  `Transport`, `Accommodation`, `Food & Dining`, `Activities`, `Shopping`. Every expense carries
  exactly one of them, and the group budget is allocated across the same set (decision 28).
- **Budgets exist at two levels.** A group budget allocated across spending categories, and a
  personal budget held by each member and set when they create or join the trip. They are
  independent: the personal budget is not a share of the group budget (`UC-B1`, decision 19).
- **Leaving and removal are the same outcome with different initiators.** A member may leave of
  their own accord (`UC-T6`); the owner may remove someone (`UC-T5`). Neither is available to the
  trip owner on themselves, because a trip must always have an owner.
- **Removal and voluntary departure require completed settlement.** They remain available
  throughout the trip, but the member's outstanding balance must be zero and no transfer
  involving them may await confirmation or remain disputed. Financial history survives
  departure (`UC-T5`, `UC-T6`, `UC-E3` A3, decision 23).
- **Settlement is in scope; payment is not.** The system computes the minimal set of transfers
  that clears the group's balances and records when a member marks one as paid (`UC-E3`). It
  does not move money, hold funds, or integrate with any payment provider (decision 20).
- **A trip has one destination.** Multi-city trips, with the itinerary and the forecast moving
  between cities across the trip's days, are out of scope for now and remain an open question
  (§12 outstanding item 5).
- **No third-party sign-in.** Accounts are created and authenticated by this system alone
  (`UC-A1`, `UC-A2`); federated identity is out of scope.
- **AI is confined to two capabilities**, drafting an itinerary (`UC-D1`) and reviewing one
  (`UC-R1`). Generated commentary elsewhere in the product — budget advice, spending insight —
  is out of scope (decision 21).
- Descriptions stay at the conceptual level. Storage, protocol, framework and
  status-code decisions are deferred to design.

---

## 1. Accounts

### UC-A1: Register

| | |
| --- | --- |
| **Epic** | Accounts |
| **Actors** | Visitor (primary) |
| **Owner** | Jialin Zheng |
| **Sprint** | 1 |

**Brief description**
A visitor creates an account so that they can access the trip planning system.

**Preconditions** — The visitor is not logged in and does not have an account.

**Postconditions** — A new account exists and can be used to log in.

**Main flow**

1. The visitor opens the registration page.
2. The system presents the required registration fields.
3. The visitor enters the required account information.
4. The visitor submits the registration request.
5. The system validates the provided information.
6. The system creates the account and confirms that registration is complete.

**Alternate flows**

**A1 — Information revised before submission.** The visitor changes one or more entered
fields before submitting.

**Exception flows**

**E1 — Missing or invalid information.** The system identifies the affected fields and asks
the visitor to correct them. No account is created.
**E2 — Account already exists.** The provided identity is already associated with an
account. The system rejects the registration and informs the visitor.
**E3 — Registration cannot be completed.** The account cannot be created. The system informs
the visitor and no account exists.

**Acceptance criteria**

**AC-A1 — Successful registration** *(main flow)*
> **Given** a visitor who does not have an account
> **When** they submit valid registration information
> **Then** an account is created
> **And** the account can be used to log in

**AC-A2 — Invalid information is rejected** *(E1)*
> **Given** a visitor completing the registration form
> **When** required information is missing or invalid
> **Then** the affected fields are identified
> **And** no account is created

**AC-A3 — Duplicate account is rejected** *(E2)*
> **Given** an identity already associated with an existing account
> **When** a visitor submits a registration request using it
> **Then** the registration is rejected
> **And** no second account is created

---

### UC-A2: Log In

| | |
| --- | --- |
| **Epic** | Accounts |
| **Actors** | Registered User (primary) |
| **Owner** | Jialin Zheng |
| **Sprint** | 1 |

**Brief description**
A registered user authenticates in order to reach their account and the trips available to them.

**Preconditions** — The user has an account and is not currently logged in.

**Postconditions** — The user is authenticated and can reach the functions and trips available
to their account.

**Main flow**

1. The user opens the login page.
2. The system asks for credentials.
3. The user enters their credentials.
4. The user submits the login request.
5. The system verifies the credentials.
6. The system authenticates the user and grants access to their available trips.

**Alternate flows**

**A1 — Credentials revised before submission.** The user changes the entered credentials
before submitting.

**Exception flows**

**E1 — Invalid credentials.** The credentials cannot be verified. The system rejects the
attempt and informs the user.
**E2 — Incomplete credentials.** Required information is missing. The system asks the user
to complete it.
**E3 — Authentication cannot be completed.** Access is not granted and the user remains on
the login page.

**Acceptance criteria**

**AC-A4 — Successful authentication** *(main flow)*
> **Given** a registered user who is not logged in
> **When** they submit valid credentials
> **Then** they are authenticated
> **And** they can reach the trips they belong to

**AC-A5 — Invalid credentials are rejected** *(E1)*
> **Given** a user submitting credentials that cannot be verified
> **When** the login request is processed
> **Then** access is not granted
> **And** the user is informed that the attempt failed

**AC-A6 — Access is limited to the user's own trips** *(supports FR access control)*
> **Given** an authenticated user
> **When** they view their available trips
> **Then** only trips they belong to are listed

---

## 2. Trips

### UC-T1: Create Trip

| | |
| --- | --- |
| **Epic** | Trips |
| **Actors** | Registered User (primary) |
| **Owner** | Jialin Zheng |
| **Sprint** | 1 |

**Brief description**
A registered user creates a trip and records the basic information the group will plan
around — a name, destination, dates, group size, budgets and stated interests. The name is how
the trip is identified in a member's trip list, where several trips may share a destination.

Two budgets may be recorded. The **group budget** is shared by everyone and can be allocated
across spending categories; it is optional, because a group can plan a trip before it has agreed
what to spend — `UC-B1` E1 covers presenting a trip that has none. The creator's **personal
budget** is theirs alone and is required, because every member holds one (`UC-T4`) and the
budget summary reports each member's figure.

The group's stated interests are optional; they inform the AI draft (`UC-D1`) but nothing
depends on them being present.

The creator becomes the trip's owner.

**Preconditions** — The user is logged in.

**Postconditions** — A new trip exists; the creator is a member of it and holds owner rights —
that is, the ability to revoke invitation links (`UC-T2` A2) and to remove members (`UC-T5`);
the trip appears in the creator's trip list and its parameters are available to the itinerary,
map, weather, AI and expense functions. The creator's personal budget is recorded against their
membership.

**Main flow**

1. The user chooses to create a new trip.
2. The system presents the information required to create a trip.
3. The user enters a name for the trip.
4. The user enters the destination.
5. The user enters the start and end dates.
6. The user provides the group size, and optionally states the group's interests.
7. The user optionally sets a group budget and, if one is set, how it is allocated across
   spending categories.
8. The user sets their own personal budget for the trip.
9. The user reviews the entered information and submits the request.
10. The system validates the information.
11. The system creates the trip, records the creator's personal budget against their
    membership, and presents the trip's workspace to the user.

**Alternate flows**

**A1 — Information revised before submission.** The user modifies any of the entered values
before submitting.
**A2 — Creation cancelled.** The user abandons the process before submitting. No trip is created.

**Exception flows**

**E1 — Missing required information.** The system asks the user to complete the affected fields.
**E2 — Invalid travel dates.** The system reports that the dates are invalid and requests
corrected dates.
**E3 — Other invalid information.** The trip is not created until the information is corrected.

**Acceptance criteria**

**AC-T1 — Trip is created with its parameters** *(main flow)*
> **Given** a logged-in user
> **When** they submit a valid name, destination, date range and group size
> **Then** a trip is created with those parameters
> **And** the creator is a member of it with owner rights
> **And** the trip appears in their trip list under its name

**AC-T29 — A group budget and interests are optional** *(main flow)*
> **Given** a user creating a trip
> **When** they submit without a group budget, without interests, or without either
> **Then** the trip is still created
> **And** the absent values are recorded as unset rather than as zero or an empty string

**AC-T28 — A trip must be named** *(main flow, E1)*
> **Given** a user creating a trip
> **When** they submit without a name
> **Then** the trip is not created
> **And** the user is asked to supply one

**AC-T21 — The creator's personal budget is recorded** *(main flow)*
> **Given** a user creating a trip
> **When** they set their own personal budget and submit
> **Then** that amount is recorded against their membership of the trip
> **And** it is separate from the trip's group budget

**AC-T30 — A group budget may be allocated in part** *(main flow)*
> **Given** a member creating a trip with a group budget
> **When** they allocate amounts to some of the `FR-E16` categories, totalling less than that budget
> **Then** the trip is created with those allocations
> **And** the categories left out carry no allocation

**AC-T31 — Allocations cannot exceed the group budget or stand without one** *(main flow, E3)*
> **Given** a member creating a trip
> **When** their category allocations total more than the group budget, or they allocate categories on a
> trip with no group budget
> **Then** the trip is not created
> **And** the reason is reported

**AC-T2 — Invalid dates are rejected** *(E2)*
> **Given** a user creating a trip
> **When** the entered travel dates are invalid
> **Then** the dates are reported as invalid
> **And** no trip is created

**AC-T3 — Cancellation leaves no trace** *(A2)*
> **Given** a user part-way through creating a trip
> **When** they cancel before submitting
> **Then** no trip is created

---

### UC-T2: Invite Member

| | |
| --- | --- |
| **Epic** | Trips |
| **Actors** | Trip Member (primary); Trip Owner (revocation, A2) |
| **Owner** | Jialin Zheng |
| **Sprint** | 1 |

**Brief description**
Any member of a trip obtains a shareable invitation link for it, which they pass to the people
they want to plan with. The link is the invitation; the system does not deliver it. Revoking a
link is reserved to the trip owner.

**Preconditions** — The member is logged in and belongs to the trip.

**Postconditions** — A valid invitation link exists for the trip. Trip membership is unchanged
until someone redeems it (`UC-T4`).

**Main flow**

1. The member opens a trip they belong to.
2. The member chooses to invite others.
3. The system produces a shareable invitation link for the trip.
4. The system presents the link to the member, who shares it outside the system.

**Alternate flows**

**A1 — Link already exists.** A valid link has already been produced for this trip. The system
presents the existing link to whichever member asks for it, rather than producing another.
**A2 — Link revoked.** The trip owner revokes the current link so that it can no longer be
redeemed. Existing members are unaffected. A new link can be produced afterwards, by any member.
**A3 — Revocation attempted by a non-owner.** A member who is not the trip owner attempts to
revoke the link. The system declines and the link remains valid.

**Exception flows**

**E1 — Link cannot be produced.** The system informs the member. No link exists and trip
membership is unchanged.

**Acceptance criteria**

**AC-T4 — Any member can produce a shareable link** *(main flow)*
> **Given** a member viewing a trip they belong to
> **When** they choose to invite others
> **Then** a shareable invitation link for that trip is presented to them
> **And** this does not depend on whether they created the trip

**AC-T5 — Membership is unchanged until redemption** *(main flow)*
> **Given** an invitation link has been produced
> **When** no one has redeemed it
> **Then** the trip's membership is unchanged

**AC-T6 — Revocation prevents further joins** *(A2)*
> **Given** an invitation link that the trip owner has revoked
> **When** someone attempts to redeem it
> **Then** they do not become a member of the trip
> **And** existing members retain their access

**AC-T14 — Only the owner can revoke** *(A3)*
> **Given** a member of a trip who did not create it
> **When** they attempt to revoke the trip's invitation link
> **Then** the revocation is declined
> **And** the link remains valid

---

### UC-T3: View Trip

| | |
| --- | --- |
| **Epic** | Trips |
| **Actors** | Trip Member (primary) |
| **Owner** | Jialin Zheng |
| **Sprint** | 1 |

**Brief description**
A member views the trips they belong to and opens the shared workspace of a selected trip.

**Preconditions** — The user is logged in.

**Postconditions** — The selected trip's information is displayed. Viewing modifies nothing.

**Main flow**

1. The user opens their available trips.
2. The system identifies the trips the user belongs to and lists them.
3. The user selects a trip.
4. The system verifies that the user is a member of it.
5. The system displays the trip's shared workspace, from which the other trip functions are reachable.

**Alternate flows**

**A1 — No trips available.** The user belongs to no trips. The system presents an empty list.
**A2 — Another trip selected.** The user returns to the list and selects a different trip.

**Exception flows**

**E1 — Unauthorised access.** The user attempts to open a trip they do not belong to. Access
is denied and no trip information is displayed.
**E2 — Trip unavailable.** The selected trip is no longer available. The system informs the
user and returns them to the list.

**Acceptance criteria**

**AC-T7 — Members see their own trips** *(main flow)*
> **Given** a user who belongs to one or more trips
> **When** they open their available trips
> **Then** those trips are listed
> **And** selecting one opens its shared workspace

**AC-T8 — Viewing does not modify** *(main flow)*
> **Given** a member viewing a trip
> **When** they take no editing action
> **Then** the trip's information is unchanged

**AC-T9 — Non-members are denied** *(E1)*
> **Given** a trip the user does not belong to
> **When** the user attempts to open it
> **Then** access is denied
> **And** none of the trip's information is displayed

---

### UC-T4: Join Trip

| | |
| --- | --- |
| **Epic** | Trips |
| **Actors** | Registered User (primary) |
| **Owner** | Jialin Zheng |
| **Sprint** | 1 |

**Brief description**
A person who has received an invitation link redeems it and becomes a member of the trip,
gaining the same editing rights as everyone else in the group. Joining includes setting their
own personal budget, because every member holds one.

**Preconditions** — The person holds an invitation link.

**Postconditions** — The person is a member of the trip, holds a personal budget for it, and
can open its shared workspace.

**Main flow**

1. The person opens the invitation link.
2. The system identifies the trip the link refers to and checks that the link is still valid.
3. The system confirms that the person is authenticated.
4. The system presents the trip's basic details and asks the person to set their personal
   budget for it.
5. The person sets their personal budget and confirms that they are joining.
6. The system adds the person to the trip's membership with that personal budget.
7. The system opens the trip's shared workspace.

**Alternate flows**

**A1 — Not logged in.** The person is not authenticated. They register (`UC-A1`) or log in
(`UC-A2`) first, and the flow then resumes from step 4.
**A2 — Already a member.** The person already belongs to the trip. No duplicate membership is
created, their existing personal budget is left untouched, and the system simply opens the
trip's workspace.
**A3 — Joining abandoned.** The person closes the link without setting a personal budget. No
membership is created.

**Exception flows**

**E1 — Link invalid or revoked.** The system reports that the invitation is no longer valid.
The person does not become a member and no trip information is displayed.
**E2 — Trip unavailable.** The trip the link refers to is no longer available. The system
informs the person.

**Acceptance criteria**

**AC-T10 — Redeeming a link grants membership** *(main flow)*
> **Given** an authenticated person holding a valid invitation link
> **When** they open the link, set their personal budget and confirm
> **Then** they become a member of that trip
> **And** they can open its shared workspace

**AC-T22 — A joining member holds a personal budget** *(main flow, A3)*
> **Given** an authenticated person redeeming a valid invitation link
> **When** they are asked to set their personal budget
> **Then** membership is granted only once an amount has been provided
> **And** that amount is recorded against their membership

**AC-T11 — Authentication is required first** *(A1)*
> **Given** an unauthenticated person holding a valid invitation link
> **When** they open the link
> **Then** they are asked to register or log in
> **And** they become a member only once authenticated

**AC-T12 — Invalid links grant nothing** *(E1)*
> **Given** an invitation link that is invalid or has been revoked
> **When** a person opens it
> **Then** they do not become a member
> **And** none of the trip's information is displayed

**AC-T13 — No duplicate membership** *(A2)*
> **Given** a person who already belongs to the trip
> **When** they open the invitation link again
> **Then** no second membership is created

---

### UC-T5: Remove Member

| | |
| --- | --- |
| **Epic** | Trips |
| **Actors** | Trip Owner (primary) |
| **Owner** | Jialin Zheng |
| **Sprint** | 1 |

**Brief description**
The trip owner removes a member from the trip. The removed person loses access to the trip's
workspace. What they contributed while they were a member — activities they added, expenses
they recorded — remains part of the trip's record, together with their expense shares and
settled transfers (`UC-E3`).

Removal is available for the whole life of the trip, including while the group is travelling,
but only after the member's outstanding balance is zero and no transfer involving them is
awaiting confirmation or under dispute. Both payer and recipient must remain members while
finishing those transfers. The owner cannot override this rule by acknowledging a debt.

The system previews the current outstanding amount and asks for one confirmation when that
amount is zero. On confirmation it rechecks both the balance and unfinished transfers before
removing the membership. Anything still outstanding blocks removal (`A2`).

**Preconditions** — The owner is logged in, the trip exists, and the person to be removed is a
member of it other than the owner.

**Postconditions** — The person is no longer a member and can no longer reach the trip. Nothing
was outstanding between them and the group, or the removal would not have gone through. The
trip's itinerary and expense records are unchanged, and what they spent still counts towards the
trip's totals.

**Main flow**

1. The owner opens the trip's member list.
2. The owner selects a member and chooses to remove them.
3. The system previews the member's current outstanding balance. A non-zero amount blocks
   confirmation (`A2`).
4. For a zero outstanding balance, the system asks the owner to confirm removal.
5. The owner confirms.
6. Under the shared trip lock, the server rechecks the outstanding balance and transfers
   involving the member. A non-zero balance or a transfer awaiting confirmation or under
   dispute blocks removal (`A2`).
7. If both checks pass, the system removes the membership while retaining the lock.
8. The system presents the updated member list; the removed person can no longer open the trip.

**Alternate flows**

**A1 — Removal cancelled.** The owner cancels the confirmation. Membership is unchanged.
**A2 — Member to be removed has something unfinished.** The system states it and declines the
removal. Two things count: an outstanding balance, and a transfer the member is party to that
neither side has finished with — one awaiting confirmation, or one under dispute. The second is
not implied by the first. A member who claimed to have sent a payment, and whom a later expense
then left owed the same amount, nets out to zero with that payment still waiting; removing them
there would strand it, because confirming it moves the balances again and every action on a
transfer requires current membership. They stay in the trip, and those transfers stay open to
both sides (`UC-E3`). The position as it stands at the moment of the attempt is what decides
this, not a figure the owner was shown earlier.
**A3 — Removed person rejoins.** The person redeems a valid invitation link again and becomes a
member once more, following `UC-T4`. Removal does not blacklist them, and any balance they
carried is still theirs.
**A4 — Trip is under way.** Removal proceeds as it does before the trip starts. The itinerary and
the expense ledger keep the removed member's contributions, so the group's record of what
actually happened stays intact.

**Exception flows**

**E1 — Removal attempted by a non-owner.** A member who is not the trip owner attempts to remove
someone. The system declines and membership is unchanged.
**E2 — Owner attempts to remove themselves.** The system declines, so that a trip is never left
without an owner.
**E3 — Person is no longer a member.** They were removed or left in the meantime. The system
reports this and refreshes the member list.

**Acceptance criteria**

**AC-T15 — The owner can remove a member** *(main flow)*
> **Given** a trip owner viewing the member list
> **When** they remove another member and confirm
> **Then** that person is no longer a member of the trip
> **And** they can no longer open the trip's workspace

**AC-T16 — Only the owner can remove** *(E1)*
> **Given** a member of a trip who did not create it
> **When** they attempt to remove another member
> **Then** the removal is declined
> **And** the trip's membership is unchanged

**AC-T17 — The owner cannot be removed** *(E2)*
> **Given** a trip owner
> **When** removal of the owner is attempted
> **Then** it is declined
> **And** the trip still has an owner

**AC-T18 — Contributions survive removal** *(main flow, A2)*
> **Given** a member who has added activities and recorded expenses
> **When** they are removed from the trip
> **Then** those activities remain on the itinerary
> **And** those expenses and the resulting balances remain visible to the trip

**AC-T19 — An unsettled balance blocks removal** *(A2)*
> **Given** a member whose share of recorded expenses is unsettled
> **When** the owner chooses to remove them
> **Then** the outstanding amount is stated
> **And** the removal is declined
> **And** they are still a member of the trip
> **And** the decision is made on the position as it stands, not on a figure the owner was shown earlier
> **And** the owner can remove them once that balance has been settled

**AC-T19a — A net balance of zero is not enough on its own** *(A2)*
> **Given** a member who has marked a transfer as sent and is waiting on the recipient, or whose
> transfer is under dispute
> **And** a later expense has brought their outstanding balance back to zero
> **When** the owner attempts to remove them, or they attempt to leave
> **Then** the attempt is declined and the unfinished transfer is named
> **And** they remain able to act on that transfer
> **And** the same holds whether they are its payer or its recipient

**AC-T20 — Inviting and removal stay open after the trip starts** *(`UC-T2`, A4)*
> **Given** a trip whose start date has been reached
> **When** a member obtains an invitation link and someone redeems it
> **Then** that person becomes a member of the trip
> **And** the owner can still remove a member

**AC-T23 — Settling up is what makes removal possible** *(A2, `UC-E3` A3)*
> **Given** a member with an unsettled balance
> **When** the transfers between them and the group are sent and confirmed
> **Then** their outstanding balance is zero
> **And** the owner can now remove them
> **And** their expenses, their shares and the resulting ledger stay on the trip

---

### UC-T6: Leave Trip

| | |
| --- | --- |
| **Epic** | Trips |
| **Actors** | Trip Member (primary) |
| **Owner** | Jialin Zheng |
| **Sprint** | 2 |

**Brief description**
A member leaves a trip of their own accord. This is the same outcome as removal (`UC-T5`) with a
different initiator: the person loses access, and their contributions, expense shares and
settled transfers stay on the trip's record. Departure requires a zero outstanding balance and
no transfer involving them awaiting confirmation or under dispute.

Leaving exists because plans change and the alternative is worse — a member who no longer wants
to be part of a trip has to ask the owner to remove them, which is awkward precisely when the
group is least inclined to be accommodating. The trip owner cannot leave, for the same reason
they cannot be removed: a trip must always have an owner.

**Preconditions** — The member is logged in and belongs to the trip. They are not its owner.

**Postconditions** — The person is no longer a member and can no longer reach the trip. Nothing
was outstanding between them and the group, or the departure would not have gone through. The
trip's itinerary and expense records are unchanged, and what they spent still counts towards the
trip's totals.

**Main flow**

1. The member opens the trip and chooses to leave it.
2. The system previews their current outstanding balance. A non-zero amount blocks
   confirmation (`A1`).
3. For a zero outstanding balance, the system asks the member to confirm departure.
4. The member confirms.
5. Under the shared trip lock, the server rechecks the outstanding balance and transfers
   involving the member. A non-zero balance or a transfer awaiting confirmation or under
   dispute blocks departure (`A1`).
6. If both checks pass, the system removes the membership while retaining the lock.
7. The system returns the member to their trip list; the trip is no longer in it.

**Alternate flows**

**A1 — Leaving member has something unfinished.** The system states it and declines the
departure, on the same two counts as `UC-T5` A2: an outstanding balance, or a transfer they are
party to that is awaiting confirmation or under dispute. They stay in the trip, and those
transfers stay open to both sides (`UC-E3`). Once nothing remains they can leave. Leaving is
held to the same rule as removal, so owing money is not a way out of a trip.
**A2 — Leaving cancelled.** The member cancels the confirmation. Membership is unchanged.
**A3 — Rejoining.** The person redeems a valid invitation link again and becomes a member once
more, following `UC-T4`. Leaving does not bar them, and any balance they carried is still theirs.

**Exception flows**

**E1 — The owner attempts to leave.** The system declines, so that a trip is never left without
an owner, and states that the trip's owner cannot leave it.
**E2 — No longer a member.** They were removed in the meantime. The system reports this and
returns them to their trip list.

**Acceptance criteria**

**AC-T24 — A member can leave** *(main flow)*
> **Given** a member of a trip who is not its owner
> **When** they choose to leave and confirm
> **Then** they are no longer a member of the trip
> **And** they can no longer open its workspace
> **And** the trip no longer appears in their trip list

**AC-T25 — The owner cannot leave** *(E1)*
> **Given** the owner of a trip
> **When** they attempt to leave it
> **Then** the attempt is declined
> **And** the trip still has an owner

**AC-T26 — An unsettled balance blocks leaving** *(A1)*
> **Given** a member with an unsettled balance who chooses to leave
> **When** they confirm
> **Then** the outstanding amount is stated
> **And** the departure is declined
> **And** they are still a member of the trip
> **And** they can leave once that balance has been settled and no transfer of theirs is still open

**AC-T27 — What a departing member leaves behind** *(main flow, A1)*
> **Given** a member who has added activities and recorded expenses, and who owes nothing and is owed nothing
> **When** they leave the trip
> **Then** those activities remain on the itinerary
> **And** their expenses and the shares they created stay on the trip
> **And** the group's spending totals are unchanged by their departure

---

### UC-T7: Suggest Trending Destinations

| | |
| --- | --- |
| **Epic** | Trips |
| **Actors** | Registered User (primary), Trending Data Service (external system) |
| **Owner** | Jialin Zheng |
| **Sprint** | 3 |

**Brief description**
A user beginning a trip sees a short list of destinations currently drawing attention, so that an
empty field offers somewhere to start.

**Preconditions** — The user is authenticated and has opened the trip creation form.

**Postconditions** — The destination field holds a value, or does not. No trip is created and no
other trip parameter is affected.

**Main flow**

1. The user opens the trip creation form.
2. The system retrieves currently popular destinations from an external source.
3. The system presents them in the destination field before the user has entered anything.
4. The user selects one.
5. The system fills the destination field with it.

**Alternate flows**

**A1 — The user types instead.** The user enters two or more characters. The suggestions are
replaced by place search results (`UC-M2`), and the flow continues there.
**A2 — The user ignores the suggestions.** The user types a destination of their own. The trip is
created as it is today.

**Exception flows**

**E1 — Suggestions unavailable.** The external source cannot be reached, times out, or returns
nothing. No suggestions are shown. The destination field and the rest of the form remain fully
usable, and no error interrupts trip creation — a suggestion is an offer, and an offer that cannot
be made is not a failure the user needs to act on.

**Acceptance criteria**

**AC-T32 — Suggestions appear before typing** *(main flow)*
> **Given** a user opens the trip creation form
> **When** the destination field is empty and has focus
> **Then** a short list of suggested destinations is shown

**AC-T33 — Selecting a suggestion fills only the destination** *(main flow)*
> **Given** the suggestion list is shown
> **When** the user selects one
> **Then** the destination field holds that destination
> **And** no other field on the form has changed

**AC-T34 — Typing returns to place search** *(A1)*
> **Given** the suggestion list is shown
> **When** the user types two or more characters
> **Then** place search results replace the suggestions

**AC-T35 — Unavailable suggestions do not block trip creation** *(E1)*
> **Given** the trending source is unavailable
> **When** the user opens the trip creation form
> **Then** no suggestions are shown
> **And** the user can still enter a destination and create the trip

---

### UC-T10: Recommend Destinations

| | |
| --- | --- |
| **Epic** | Trips |
| **Actors** | Registered User (primary), LLM Service, Map / POI Service (external systems) |
| **Owner** | Jialin Zheng |
| **Sprint** | 3 |
| **Relationships** | Creates the trip as `UC-T1 Create Trip` does; followed by `UC-D1 Generate Draft Itinerary` (`A6` there) |

**Brief description**
A user who has not decided where to go describes their constraints and receives three candidate
destinations. Each is one verified city, with the reasons it was proposed, a day-by-day outline,
a cost estimate in five categories and an outline route. Choosing one creates the trip and starts
a draft of its activities from that outline.

**Preconditions** — The user is authenticated, and destination recommendation is configured on
the server.

**Postconditions** — If a proposal was chosen, a trip exists for that city and those dates with
the user as its owner, and a draft preview may be on screen. Nothing is written to the trip's
itinerary until a draft is accepted through `UC-D1`. If none was chosen, nothing is stored.

**Main flow**

1. The user opens destination recommendations.
2. The user supplies a departure city, the number of travellers, travel dates covering one to
   fourteen days and a group budget, and optionally a country and their own personal budget.
3. The system submits those constraints to the LLM Service.
4. The LLM Service returns three candidate destinations, each with a city, its country and
   region, the reasons for it, a summary for each day of the trip, a cost range in each of five
   categories and an outline route.
5. The system identifies each candidate as exactly one city through the Map / POI Service, and
   checks that every day is outlined and that the budget range is the sum of the five cost
   ranges.
6. The system presents the three, those within the group budget first and then the closest
   over it.
7. The user selects one.
8. The system asks for the user's personal budget if it was not supplied, and creates the trip
   for the verified city, the dates, the travellers and the group budget, with the user as its
   owner.
9. The system requests a draft from the chosen proposal's outline (`UC-D1` A6) and presents it
   for preview.

**Alternate flows**

**A1 — The user discards the proposals.** None is selected. No trip is created and nothing is
stored.
**A2 — A country is specified.** The user supplies a country filter, and every proposal is within
it.
**A3 — The user requests another set.** The previous proposals are discarded and the flow resumes
from step 3.
**A4 — Too few proposals fit the budget.** Fewer than three realistic destinations fit the group
budget. The closest over-budget alternatives are included, after those that fit, rather than
three being forced under it.
**A5 — The user closes the draft preview.** The trip is kept and the preview is discarded. A draft
can be generated for the same trip later; closing it does not create a second trip.
**A6 — City verification interrupted.** Identifying the cities times out or is unavailable after
the LLM Service has answered. Repeating the same request within five minutes reuses that answer
rather than asking for a new one.

**Exception flows**

**E1 — Recommendation unavailable.** Recommendation is not configured, or the LLM Service cannot be
reached, times out or refuses for rate limiting. The system reports that recommendation is
unavailable. Popular destinations on Home and entering a destination directly remain available.
**E2 — Unusable response.** The answer is incomplete or inconsistent: a day not outlined, a cost
category missing, totals that are not the sum of their parts, a destination repeated, one outside
the country filter, or a city that cannot be identified. The system reports which and asks the
user to try again.
**E3 — No suitable destinations.** No three suitable options can be proposed. The system suggests
a larger budget, different dates or a wider country filter.
**E4 — Whether the trip was created is unknown.** The request to create the trip loses its
response. The system does not repeat it, and asks the user to check their trips before trying
again, so that a trip is never created twice.

**Acceptance criteria**

**AC-T36 — Three proposals, each explained** *(main flow)*
> **Given** a user supplies a departure city, the number of travellers, dates and a budget
> **When** they request recommendations
> **Then** three candidate destinations are returned
> **And** each carries its reasons, an outline route, a summary for every day of the trip and a
> cost range in each of five categories
> **And** each proposal's budget range is the sum of its five cost ranges

~~**AC-T37 — Selection prefills rather than creates** *(main flow, A1)*~~
*Superseded by `AC-T47` (decision 41): selecting a proposal creates the trip.*

**AC-T38 — A stated country is respected** *(A2)*
> **Given** a user supplies a country filter
> **When** proposals are returned
> **Then** every proposal is within that country

**AC-T39 — Failure leaves manual entry available** *(E1)*
> **Given** the LLM Service is unavailable or returns an unusable response
> **When** the user requests recommendations
> **Then** the failure is reported
> **And** the user can still create a trip by entering a destination

**AC-T47 — Selecting a proposal creates the trip and starts its draft** *(main flow, A5)*
> **Given** three proposals are shown
> **When** the user selects one, supplying their personal budget if they had not
> **Then** a trip is created for that city and those dates, with the user as its owner
> **And** a draft is requested from that proposal's outline and presented for preview
> **And** closing the preview keeps the trip

**AC-T48 — Every proposal is one identified city** *(main flow step 5, E2)*
> **Given** the LLM Service names a destination
> **When** proposals are presented
> **Then** each is identified as exactly one city, with its region and country
> **And** a trip created from it records that city's identity (`FR-T50`)

**AC-T49 — Proposals that fit the budget come first** *(main flow step 6, A4)*
> **Given** proposals have been returned
> **When** they are presented
> **Then** those whose estimated maximum is within the group budget come first
> **And** any over-budget alternatives follow, closest first

**AC-T50 — A trip is never created twice** *(A5, E4)*
> **Given** the outcome of creating a trip from a proposal is unknown, or a draft for it failed
> **When** the user tries again
> **Then** the creation request is not repeated automatically
> **And** retrying the draft uses the trip that already exists

> `UC-T10` chooses a destination and creates the trip; it still does not plan one. The day-by-day
> outline it returns is handed to `UC-D1` as a preference (`A6` there), and the activities are
> proposed, previewed and accepted there, against real places. This is also why a brief given to
> `UC-D1` cannot change a trip's destination or dates: by then the trip exists and every member can
> see it, so a sentence that redirected it would leave the itinerary header describing one trip
> and its contents another. Choosing where to go belongs here, before the trip does.

---

### UC-T8: Set a Trip Cover Image

| | |
| --- | --- |
| **Epic** | Trips |
| **Actors** | Trip Owner (primary) |
| **Owner** | Shutong Cai |
| **Sprint** | 3 |

**Brief description**
The owner attaches an image to a trip, shown wherever the trip is listed or headed.

**Preconditions** — The user is authenticated and owns the trip.

**Postconditions** — The trip has a cover image, or it has the one it had before.

**Main flow**

1. The owner chooses an image while creating or editing the trip.
2. The system checks it against the size limit.
3. The system stores it and attaches it to the trip.
4. The image appears wherever the trip is listed or headed.

**Alternate flows**

**A1 — No image supplied.** The trip is created and displayed without one. A cover image is
optional and nothing depends on it.
**A2 — The image is replaced.** The owner attaches a different image. The previous one is
discarded.

**Exception flows**

**E1 — Image too large.** The image exceeds the stored size limit. The system refuses it, states
the limit, and leaves any existing cover image in place.
**E2 — Not the owner.** A member who does not own the trip is offered no control to set or replace
the image.

**Acceptance criteria**

**AC-T40 — The owner can attach a cover image** *(main flow)*
> **Given** the owner of a trip
> **When** they attach an image within the size limit
> **Then** the image is stored
> **And** it appears wherever the trip is listed or headed

**AC-T41 — Only the owner can change it** *(E2)*
> **Given** a member of a trip who is not its owner
> **When** they view the trip
> **Then** no control to set or replace the cover image is offered

**AC-T42 — An oversized image is refused clearly** *(E1)*
> **Given** an image above the size limit
> **When** the owner attempts to attach it
> **Then** the attempt is refused
> **And** the limit is stated
> **And** any existing cover image is unchanged

**AC-T43 — A trip without a cover image is unaffected** *(A1)*
> **Given** a trip with no cover image
> **When** it is listed or opened
> **Then** it is presented without loss of function

---

### UC-T9: Share a Trip Album

| | |
| --- | --- |
| **Epic** | Trips |
| **Actors** | Trip Member (primary) |
| **Owner** | Shutong Cai |
| **Sprint** | 3 *(lowest priority in this epic)* |
| **Relationships** | Depends on `UC-T8` for storage and upload |

**Brief description**
Members add images to a shared album for the trip, visible to everyone on it.

**Preconditions** — The user is authenticated and belongs to the trip.

**Postconditions** — The album holds the images members have added.

**Main flow**

1. A member opens the trip's album.
2. The member adds one or more images, each optionally with a title and the date it was taken.
3. The system stores them against the trip.
4. Every member of the trip can see them.

**Alternate flows**

**A1 — A member removes an image they added.** The image is removed from the album.
**A2 — The album is empty.** The album is presented as empty rather than as an error.

**Exception flows**

**E1 — Image too large.** As `UC-T8` E1: refused, the limit stated, the album unchanged.
**E2 — Removing another member's image.** A member is offered no control to remove an image added
by someone else.
**E3 — Title or date out of bounds.** A title longer than 150 characters, or a date outside the
trip's dates, is refused with the reason stated, and the image is not added.

**Acceptance criteria**

**AC-T44 — Any member can add, and everyone sees** *(main flow)*
> **Given** a member of a trip
> **When** they add an image to the album
> **Then** every member of that trip can see it

**AC-T45 — Only the contributor can remove** *(A1, E2)*
> **Given** an image added by one member
> **When** another member views the album
> **Then** no control to remove that image is offered to them
> **And** the member who added it can remove it

**AC-T46 — An empty album is presented as empty** *(A2)*
> **Given** a trip whose album holds no images
> **When** a member opens it
> **Then** it is shown as empty
> **And** nothing is reported as an error

**AC-T51 — An image can carry a title and the day it was taken** *(main flow, E3)*
> **Given** a member adds an image
> **When** they give it a title of at most 150 characters, a date within the trip's dates, or
> neither
> **Then** the image is added with what they gave
> **And** a longer title or a date outside the trip is refused with the reason, and the image is
> not added

> This use case reuses the storage and upload path `UC-T8` establishes. It is specified so that the
> dependency is recorded, and is the first thing to withdraw if `UC-T8` is not delivered: a second
> storage path for the same kind of data would cost more than the feature is worth.

---

## 3. Itinerary

> **Relationship note:** The itinerary is reached through `UC-T3 View Trip`, whose main flow
> opens the trip's shared workspace. `UC-T3` is the base use case **«extend»**ed by
> `UC-W1 Check Weather` and by the Map epic's `UC-M1`. There is no separate `View Itinerary`
> use case; earlier drafts used that name as a relationship target without defining it, and
> `UC-T3` is what the diagram has always resolved it to.

### UC-I1: Add Activity

| | |
| --- | --- |
| **Epic** | Itinerary |
| **Actors** | Trip Member (primary) |
| **Owner** | Shutong Cai |
| **Sprint** | 1 |

**Brief description**
A member adds a planned activity — an attraction, a meal, an event — to a specific day of
the trip's shared itinerary.

**Preconditions** — The user is logged in and is a member of an existing trip.

**Postconditions** — The activity appears on the selected day of the shared itinerary and is
visible to all trip members.

**Main flow**

1. The member opens a trip and enters the itinerary.
2. The system displays the current itinerary organised by trip date.
3. The member chooses to add an activity to a specific day.
4. The system asks for the activity details.
5. The member enters a name, date, start time and location, and optionally notes.
6. The system checks that the required information is present and that the date falls within
   the trip period.
7. The member confirms the activity.
8. The system adds it to the selected day, positioned according to its start time.
9. The updated itinerary is available to all trip members.

**Alternate flows**

**A1 — Activity without a fixed time.** The member leaves the start time unspecified. The
activity is added to the day as unscheduled and can be given a time later.
**A2 — Day changed during entry.** The member selects a different valid trip date before
confirming; the activity is added to that day instead.
**A3 — Cancelled.** The member cancels before confirming. No activity is created.

**Exception flows**

**E1 — Required information missing.** The system reports which information is missing. The
activity is not created until it is supplied.
**E2 — Date outside the trip period.** The system reports that the date lies outside the trip
and requires a valid date.
**E3 — Activity not distinguishable within its day.** Another activity on the same day of the
same trip already carries the name, compared without regard to case or surrounding spaces, or the start
time being submitted. The system rejects the activity and says which of the two clashed, so that the
member can rename it or move it. An activity with no start time is compared on name only.

**Acceptance criteria**

**AC-I1 — Activity is added to the shared itinerary** *(main flow)*
> **Given** a member viewing a trip's itinerary
> **When** they add an activity with a name, date and time within the trip period
> **Then** the activity appears on that day
> **And** it is visible to all members of the trip

**AC-I2 — Activities are ordered by start time** *(main flow)*
> **Given** a day that already contains scheduled activities
> **When** a new timed activity is added to that day
> **Then** it is positioned according to its start time

**AC-I3 — Unscheduled activities are supported** *(A1)*
> **Given** a member adding an activity without a start time
> **When** they confirm it
> **Then** it appears on the day as unscheduled
> **And** a time can be assigned to it later

**AC-I4 — Dates outside the trip are rejected** *(E2)*
> **Given** a member adding an activity
> **When** the chosen date falls outside the trip period
> **Then** the date is reported as invalid
> **And** no activity is created

**AC-I13 — A clashing name or start time is rejected** *(E3)*
> **Given** a day of a trip that already holds an activity
> **When** a member adds another activity to that day carrying the same name, differing only in case or
> surrounding spaces, or carrying the same start time
> **Then** the activity is not created
> **And** the member is told which of the two clashed

**AC-I14 — Unscheduled activities coexist when their names differ** *(E3)*
> **Given** a day of a trip that already holds an activity with no start time
> **When** a member adds another activity to that day with no start time and a different name
> **Then** both activities exist on that day
> **And** neither is reported as a clash

---

### UC-I2: Edit Activity

| | |
| --- | --- |
| **Epic** | Itinerary |
| **Actors** | Trip Member (primary) |
| **Owner** | Shutong Cai |
| **Sprint** | 1 (E4 conflict handling: Sprint 2, Junyang Chen) |
| **Relationships** | **«include»** `UC-C1 Optimistic Concurrency Control for Itinerary Editing` |

**Brief description**
A member updates an existing activity because the plan, time, location or other details have
changed.

**Preconditions** — The user is logged in, has access to the trip, and the activity exists.

**Postconditions** — The updated details are stored and shown in the itinerary.

**Main flow**

1. The member opens the trip itinerary and selects an existing activity.
2. The system displays the activity's current details.
3. The member chooses to edit it.
4. The member changes one or more details — name, date, time, location or notes.
5. The system checks that the modified information is valid.
6. The member confirms the changes.
7. The system updates the activity, repositioning it if the date or time changed.
8. The updated itinerary is available to all trip members.

**Alternate flows**

**A1 — Single field changed.** Only one detail is changed; all other information is retained.
**A2 — Moved to another day.** The date is changed to another day within the trip; the
activity is removed from its original day and placed under the new one.
**A3 — Cancelled.** The member discards the changes; the original information is retained.

**Exception flows**

**E1 — Invalid trip date.** The new date lies outside the trip period. The change is rejected
and the activity is unchanged.
**E2 — Activity no longer available.** The activity has been deleted by another member. The
system informs the member and refreshes the itinerary.
**E3 — Required information removed.** The member clears a required field. The change cannot
be saved until it is completed.
**E4 — Concurrent modification.** Another member has saved a change to the same activity since
this member began editing. The system rejects the overwrite, retains this member's unsaved
input, and reports that the activity was modified by another member so that the member can
review the current version before resubmitting. The mechanism is defined in `UC-C1` E1 and the
resolution flow in `UC-C2`; nothing is merged.
**E5 — Activity not distinguishable within its day.** The submitted name and start time are
checked against the other activities on the submitted date, under the same comparison as `UC-I1` E3, and
the activity itself is excluded from that check. The change is rejected and the activity keeps its stored
values. The date submitted is the one that governs, so moving an activity to another day is checked
against that day even when the name and start time are unchanged.

**Acceptance criteria**

**AC-I5 — Changes are saved and shared** *(main flow)*
> **Given** a member editing an existing activity
> **When** they confirm valid changes
> **Then** the updated details are stored
> **And** the updated itinerary is available to all members

**AC-I6 — Repositioning on date or time change** *(A2)*
> **Given** an activity whose date is changed to another day within the trip
> **When** the change is confirmed
> **Then** the activity no longer appears on the original day
> **And** it appears on the new day

**AC-I7 — Cancelled edits leave no change** *(A3)*
> **Given** a member who has modified fields but not confirmed
> **When** they cancel
> **Then** the activity retains its original information

**AC-I8 — Concurrent edits are not silently overwritten** *(E4)*
> **Given** a member editing an activity
> **And** another member has since saved a change to the same activity
> **When** the first member confirms their edit
> **Then** the edit is rejected rather than applied
> **And** the other member's change is preserved
> **And** the first member is told the activity was modified and their unsaved input is retained

**AC-I15 — An activity is not compared against itself** *(E5)*
> **Given** a member editing an activity
> **When** they confirm a change that leaves its name, start time and date as they were
> **Then** the change is accepted
> **And** the activity is not reported as clashing with itself

**AC-I16 — Moving an activity is checked against the day it moves to** *(E5)*
> **Given** an activity whose name and start time are unchanged
> **And** another day of the trip already holds an activity with that name or that start time
> **When** the member changes only the date, to that day
> **Then** the change is rejected
> **And** the activity keeps the day it was on

---

### UC-I3: Reorder Activity

| | |
| --- | --- |
| **Epic** | Itinerary |
| **Actors** | Trip Member (primary) |
| **Owner** | Shutong Cai |
| **Sprint** | 1 |

**Brief description**
A member changes the order of activities within a day so that the itinerary reflects the
intended travel sequence.

**Preconditions** — The user is logged in, has access to the trip, and the selected day
contains at least two activities.

**Postconditions** — The activities for that day are stored and displayed in the confirmed order.

**Main flow**

1. The member opens the itinerary; the system displays each day's activities in their current order.
2. The member selects an activity to move.
3. The member moves it to a different position within the same day.
4. The system shows the proposed new order.
5. The member confirms the arrangement.
6. The system saves the sequence and the reordered itinerary is available to all members.

**Alternate flows**

**A1 — Several activities reordered.** The member repositions several activities in one
session and confirms the final order once.
**A2 — Original order restored.** The member returns an activity to its previous position
before confirming.
**A3 — Cancelled.** The member discards the changes; the previously saved order is restored.

**Exception flows**

**E1 — Activity removed during reordering.** An activity involved in the reordering is no
longer available. The system reports that the itinerary has changed and refreshes it.
**E2 — Reordering not possible.** Only one activity remains on the day, so there is nothing
to reorder against.

**Acceptance criteria**

**AC-I9 — Confirmed order is saved** *(main flow)*
> **Given** a day containing at least two activities
> **When** a member moves an activity and confirms the new arrangement
> **Then** the day's activities are stored in that order
> **And** all members see the same order

**AC-I10 — Cancellation restores the saved order** *(A3)*
> **Given** a member who has repositioned activities but not confirmed
> **When** they cancel
> **Then** the previously saved order is restored

---

### UC-I4: Delete Activity

| | |
| --- | --- |
| **Epic** | Itinerary |
| **Actors** | Trip Member (primary) |
| **Owner** | Shutong Cai |
| **Sprint** | 1 |

**Brief description**
A member removes an activity that is no longer part of the plan.

**Preconditions** — The user is logged in, has access to the trip, and the activity exists.

**Postconditions** — The activity no longer appears in the itinerary; all other trip
information remains available.

**Main flow**

1. The member opens the itinerary and selects the activity to remove.
2. The system displays the activity's details.
3. The member chooses to delete it.
4. The system asks for confirmation.
5. The member confirms.
6. The system removes the activity and updates the order of the remaining activities where necessary.
7. The updated itinerary is available to all trip members.

**Alternate flows**

**A1 — Deletion cancelled.** The member declines to confirm; the activity remains unchanged.
**A2 — Edited instead.** The member decides the activity should be changed rather than removed
and leaves the deletion process to edit it.

**Exception flows**

**E1 — Already deleted.** The activity is no longer in the itinerary. The system informs the
member and refreshes the itinerary.
**E2 — Access withdrawn.** The member's access to the trip has changed. The activity is not
removed and the member is informed that they can no longer modify the trip.

**Acceptance criteria**

**AC-I11 — Confirmed deletion removes the activity** *(main flow)*
> **Given** a member viewing an activity they wish to remove
> **When** they confirm the deletion
> **Then** the activity no longer appears in the itinerary
> **And** the remaining activities are unaffected

**AC-I12 — Deletion requires confirmation** *(A1)*
> **Given** a member who has chosen to delete an activity
> **When** they decline the confirmation
> **Then** the activity remains in the itinerary

---

## 4. Map

### UC-M1: View Daily Itinerary on Interactive Map

| | |
| --- | --- |
| **Epic** | Map |
| **Actors** | Trip Member (primary), Map / POI Service (external system) |
| **Owner** | Junyang Chen |
| **Sprint** | 2 |
| **Relationships** | **«extend»** `UC-T3 View Trip` |

**Brief description**
A member views the activities scheduled for a day on a map, so that the geographical shape of
the day — how far apart the stops are and in what order they are visited — is visible.

**Preconditions** — The member is in a trip workspace and has selected a day.

**Postconditions** — The day's located activities are shown on the map in visit order. Nothing
in the itinerary is modified.

**Main flow**

1. The member opens the map view for the selected day.
2. The system determines the locations of that day's activities.
3. The system presents the activities on the map, numbered in visit order, with the path
   between them.
4. The member selects a marker to see a summary of that activity.

**Alternate flows**

**A1 — Activity without a location.** An activity has no resolved location. The system marks
it as having incomplete location details and offers the member a way to resolve it.
**A2 — Empty day.** The selected day has no activities. The map is presented without markers.

**Exception flows**

**E1 — Map service unavailable.** The system reports that the map is temporarily unavailable.
The itinerary remains fully usable.

**Acceptance criteria**

**AC-M1 — Activities appear in visit order** *(main flow)*
> **Given** a day with several located activities
> **When** a member opens the map view for that day
> **Then** each activity appears as a numbered marker
> **And** the numbering follows the itinerary order

**AC-M2 — Unlocated activities are flagged** *(A1)*
> **Given** a day containing an activity with no resolved location
> **When** the member opens the map view
> **Then** that activity is identified as having incomplete location details
> **And** the remaining activities are still shown

**AC-M3 — Graceful degradation** *(E1)*
> **Given** the map service is unavailable
> **When** a member opens the map view
> **Then** the member is told the map is temporarily unavailable
> **And** the itinerary remains usable

---

### UC-M2: Search Places and Autocomplete POI

| | |
| --- | --- |
| **Epic** | Map |
| **Actors** | Trip Member (primary), Map / POI Service (external system) |
| **Owner** | Junyang Chen |
| **Sprint** | 2 |
| **Relationships** | **«extend»** `UC-I1 Add Activity`; **«include»** `UC-M3 Geocode and Cache POI Metadata` |

**Brief description**
A member searches for a place and adds it directly to a day of the itinerary, so that the
location is captured without being typed by hand.

**Preconditions** — The member is in a trip workspace.

**Postconditions** — On selection, an activity is created for the chosen place on the chosen
day, following `UC-I1`.

**Main flow**

1. The member begins entering a search term.
2. As the term is entered, the system retrieves matching places (**«include»**
   `UC-M3 Geocode and Cache POI Metadata`) and presents the current candidates as
   autocomplete suggestions.
3. The member completes or refines the term and the suggestions are updated.
4. The member selects a candidate and chooses to add it to a day of the itinerary.
5. The system creates an activity for that place on that day (`UC-I1`).

**Alternate flows**

**A1 — No matches.** No candidates are found. The system reports this and the member can
revise the search.
**A2 — Search abandoned.** The member closes the search without selecting a candidate. No
activity is created.
**A3 — Term refined before selection.** The member changes the term. The suggestions are
replaced by those for the new term and no activity is created in the meantime.

**Exception flows**

**E1 — Search service unavailable or times out.** The system reports that place search is
temporarily unavailable. Activities can still be added manually.

**Acceptance criteria**

**AC-M4 — A searched place becomes an activity** *(main flow)*
> **Given** a member who has searched for a place
> **When** they select a candidate and add it to a day
> **Then** an activity for that place appears on that day
> **And** its location is recorded without manual entry

**AC-M5 — Search failure does not block planning** *(E1)*
> **Given** the place search service is unavailable
> **When** a member attempts a search
> **Then** the member is told search is temporarily unavailable
> **And** activities can still be added manually

**AC-M8 — Suggestions appear as the term is entered** *(main flow, A3)*
> **Given** a member entering a search term
> **When** the term has been partially entered
> **Then** candidate places matching the partial term are presented as suggestions
> **And** refining the term replaces the suggestions with those for the new term

---

### UC-M3: Geocode and Cache POI Metadata

| | |
| --- | --- |
| **Epic** | Map |
| **Actors** | None (invoked by `UC-M2` and `UC-D1`); Map / POI Service (external system) |
| **Owner** | Junyang Chen |
| **Sprint** | 2 |
| **Relationships** | **«include»**d by `UC-M2 Search Places and Autocomplete POI` and `UC-D1 Generate Draft Itinerary` |

**Brief description**
Resolves a destination or search term into candidate places with coordinates, and retains the
resolved metadata so that repeated requests for the same term do not reach the external
service again. This use case has no actor of its own; it is the shared capability behind both
member-initiated place search and the grounding of an AI-generated draft.

**Preconditions** — A destination or search term is available.

**Postconditions** — Candidate places with their coordinates are available to the invoking use
case and are retained for reuse, or the invoking use case is told that place data could not be
obtained.

**Main flow**

1. The system checks whether retained place data for this term is available and still valid.
2. No valid retained data exists, so the system submits the term to the Map / POI Service.
3. The Map / POI Service returns candidate places with their coordinates.
4. The system retains the returned candidates and their coordinates for reuse.
5. The system makes the candidates available to the invoking use case.

**Alternate flows**

**A1 — No candidates.** The service returns no matches. The invoking use case is told that
nothing was found, which is distinct from a failure.
**A2 — Retained data available.** Valid retained data exists for the term. The system uses it
and skips steps 2–4.

**Exception flows**

**E1 — Service unavailable or times out.** The system reports the failure to the invoking use
case, which applies its own handling: `UC-M2` E1 for search, `UC-D1` E3 for drafting.

**Acceptance criteria**

**AC-M6 — Candidates carry locations** *(main flow)*
> **Given** a destination or search term
> **When** place data is retrieved
> **Then** each candidate returned has a location

**AC-M7 — Empty results are distinguished from failure** *(A1, E1)*
> **Given** the service is reachable but returns no matches
> **When** place data is retrieved
> **Then** the invoking use case is told no matches were found
> **And** this is reported differently from the service being unavailable

**AC-M9 — Retained place data is reused** *(A2)*
> **Given** place data for a term that has already been resolved and is still valid
> **When** the same term is requested again
> **Then** the retained candidates are returned
> **And** no new request is made to the Map / POI Service

---

## 5. Weather

### UC-W1: Check Weather

| | |
| --- | --- |
| **Epic** | Weather |
| **Actors** | Trip Member (primary), Weather Service (external system) |
| **Owner** | Molin Li |
| **Sprint** | 1 |
| **Relationships** | **«extend»** `UC-T3 View Trip`; **«include»**d by `UC-R1 Review Itinerary` |

**Brief description**
A member viewing a trip's itinerary also sees the weather conditions and forecast for the
destination across the trip dates, so that the group can judge whether the scheduled
activities are suitable.

**Preconditions** — The member is authenticated and belongs to a trip that has a destination
and a date range.

**Postconditions** — Weather information for the relevant dates is presented alongside the
itinerary. No itinerary data is modified.

**Main flow**

1. The member opens the itinerary view of a trip.
2. The system identifies the trip's destination and date range.
3. The system requests weather data for that destination and date range from the Weather Service.
4. The Weather Service returns the weather data.
5. The system maps the weather information to the corresponding days of the itinerary and
   presents it to the member.

**Alternate flows**

**A1 — Dates beyond the forecast window.** Some trip dates fall outside the available forecast
range. Those dates are presented as having no forecast available; the remaining dates are
displayed normally.
**A2 — Cached data available.** The requested data already exists and is still valid. The
system uses it and skips steps 3–4.
**A3 — Destination not yet set.** The trip has no destination recorded. The system prompts the
member to complete the trip parameters and does not issue a request.

**Exception flows**

**E1 — Weather Service unavailable or times out.** The system abandons the request. The
itinerary is displayed normally and the weather area reports that the information is
temporarily unavailable, offering a retry.
**E2 — Weather Service returns an error.** Handled as in E1.
**E3 — Destination not recognised.** The system reports that no weather data is available for
this destination, and offers to confirm the destination's city, state or province, and country
in the trip's details.

**Acceptance criteria**

**AC-W1 — Forecast is shown against itinerary days** *(main flow)*
> **Given** a trip with a destination and a date range
> **When** a member opens the itinerary view
> **Then** each day of the itinerary displays the weather for that date

**AC-W2 — Dates beyond the forecast window** *(A1)*
> **Given** a trip whose date range extends beyond the available forecast window
> **When** a member opens the itinerary view
> **Then** dates within the window display a forecast
> **And** dates beyond it display an explicit "no forecast available" state

**AC-W3 — Valid data is reused** *(A2)*
> **Given** weather data for a destination and date range that is still valid
> **When** a member opens the itinerary view again
> **Then** the stored data is presented
> **And** no new request is made to the Weather Service

**AC-W4 — Destination not yet set** *(A3)*
> **Given** a trip with no destination recorded
> **When** a member opens the itinerary view
> **Then** the member is prompted to complete the trip parameters
> **And** no request is made to the Weather Service

**AC-W5 — Graceful degradation** *(E1, E2)*
> **Given** the Weather Service is unavailable or returns an error
> **When** a member opens the itinerary view
> **Then** the itinerary is displayed in full
> **And** the weather area reports that the information is temporarily unavailable
> **And** the member is offered a retry

**AC-W6 — Unrecognised destination** *(E3)*
> **Given** a trip whose destination cannot be resolved by the Weather Service
> **When** a member opens the itinerary view
> **Then** the member is told that no weather data is available for this destination
> **And** the member is offered a way to confirm the destination in the trip's details

---

## 6. AI Draft

### UC-D1: Generate Draft Itinerary

| | |
| --- | --- |
| **Epic** | AI Draft |
| **Actors** | Trip Member (primary), LLM Service, Map / POI Service (external systems) |
| **Owner** | Molin Li |
| **Sprint** | 3 |
| **Relationships** | **«include»** `UC-M3 Geocode and Cache POI Metadata`; **«include»** `UC-C1 Optimistic Concurrency Control for Itinerary Editing` on acceptance; follows `UC-T10 Recommend Destinations` when a trip was created from a recommendation |

**Brief description**
A member asks the assistant to draft an itinerary for the trip. The assistant works from the
trip's stored parameters together with a natural-language brief supplied by the member, and
returns a proposed day-by-day plan. The proposal is presented for preview; nothing is written
to the shared itinerary until a member accepts it.

**Preconditions** — The member is authenticated, belongs to the trip, and the trip has a date
range and a destination that identifies one city: either a city the member chose from the
destination search, or a name and country that resolve to exactly one city.

**Postconditions** — On acceptance, the accepted activities are added to the shared itinerary
and are visible to every member. On rejection or abandonment, the shared itinerary is unchanged.

**Main flow**

1. The member requests a draft itinerary for the trip from the trip's Draft page. Before anything is generated, the system
   states the destination, the dates and the number of days the draft will cover.
2. The member optionally supplies a natural-language brief describing what the group wants.
3. The system assembles the trip's stored parameters — destination, dates, group size, budget,
   stated interests, and any activities already scheduled.
4. The system establishes where the destination is: the city recorded with the trip, or, for a
   trip without one, the single city its name and country resolve to through the Map / POI
   Service's city lookup.
5. The system retrieves candidate places around that city from the Map / POI Service, for the
   kinds of place the stated interests call for, with attractions, dining and museums looked up
   by default (**«include»** `UC-M3 Geocode and Cache POI Metadata`).
6. Where place verification is available, the system asks the LLM Service for the places that
   distinguish this destination, in the light of the brief, the interests and the dates, and
   looks each one up in the Map / POI Service. Only the places found there, within a bounded
   distance of the city, are kept, and they are placed ahead of the other candidates.
7. The system submits the assembled context and the member's brief to the LLM Service.
8. The LLM Service returns a proposed day-by-day itinerary.
9. The system presents the proposal as a preview, distinct from the shared itinerary.
10. The member accepts the proposal.
11. The system adds the accepted activities to the shared itinerary, where they become visible
    to all members.

**Alternate flows**

**A1 — No brief supplied.** The system proceeds using only the trip's stored parameters.
**A2 — Partial acceptance.** The member accepts some proposed activities and discards others;
only the accepted ones are added.
**A3 — Regenerate.** The member requests another proposal. The previous one is discarded and
the flow resumes from step 5.
**A4 — Rejection.** The member discards the proposal entirely. The shared itinerary is unchanged.
**A5 — Itinerary already populated.** Existing activities are included in the context, and
accepted activities are added alongside them rather than replacing them.
**A6 — Drafting from a selected recommendation.** The trip was created from a destination
recommended in `UC-T10`, and the draft is requested as part of creating it: the draft view
opens by itself once the trip and its cover image are ready. The recommendation's
day-by-day outline and cost assumptions are passed to the LLM Service as preferences, not as
instructions: the trip's own destination and dates, and the retrieved places, still decide what
can be proposed. Every day of the trip must be covered.
**A7 — A regional destination.** The places found in step 6 describe a region rather than a
compact city. The plan assumes driving and says so in each activity's notes. The system checks
each day against stated limits — at most four stops, at least two hours at each stop plus the
estimated drive to it, and at most four hours of driving — and adds the estimated drive from the
previous stop to each activity's notes.
**A8 — Place verification unavailable.** Step 6 is skipped, and the draft is built from the
candidates retrieved in step 5 alone. This is not an exception flow: the member asked for a
draft, and the candidates are still real places.

**Exception flows**

**E1 — LLM Service unavailable or times out.** The system reports that drafting is temporarily
unavailable. Manual itinerary editing remains usable.
**E2 — Unusable response.** The response cannot be interpreted as an itinerary. The system
reports that a draft could not be produced and offers to try again. Nothing is written.
**E3 — POI data unavailable.** Place information cannot be retrieved. The system does not
call the LLM Service and reports that drafting is temporarily unavailable. A draft is not
produced without place data, because a proposal that cannot be checked against real locations
would not be grounded in the trip's actual geography — the property that distinguishes this
assistant from a general-purpose chatbot. Manual itinerary editing remains usable.
**E4 — Shared itinerary changed during preview.** Another member modifies the shared itinerary
while the proposal is being previewed. On acceptance the system detects the change and reports
the conflict rather than overwriting; the member re-reviews before accepting. This is the
behaviour defined in `UC-C1` E1, presented as described in `UC-C2`.
The same applies when the trip's destination is changed while the proposal is being previewed:
the proposal was built for the old destination and is not accepted for the new one.
**E5 — Destination does not identify one city.** The trip has no chosen city, and its name and
country resolve to no city or to more than one. The system does not call the LLM Service and
asks for the destination to be chosen from the destination search, which the trip's owner can
do from the trip overview. Manual itinerary editing remains usable.
**E6 — Proposal fails the system's checks.** Fewer than two of the places named in step 6 can
be found; the proposal leaves out the verified places it was built around; a draft from a
recommendation (`A6`) leaves a day uncovered; or a regional plan (`A7`) exceeds its limits. The
system writes nothing, says which check failed and asks the member to generate again.

**Acceptance criteria**

**AC-D1 — Draft is grounded in trip parameters** *(main flow)*
> **Given** a trip with a destination, dates, group size, budget and stated interests
> **When** a member requests a draft itinerary
> **Then** the proposal covers the trip's dates
> **And** the proposal reflects the trip's recorded parameters

**AC-D2 — Proposal is advisory until accepted** *(main flow, A4)*
> **Given** a proposal has been returned and is being previewed
> **When** the member has not yet accepted it
> **Then** the shared itinerary is unchanged
> **And** the proposal is not visible to other members as part of the itinerary

**AC-D3 — Acceptance writes to the shared itinerary** *(main flow)*
> **Given** a proposal is being previewed
> **When** the member accepts it
> **Then** the accepted activities appear on the shared itinerary
> **And** they are visible to every member of the trip

**AC-D4 — No brief supplied** *(A1)*
> **Given** a trip with recorded parameters
> **When** a member requests a draft without supplying a brief
> **Then** a proposal is produced from the stored parameters alone

**AC-D5 — Partial acceptance** *(A2)*
> **Given** a proposal containing several activities
> **When** the member accepts some and discards others
> **Then** only the accepted activities appear on the shared itinerary

**AC-D6 — Existing activities are preserved** *(A5)*
> **Given** a trip that already has scheduled activities
> **When** a member accepts a proposal
> **Then** the accepted activities are added alongside the existing ones
> **And** no existing activity is removed or overwritten

**AC-D7 — Graceful degradation** *(E1, E2)*
> **Given** the LLM Service is unavailable or returns an unusable response
> **When** a member requests a draft
> **Then** the member is told that drafting is temporarily unavailable
> **And** manual itinerary editing remains available
> **And** the shared itinerary is unchanged

**AC-D8 — Conflict during preview** *(E4)*
> **Given** a proposal is being previewed
> **And** another member has since modified the shared itinerary
> **When** the member accepts the proposal
> **Then** the conflict is reported
> **And** the other member's changes are not overwritten

**AC-D9 — No draft without place data** *(E3)*
> **Given** place information cannot be retrieved
> **When** a member requests a draft
> **Then** no request is made to the LLM Service
> **And** the member is told that drafting is temporarily unavailable
> **And** manual itinerary editing remains available

**AC-D10 — Places that distinguish the destination come first** *(main flow step 6)*
> **Given** place verification is available
> **When** candidate places are assembled for the LLM Service
> **Then** the LLM Service is asked for the places that distinguish the destination
> **And** each is kept only if the Map / POI Service finds it within a bounded distance of the city
> **And** the kept places appear ahead of the other candidates
> **And** every coordinate comes from the Map / POI Service, never from the LLM Service

**AC-D11 — The brief shapes which places are looked for** *(main flow step 6)*
> **Given** place verification is available and the member supplies a brief
> **When** a draft is requested
> **Then** the places looked for in step 6 are chosen in the light of the brief, the stated
> interests and the dates

**AC-D12 — A draft from a recommendation covers every day** *(A6, E6)*
> **Given** a trip created from a recommended destination
> **When** a draft is requested with the recommendation's outline
> **Then** the outline is used as a preference and the trip's destination and dates stay
> authoritative
> **And** a proposal that leaves any day of the trip without an activity is not presented
> **And** the member is told which days were missing and that nothing was added

**AC-D13 — A regional plan stays within driving limits** *(A7, E6)*
> **Given** the places that distinguish the destination describe a region
> **When** the proposal is checked
> **Then** no day has more than four stops or more than four hours of driving
> **And** each stop allows at least two hours plus the estimated drive to it
> **And** each activity's notes state that the plan assumes driving and give the estimated drive
> **And** a proposal outside those limits is not presented

**AC-D14 — A draft needs a destination that identifies one city** *(E5)*
> **Given** a trip whose destination resolves to no city or to more than one
> **When** a member requests a draft
> **Then** no request is made to the LLM Service
> **And** the member is asked to choose the destination from the destination search

**AC-D15 — A member is told what the draft is for before it is generated** *(main flow)*
> **Given** a member is about to request a draft
> **When** the draft has not yet been requested
> **Then** the trip's destination, its dates and the number of days the draft will cover are
> stated
> **And** it is stated that the destination and the dates come from the trip rather than from
> the brief

**AC-D16 — A member is told which part of a brief was not applied** *(main flow)*
> **Given** a brief asks for a trip of a different length from the trip's own dates
> **When** the proposal is presented
> **Then** the proposal covers the trip's dates
> **And** the member is told that the requested length was not applied and that the rest of the
> brief was used
> **And** the member is told that a brief cannot change a trip's dates or its destination
> **And** the member is offered the one action that would honour what they asked for: creating
> a trip for it

**AC-D17 — A draft is written in one language** *(main flow)*
> **Given** a proposal is presented
> **When** the member reads it
> **Then** activity names and notes are in English
> **And** a place's own name is kept as the source supplies it, in its own script where that is
> how it is written

**AC-D18 — The data a draft is built from is credited** *(main flow)*
> **Given** a proposal is presented
> **When** the member reads it
> **Then** the place and city-lookup providers are credited by name in the same view

**AC-D19 — The system's own numbering never reaches a member** *(main flow)*
> **Given** places are numbered for the LLM Service to refer to
> **When** a proposal is presented
> **Then** no activity's name or notes carries one of those numbers

**AC-D20 — A preview is not accepted for a destination it was not built for** *(E4)*
> **Given** a proposal is being previewed
> **And** the trip's destination has since been changed
> **When** the member accepts the proposal
> **Then** the acceptance is refused as a conflict
> **And** nothing is written to the shared itinerary

> **Why the model names places but never locates them.** A map index answers with whatever is
> tagged near a point, which is how a draft came to contain a bus stop, a hotel's own car park and
> a shop called 第一餐厅. The model knows which places a destination is known for; it does not
> reliably know where they are, or whether a name it produces exists. So step 6 lets it name
> places and lets only the Map / POI Service say where they are (`AC-D10`). A name the service
> cannot find within the bounded distance is dropped rather than trusted.
>
> **Why step 6 is conditional.** Verification needs a place-search provider that answers name
> lookups precisely enough, and the one used needs a key. Without it the draft still works from
> the retrieved candidates (`A8`). The consequence is worth stating plainly: `AC-D10` and
> `AC-D11` hold only where verification is configured, so a brief influences which places are
> looked for only there. Without it, the brief still shapes the plan built from the candidates,
> but not which candidates are retrieved.
>
> **Why a regional plan has limits the city plan does not.** A compact city can be walked or
> crossed by public transport between any two candidates. A region cannot, and a plan that lists
> four places two hundred kilometres apart on one day reads as perfectly reasonable until
> somebody tries to drive it. The limits are conservative planning bounds, not traffic
> estimates.

---

## 7. AI Review

> **Scope note:** AI Review is the project's only should-have requirement. If earlier sprints
> slip it may be deferred, and the core workflow — describe a trip, generate a draft, accept
> it into the shared itinerary — remains fully intact without it.

### UC-R1: Review Itinerary

| | |
| --- | --- |
| **Epic** | AI Review |
| **Actors** | Trip Member (primary), LLM Service, Weather Service (external systems) |
| **Owner** | Molin Li |
| **Sprint** | 3 |
| **Relationships** | **«include»** `UC-W1 Check Weather` |

**Brief description**
A member asks the assistant to examine the trip's existing itinerary and report problems with
it: activities too far apart to reach in the time allowed, days that are overloaded or empty,
and outdoor activities scheduled against unfavourable forecasts. The review is a report only;
it does not change the itinerary.

**Preconditions** — The member is authenticated, belongs to the trip, and the trip has at
least one scheduled activity.

**Postconditions** — A report of the problems found is presented. The shared itinerary is
unchanged in every case.

**Main flow**

1. The member requests a review of the trip's itinerary from the trip's Review page.
2. The system assembles the scheduled activities, their locations and times, and the trip's parameters.
3. The system obtains the forecast for the trip dates (**«include»** `UC-W1 Check Weather`).
4. The system submits the assembled itinerary and forecast to the LLM Service.
5. The LLM Service returns the problems it has identified.
6. The system presents the findings as a report, grouped by the day they affect.
7. The member reads the report and decides what, if anything, to change.

**Alternate flows**

**A1 — No problems found.** The system reports that the itinerary appears sound rather than
presenting an empty report.
**A2 — Forecast partly unavailable.** Some dates fall outside the forecast window. The review
proceeds on distance and scheduling grounds, and the report states which dates could not be
assessed for weather.
**A3 — Member acts on a finding.** The member opens an activity named in a finding, which
shows the itinerary at that day with the activity highlighted, and edits it following `UC-I2`.
The review itself makes no change.
**A4 — Single-activity itinerary.** Distance and scheduling findings do not apply; the review
is limited to weather suitability.

**Exception flows**

**E1 — LLM Service unavailable or times out.** The system reports that review is temporarily
unavailable. The itinerary remains usable.
**E2 — Unusable response.** The response cannot be interpreted as findings. The system reports
that a review could not be produced and offers to try again.
**E3 — Weather Service unavailable.** The review proceeds on distance and scheduling grounds
alone, and the report states that weather was not assessed.
**E4 — Itinerary is empty.** The system reports that there is nothing to review and does not
call the LLM Service.
**E5 — Itinerary longer than a review covers.** The itinerary spans more days than the stated
maximum. The system reports that limit and does not call the LLM Service.

**Acceptance criteria**

**AC-R1 — Findings are reported against the itinerary** *(main flow)*
> **Given** a trip with scheduled activities
> **When** a member requests a review
> **Then** a report of the problems found is presented
> **And** each finding identifies the day it affects

**AC-R2 — Review does not modify the itinerary** *(main flow)*
> **Given** a review has been produced
> **When** the member reads the report
> **Then** the shared itinerary is unchanged
> **And** no activity is added, removed or rescheduled by the review

**AC-R3 — Weather is taken into account** *(main flow)*
> **Given** a trip with an outdoor activity scheduled on a day with an unfavourable forecast
> **When** a member requests a review
> **Then** the report identifies that activity as weather-affected

**AC-R4 — A sound itinerary is reported as such** *(A1)*
> **Given** an itinerary with no detectable problems
> **When** a member requests a review
> **Then** the member is told the itinerary appears sound
> **And** an empty report is not presented

**AC-R5 — Partial forecast coverage** *(A2, E3)*
> **Given** the forecast is unavailable for some or all trip dates
> **When** a member requests a review
> **Then** distance and scheduling findings are still reported
> **And** the report states which dates could not be assessed for weather

**AC-R6 — Graceful degradation** *(E1, E2)*
> **Given** the LLM Service is unavailable or returns an unusable response
> **When** a member requests a review
> **Then** the member is told that review is temporarily unavailable
> **And** the itinerary remains fully usable

**AC-R7 — Empty itinerary** *(E4)*
> **Given** a trip with no scheduled activities
> **When** a member requests a review
> **Then** the member is told there is nothing to review
> **And** no request is made to the LLM Service

**AC-R8 — A review is bounded in length** *(E5)*
> **Given** an itinerary spanning more than the stated maximum number of days
> **When** a member requests a review
> **Then** the member is told the maximum a review covers
> **And** no request is made to the LLM Service

**AC-R9 — A report is bounded in size** *(main flow)*
> **Given** more problems are returned than a report can usefully hold
> **When** the report is presented
> **Then** at most the stated maximum number of findings is reported

**AC-R10 — A review that cannot be matched to the itinerary is not reported as sound** *(E2)*
> **Given** findings were returned, and none of them can be matched to the days and activities
> the review was asked about
> **When** the report would be presented
> **Then** the member is told that a review could not be produced
> **And** the itinerary is not reported as sound

**AC-R11 — A finding leads to the activities it names** *(A3)*
> **Given** a report with a finding about one or more activities
> **When** the member selects one of those activities in the finding
> **Then** the itinerary is shown at that activity's day with the activity highlighted
> **And** the review has changed nothing

> **What the review measures and what it judges.** Distances between consecutive
> activities, the gap between their start times, how many activities a day holds,
> which days are empty and which dates have no forecast are all computed before the
> LLM Service is reached, and handed to it as fact. The LLM Service is asked only
> what needs judgement: whether a measured gap is a problem for those particular
> places, whether an activity is outdoors, and what a forecast means for it. The
> reason is the same one that makes `UC-D1` take coordinates from retrieved place
> data rather than from the model's answer — a model asked to estimate a distance
> answers confidently and wrongly, and a review built on an invented distance is
> worse than no review.
>
> Distances are straight-line, which understates real travel; the prompt says so, so
> that a judgement is not made against a walking pace the measurement does not imply.
> Activities with no recorded coordinates are named in the report as not assessed,
> for the same reason `AC-R5` names the dates with no forecast: a member told their
> itinerary looks sound is entitled to know what was not checked.
>
> **Why both bounds exist, and why `AC-R10` is separate from `AC-R6`.** The length bound
> (`AC-R8`, thirty days) is longer than drafting's fourteen, since a review reads an itinerary
> rather than writing one; it is still needed, because a review's prompt is the larger of the
> two, carrying a whole itinerary with its measurements and a forecast. The size
> bound (`AC-R9`, twenty findings) is about what a member can act on — past that a report
> stops being a report and becomes a list. `AC-R10` covers the case where every finding named
> a day or an activity the measurements do not support. Discarding them all and reporting the
> itinerary as sound would be the one thing a review that could not be read must never say,
> so that outcome is a failed review rather than a clean one.

---

## 8. Expenses

### UC-E1: Record Expense

| | |
| --- | --- |
| **Epic** | Expenses |
| **Actors** | Trip Member (primary, as payer) |
| **Owner** | Yashi Zhu |
| **Sprint** | 2 |
| **Relationships** | **«include»** `UC-E2 Calculate Share` |

**Brief description**
A member records a shared expense they have paid on behalf of the group, so that what is owed
becomes visible as the money is spent rather than reconciled after the trip.

**Preconditions** — The member is logged in and belongs to a trip with at least two members.

**Postconditions** — The expense is recorded, each participant's share is calculated, and the
running balances are updated.

**Main flow**

1. The member chooses to record an expense.
2. The member enters the amount, chooses a category from the set the system defines, names the
   payer, and selects the participants who share it.
3. The member submits the expense.
4. The system validates the entered information.
5. The system calculates each participant's share (**«include»** `UC-E2 Calculate Share`).
6. The system records the expense and updates the running balances.
7. The updated balances are available to all trip members.

**Alternate flows**

**A1 — Details revised before submission.** The member changes the amount, category, payer or
participant list before submitting.
**A2 — Linked to an activity.** The member associates the expense with a scheduled activity.
**A3 — Budget exceeded.** Recording the expense takes total spending past the trip budget. The
expense is still recorded and the member is warned; the warning does not block the entry.

**Exception flows**

**E1 — Amount missing or invalid.** The system reports the problem and rejects the submission.
No expense is recorded.
**E2 — No participants selected.** The system requires at least one participant before the
expense can be recorded.
**E3 — No category chosen.** The system requires a category before the expense can be recorded.
The member chooses from the defined set; they cannot supply one of their own.

**Acceptance criteria**

**AC-E1 — Expense updates balances** *(main flow)*
> **Given** a trip with at least two members
> **When** a member records an expense with an amount, payer and participants
> **Then** the expense is recorded
> **And** each participant's balance reflects their share
> **And** the updated balances are visible to all members

**AC-E2 — Invalid amount is rejected** *(E1)*
> **Given** a member recording an expense
> **When** the amount is missing or is not a valid number
> **Then** the submission is rejected
> **And** no expense is recorded
> **And** no balance is changed

**AC-E3 — Budget overrun warns but does not block** *(A3)*
> **Given** a trip whose recorded spending is near its budget
> **When** an expense is recorded that takes total spending past the budget
> **Then** the expense is still recorded
> **And** the member is warned that the budget has been exceeded

**AC-E14 — An expense carries one category from the defined set** *(main flow, E3)*
> **Given** a member recording an expense
> **When** they choose a category
> **Then** the choice is limited to the categories the system defines
> **And** the expense cannot be recorded without one
> **And** no category outside that set can be entered

**AC-E6 — An expense can be linked to an activity** *(A2)*
> **Given** a trip with a scheduled activity
> **When** a member records an expense and associates it with that activity
> **Then** the expense is recorded against the activity as well as the trip
> **And** the association is visible wherever the expense is listed

---

### UC-E2: Calculate Share

| | |
| --- | --- |
| **Epic** | Expenses |
| **Actors** | None (invoked by `UC-E1`) |
| **Owner** | Yashi Zhu |
| **Sprint** | 2 |
| **Relationships** | **«include»**d by `UC-E1 Record Expense` |

**Brief description**
Determines how much each participant owes for a recorded expense and updates their balances.
This use case has no actor of its own; it is always reached from `UC-E1`.

**Preconditions** — An expense with an amount and at least one participant is being recorded.

**Postconditions** — Each participant's share is determined and their balance is updated.

**Main flow**

1. The system determines the participants in the expense.
2. The system divides the amount evenly among them.
3. The system updates each participant's balance by their share.

**Exception flows**

**E1 — No participants.** The calculation is rejected and `UC-E1` reports that at least one
participant is required.

**Acceptance criteria**

**AC-E4 — Shares are divided evenly** *(main flow)*
> **Given** an expense with an amount and a set of participants
> **When** the shares are calculated
> **Then** each participant is assigned an equal share of the amount
> **And** the shares together account for the full amount

**AC-E5 — Zero participants is rejected** *(E1)*
> **Given** an expense with no participants selected
> **When** the shares are calculated
> **Then** the calculation is rejected
> **And** no balance is changed

---

### UC-E3: Settle Up

| | |
| --- | --- |
| **Epic** | Expenses |
| **Actors** | Trip Member (primary) |
| **Owner** | Yashi Zhu |
| **Sprint** | 3 |

**Brief description**
A member views what the group owes each other once shared expenses have been recorded, and the
system proposes the smallest set of transfers that clears every balance. Money moves outside the
system, so both sides record what happened: the payer marks a transfer as sent, and the recipient
confirms it has arrived. A transfer is settled only once both have.

The problem this solves is that raw balances produce tangled debts — A owes B, B owes C, C owes
A — which a group settles badly and argues about. Reducing them to a minimal set of transfers
removes the argument.

**Preconditions** — The member is logged in and belongs to a trip that has at least one recorded
expense.

**Postconditions** — The outstanding balances and the proposed transfers are presented. Recording
a transfer as sent or as received records that fact; the system moves no money.

**Transfer states**

| State | Meaning |
| --- | --- |
| `proposed` | Computed from the current balances. Either neither party has acted, or a claim to have sent the money was made and has since been disputed or withdrawn. |
| `pending` | The payer has marked it as sent. The recipient has not yet confirmed. |
| `settled` | The recipient has confirmed receipt. The amount leaves the outstanding balances. |

A transfer counts against the balances until it is `settled`. A payer's own record of having sent
money does not, by itself, clear what they owe — otherwise a member could clear their balance by
asserting a payment nobody received.

A disputed transfer is not a fourth state. It sits at `proposed` with the payer's claim to have
sent it still on the record (`AC-E13`), which is what distinguishes it from a proposal nobody has
acted on. `A5` and `A6` are the two ways a dispute ends.

**Main flow**

1. The member opens the trip's settlement view.
2. The system determines each member's net balance across all recorded expenses — what they
   paid on behalf of others, less their own shares.
3. The system computes a minimal set of transfers that brings every balance to zero.
4. The system presents each member's net position and the proposed transfers, each naming a
   payer, a recipient and an amount.
5. The payer makes the transfer outside the system and marks it as sent.
6. The system records the transfer as pending and shows it to both parties as awaiting
   confirmation.
7. The recipient confirms that the money has arrived.
8. The system records the transfer as settled and removes the amount from the outstanding
   balances.

**Alternate flows**

**A1 — Everything already settled.** Every balance is zero. The system reports that there is
nothing to settle and proposes no transfers.
**A2 — Further expenses recorded after settlement.** New expenses change the balances. The system
recomputes the proposed transfers; settled transfers remain recorded and are not proposed again.
**A3 — A party to a transfer is about to leave the trip.** Neither removal nor leaving goes
through while anything is outstanding (`UC-T5` A2, `UC-T6` A1), so both parties to an open
transfer are still members and can act on it. Where a person is nonetheless outside the trip
with a balance — records predating that rule — the expenses stay on the record and they remain
in the balances and the proposed transfers, but acting on a transfer requires membership, so
rejoining through an invitation link is what reopens the settlement for them.
**A4 — Recipient disputes a pending transfer.** The recipient states that the money has not
arrived. The transfer returns to `proposed` and the amount stays in the outstanding balances.
The system records that the payer had marked it as sent, so the disagreement is visible to the
group rather than resolved by the system. A dispute is not where the transfer stops: `A5` and
`A6` are the two ways it ends.
**A5 — The money arrives after a dispute.** The recipient confirms a transfer they had disputed.
The payer's claim is already on the record, so nothing further is needed from them: the transfer
is recorded as settled and the amount leaves the outstanding balances, as in the main flow.
**A6 — The payer withdraws a claim to have sent money.** The payer states that the payment did
not go through after all. The transfer returns to a proposal nobody has acted on, and the record
that it was marked as sent goes with the claim. The debt itself is unchanged — withdrawing says
the money did not move, not that it is forgiven — so the amount stays in the outstanding
balances and may be proposed as a different transfer when they are recomputed (`A2`). The payer
may withdraw whether or not the recipient has disputed the transfer.

**Exception flows**

**E1 — No expenses recorded.** The system reports that there is nothing to settle.
**E2 — Transfer already in that state.** The action has already been taken. The system reports
this and does not record it twice.
**E3 — Action taken by the wrong party.** Someone other than the payer attempts to mark a
transfer as sent or to withdraw a claim to have sent it, or someone other than the recipient
attempts to confirm receipt or to dispute it. The system declines and the transfer's state is
unchanged.

**Acceptance criteria**

**AC-E7 — Balances reduce to a minimal set of transfers** *(main flow)*
> **Given** a trip whose members owe each other across several recorded expenses
> **When** a member opens the settlement view
> **Then** each member's net position is presented as an amount owed or an amount due
> **And** a set of transfers is proposed that brings every balance to zero
> **And** no smaller set of transfers would do so, for up to thirteen outstanding balances

> **Why minimality is bounded.** Finding the provably smallest set of transfers means searching
> the ways each balance can be cancelled against one of the opposite sign, and that search costs
> roughly six to ten times more for each balance added. Measured against the implementation:
> thirteen outstanding balances take 49 ms, fourteen take 310 ms, fifteen 1.8 s and sixteen 18 s.
> `NFR-1` allows a core endpoint 500 ms, so the two requirements cannot both hold above fourteen.
> The bound is set at thirteen rather than fourteen because 49 ms leaves an order of magnitude
> of headroom under the budget while 310 ms leaves none worth having, and the cost of being one
> too cautious is at most a single extra transfer.
>
> The bound counts **outstanding balances, not trip members**: a member who is already square
> costs the search nothing, so a fifteen-person trip in which eight people still owe each other
> money is settled exactly. Beyond thirteen, the largest debtor is matched against the largest
> creditor, which still clears every balance in at most one transfer per person but is no longer
> guaranteed to be the smallest such set. Measured over 2,800 trials on the amounts an evenly
> split trip produces, that approach needs more transfers in 6% to 23% of cases and the excess is
> almost always exactly one, never more than two.
>
> Rejected: capping trip membership instead, which would keep the criterion unqualified at the
> cost of a product limit affecting `UC-T2`, `UC-T5` and the schema; and leaving the search
> unbounded, which trades a demonstrable `NFR-1` breach for a guarantee no group of that size
> would notice.

**AC-E8 — The payer marks a transfer as sent** *(main flow)*
> **Given** a proposed transfer from one member to another
> **When** the payer marks it as sent
> **Then** the transfer is recorded as pending
> **And** both parties see that it is awaiting the recipient's confirmation
> **And** the amount is still counted in the outstanding balances

**AC-E11 — The recipient confirms receipt** *(main flow)*
> **Given** a transfer the payer has marked as sent
> **When** the recipient confirms that the money has arrived
> **Then** the transfer is recorded as settled
> **And** the outstanding balances no longer include it
> **And** the change is visible to all members

**AC-E12 — Only the two parties can act, and only on their own side** *(E3)*
> **Given** a transfer between two members
> **When** anyone other than the payer attempts to mark it as sent or to withdraw a claim to
> have sent it, or anyone other than the recipient attempts to confirm receipt or to dispute it
> **Then** the action is declined
> **And** the transfer's state is unchanged

**AC-E13 — A disputed transfer returns to the balances** *(A4)*
> **Given** a transfer the payer has marked as sent
> **When** the recipient states that the money has not arrived
> **Then** the transfer returns to proposed
> **And** the amount remains in the outstanding balances
> **And** the record that the payer marked it as sent is retained

**AC-E15 — A disputed transfer can still be confirmed** *(A5)*
> **Given** a transfer the payer marked as sent and the recipient then disputed
> **When** the recipient confirms that the money has arrived
> **Then** the transfer is recorded as settled
> **And** the outstanding balances no longer include it
> **And** the recipient needs no further action from the payer to close it

**AC-E16 — The payer withdraws their own claim to have sent money** *(A6)*
> **Given** a transfer its payer has marked as sent, whether or not the recipient has disputed it
> **When** the payer withdraws that claim
> **Then** the transfer returns to a proposal nobody has acted on
> **And** the record that it was marked as sent is removed with the claim
> **And** the amount remains in the outstanding balances
> **And** the amount may be proposed as a different transfer when the transfers are recomputed

> **Why a dispute needs two exits.** `AC-E13` returns a disputed transfer to `proposed` and
> stops. Before `AC-E15` and `AC-E16` the only move available from there was the payer claiming
> to have sent the money a second time, which a recipient who still has not received it can
> dispute again: two members who disagree could pass one transfer back and forth with no state
> in which the disagreement is over. The two exits are the two things that actually happen. The
> money turned up late, which is `AC-E15`; or it never went through, which is `AC-E16`.
>
> **Why each exit belongs to one party.** Confirming is the recipient's to give, because only
> they know whether the money arrived — and withholding it costs them, since the debt stays on
> their side of the balances either way. Withdrawing is the payer's, and only the payer's:
> `AC-E13` keeps a payer's claim on the record precisely so a dispute is visible to the group
> rather than settled by the system, and a recipient able to erase that claim would be deleting
> the evidence `AC-E13` exists to preserve. Withdrawing your own claim and erasing someone
> else's are different acts.
>
> **Why withdrawal does not clear the debt.** A withdrawn transfer returns to `proposed` and its
> amount stays in the outstanding balances, because the payer is saying the money did not move,
> not that they no longer owe it. Forgiving a debt is a different thing and this use case does
> not provide it; the balances come from the recorded expenses (`FR-E8`), so the way to forgive
> one is to change what was recorded. Clearing `sentAt` is what makes the amount available to
> the recomputation again — a proposal still carrying a claim is deliberately left alone
> (`AC-E10`, `A2`) — so a withdrawn transfer can be re-planned like any other.
>
> Rejected: a fourth `cancelled` state for a transfer that did not happen, which would have to
> be excluded from the balances to mean anything, and would then let a payer clear what they owe
> by claiming a payment and cancelling it. Also rejected: letting either party end the dispute,
> for the reason above.

**AC-E9 — Nothing to settle** *(A1, E1)*
> **Given** a trip with no recorded expenses, or one whose balances are all zero
> **When** a member opens the settlement view
> **Then** the member is told there is nothing to settle
> **And** no transfer is proposed

**AC-E10 — Settled transfers are not proposed again** *(A2, E2)*
> **Given** a transfer that has been settled
> **When** further expenses are recorded and the transfers are recomputed
> **Then** the settled transfer is not proposed a second time
> **And** the amounts already settled are excluded from the outstanding balances

---

## 9. Budget

### UC-B1: View Budget Summary

| | |
| --- | --- |
| **Epic** | Budget |
| **Actors** | Trip Member (primary) |
| **Owner** | Yashi Zhu |
| **Sprint** | 3 |

**Brief description**
A member views how the trip's money stands at two levels. The **group budget** is what the whole
party has agreed to spend, allocated across the system's fixed set of spending categories —
`Transport`, `Accommodation`, `Food & Dining`, `Activities`, `Shopping` — and measured against
the shared expenses recorded on the trip. The set is fixed so that an allocation and the expenses
counted against it always refer to the same category; free-text categories would let a
misspelling create a sixth bucket that no allocation covers. The
**personal budget** is each member's own ceiling, set when they created or joined the trip
(`UC-T1`, `UC-T4`) and independent of the group budget; it is measured against that member's own
share of what has been spent.

Both exist because a group agrees on the big shared items but its members do not have the same
means. A single group figure hides the member who is quietly running out of money; a purely
personal figure hides whether the group as a whole is on track.

The summary also shows how much each member has paid out on the group's behalf relative to their
own share, so that a member who has been fronting the money can see it, and so can everyone else.
That figure is what makes settlement (`UC-E3`) a fact rather than an argument.

**Preconditions** — The member is logged in and belongs to the trip.

**Postconditions** — The budget summary is presented. Nothing is modified, unless the member
revised their own personal budget (A6), in which case that figure and nothing else has changed.

**Main flow**

1. The member opens the trip's budget summary.
2. The system determines the trip's group budget, its category allocations, and the shared
   expenses recorded against it.
3. The system presents the group budget, the amount spent, the remaining budget, and each
   category's allocation against what has been spent in it.
4. The system determines each member's personal budget and their share of the recorded expenses.
5. The system presents, for each member, their personal budget, their share of what has been
   spent, and what remains of their personal budget.
6. The system presents, for each member, the amount they have paid on the group's behalf and how
   that compares with their own share.

**Alternate flows**

**A1 — No expenses recorded.** The system presents the full group budget and every personal
budget with an amount spent of zero, and an empty category breakdown.
**A2 — Group budget exceeded.** The remaining group budget is negative. The system presents the
overrun rather than showing zero.
**A3 — A category is exceeded.** Spending in one category is past its allocation while the trip
as a whole is still within budget. The system marks that category as over its allocation.
**A4 — A personal budget is exceeded.** One member's share of the spending is past their personal
budget. The system marks that member's budget as exceeded; nothing is blocked.
**A5 — No category allocations set.** The group budget is a single figure with no allocations.
The system presents spending across the same fixed categories, against no allocation.
**A6 — A member revises their own personal budget.** The member changes the figure they set when
they created or joined the trip. The system records it and presents the summary again. What
they have spent, what they owe and what they are owed are unchanged — a personal budget is a
statement of intent, and only the member's own remaining budget and exceeded marker move with
it. No member can change another's.

**Exception flows**

**E1 — No group budget recorded.** The system presents spending totals and indicates that no
group budget has been set. Personal budgets are still presented.

**Acceptance criteria**

**AC-B1 — Group summary reflects recorded expenses** *(main flow)*
> **Given** a trip with a group budget and recorded expenses
> **When** a member opens the budget summary
> **Then** the group budget, the amount spent and the remaining budget are presented
> **And** spending is broken down by category

**AC-B2 — Empty ledger** *(A1)*
> **Given** a trip with a group budget and no recorded expenses
> **When** a member opens the budget summary
> **Then** the full group budget is shown
> **And** the amount spent is zero

**AC-B3 — Overrun is shown as an overrun** *(A2)*
> **Given** a trip whose spending exceeds its group budget
> **When** a member opens the budget summary
> **Then** the remaining budget is presented as an overrun
> **And** it is not presented as zero

**AC-B4 — Category allocations are measured separately** *(main flow, A3)*
> **Given** a trip whose group budget is allocated across categories
> **When** a member opens the budget summary
> **Then** each category shows what has been spent in it against its allocation
> **And** a category whose spending exceeds its allocation is marked as over
> **And** it is marked as over even when the trip as a whole is within budget

**AC-B5 — Personal budgets are presented per member** *(main flow, A4)*
> **Given** a trip whose members each hold a personal budget
> **When** a member opens the budget summary
> **Then** each member's personal budget, their share of the spending and their remaining
> personal budget are presented
> **And** a member whose share exceeds their personal budget is marked as exceeded
> **And** the personal figures are independent of the group budget

**AC-B6 — What each member has fronted is visible** *(main flow)*
> **Given** a trip where members have paid for shared expenses on each other's behalf
> **When** a member opens the budget summary
> **Then** the amount each member has paid out is presented alongside their own share
> **And** the figures are visible to every member of the trip

**AC-B7 — Summary changes nothing** *(postcondition)*
> **Given** any trip
> **When** a member opens the budget summary
> **Then** no trip, itinerary or expense information is modified

**AC-B8 — A member revises their own personal budget** *(A6)*
> **Given** a member whose share of the spending exceeds their personal budget
> **When** they raise their own personal budget above that share
> **Then** their remaining personal budget is presented against the new figure
> **And** they are no longer marked as having exceeded it
> **And** their share of the spending, what they have paid and what they owe are unchanged
> **And** the group budget, the category figures and every other member's budget are unchanged
> **And** an attempt to change another member's personal budget is refused

---

## 10. Concurrency

> **Scope note:** Concurrency was previously modelled as an exception flow of `UC-I2` rather
> than as an epic. It is now an epic of its own with three use cases. `UC-I2` E4 remains as
> narrative, but the mechanism is defined here in `UC-C1`.
>
> **Merging is not performed.** A conflicting save is rejected and reported so that the member
> can review and resubmit. The system never combines two concurrent versions of an activity.
> See `AC-C8`.

### UC-C1: Optimistic Concurrency Control for Itinerary Editing

| | |
| --- | --- |
| **Epic** | Concurrency |
| **Actors** | Trip Member (primary) |
| **Owner** | Junyang Chen |
| **Sprint** | 2 |
| **Relationships** | **«include»**d by `UC-I2 Edit Activity`, `UC-I3 Reorder Activity`, `UC-I4 Delete Activity`; **«include»**d by `UC-D1 Generate Draft Itinerary` on acceptance |

**Brief description**
When a member saves a change to a shared itinerary, the system checks that the affected
activity has not been modified by another member since the current member retrieved it. A save
that would overwrite another member's change is rejected rather than applied. This is the
mechanism that realises `FR-I10`.

**Preconditions** — The member is editing an activity that they retrieved from the shared
itinerary of a trip they belong to.

**Postconditions** — Either the change is stored and the activity's version advances, or
nothing is stored, the other member's change survives, and the conflict is reported.

**Main flow**

1. The member retrieves an activity in order to change it.
2. The system issues the activity's current version marker together with its data.
3. The member submits the change, returning the version marker they were issued.
4. The system compares the submitted marker against the activity's stored version.
5. The markers agree. The system stores the change and advances the activity's version.
6. The system makes the updated activity available to all members of the trip.

**Alternate flows**

**A1 — Concurrent change to a different activity.** Another member modified a different
activity in the same itinerary while this one was being edited. The submitted marker still
matches and the save proceeds normally.
**A2 — Resubmission after a conflict.** Following `E1`, the member retrieves the current
version, reapplies their input to it and submits again. The flow resumes from step 3 with the
new marker.

**Exception flows**

**E1 — Version mismatch.** The stored version is ahead of the submitted marker, meaning
another member has changed the activity in the meantime. The system rejects the save, preserves
the other member's change, retains the current member's unsaved input, and reports the conflict
so that it can be resolved (`UC-C2`). Nothing is merged.
**E2 — Activity no longer exists.** The activity has been deleted by another member. The
system reports that it is no longer available and refreshes the itinerary.
**E3 — Version marker absent.** The submission carries no version marker. The system treats it
as a malformed request and returns `400 Bad Request`, rather than accepting a save whose basis
cannot be established. Unlike E1 this is not a conflict and does not reach `UC-C2`: no other member has
changed anything, so there is nothing for the member to resolve. The client corrects it by sending the
marker it was given.

**Acceptance criteria**

**AC-C1 — A conflicting save is rejected** *(E1)*
> **Given** an activity that another member has modified since the current member retrieved it
> **When** the current member submits their change
> **Then** the change is not stored
> **And** the conflict is reported to the current member

**AC-C2 — The other member's change survives** *(E1)*
> **Given** a save that has been rejected as a conflict
> **When** the itinerary is next read
> **Then** the other member's change is the version present
> **And** no part of it has been overwritten

**AC-C3 — Unsaved input is retained** *(E1)*
> **Given** a save that has been rejected as a conflict
> **When** the conflict is reported
> **Then** the current member's unsaved input is still available to them
> **And** they are not required to re-enter it from the beginning

**AC-C4 — Non-conflicting saves are unaffected** *(main flow, A1)*
> **Given** an activity that no other member has modified since it was retrieved
> **When** the member submits their change
> **Then** the change is stored
> **And** the activity's version advances

**AC-C5 — Resubmission succeeds** *(A2)*
> **Given** a member who has retrieved the current version after a conflict
> **When** they reapply their input and submit again
> **Then** the change is stored

---

### UC-C2: Conflict Resolution UI

| | |
| --- | --- |
| **Epic** | Concurrency |
| **Actors** | Trip Member (primary) |
| **Owner** | Junyang Chen |
| **Sprint** | 2 |
| **Relationships** | **«extend»** `UC-C1 Optimistic Concurrency Control for Itinerary Editing` |

**Brief description**
When a save is rejected as a conflict, the member is shown what happened, sees the stored
version alongside their own unsaved input, and chooses whether to reapply their input or
discard it. The system does not decide for them and does not combine the two versions.

**Preconditions** — A save has been rejected by `UC-C1` E1.

**Postconditions** — The member has either resubmitted their input against the current version
or discarded it. The shared itinerary is never left in a combined state.

**Main flow**

1. The system reports that the save was rejected because the activity changed.
2. The system identifies which activity is affected.
3. The system presents the currently stored version alongside the member's unsaved input.
4. The member chooses to reapply their input to the current version.
5. The member submits again, following `UC-C1` A2.

**Alternate flows**

**A1 — Input discarded.** The member discards their own input. The stored version stands
unchanged and the itinerary is refreshed.
**A2 — Activity was deleted.** The conflict arose because the activity was removed
(`UC-C1` E2). The notice states this and offers no resubmission path; the member's input can
be used to add a new activity instead.

**Exception flows**

**E1 — Current version cannot be retrieved.** The stored version cannot be read in order to
display it. The system reports that the itinerary must be refreshed and retains the member's
input in the meantime.

**Acceptance criteria**

**AC-C6 — The conflict is explained, not silently dropped** *(main flow)*
> **Given** a save rejected as a conflict
> **When** the member is notified
> **Then** the notice identifies the affected activity
> **And** states that another member changed it

**AC-C7 — Both versions are visible** *(main flow)*
> **Given** a conflict notice
> **When** the member reviews it
> **Then** the currently stored version is presented
> **And** the member's own unsaved input is presented alongside it

**AC-C8 — No automatic merging** *(main flow)*
> **Given** a stored version and a conflicting unsaved input
> **When** the conflict is presented
> **Then** the system does not produce a combined version of the activity
> **And** the stored version is changed only by an explicit resubmission from the member

**AC-C9 — Discarding leaves the stored version intact** *(A1)*
> **Given** a member viewing a conflict notice
> **When** they discard their own input
> **Then** the stored version is unchanged
> **And** the itinerary reflects the other member's change

---

### UC-C3: Real-Time Edit Presence & Notification Badge

| | |
| --- | --- |
| **Epic** | Concurrency |
| **Actors** | Trip Member (primary) |
| **Owner** | Junyang Chen |
| **Sprint** | 2 |
| **Relationships** | **«extend»** `UC-T3 View Trip` |

> **Design note.** This is the only use case in the project that requires the server to reach
> the client without the client having asked. Every other use case is satisfied by
> request–response. The mechanism — polling, server-sent events or websockets — is a design
> decision, but it is a decision no other use case forces, so it should be settled early in
> Sprint 2 rather than discovered late.

**Brief description**
While members have the same trip's itinerary open, each sees which other members are currently
on it, and is notified when the shared itinerary changes so that they know to refresh before
editing. Presence is per member and per itinerary; the system does not broadcast what anyone is
typing.

**Preconditions** — The member is authenticated, belongs to the trip, and has the trip's
itinerary open.

**Postconditions** — The presence indicator reflects the members currently on the itinerary,
and a change made by another member is signalled. No itinerary data is modified.

**Main flow**

1. The member opens the trip's itinerary.
2. The system registers the member as present on that itinerary.
3. The system presents the other members currently present.
4. Another member commits a change to the shared itinerary.
5. The system presents a notification badge indicating that the itinerary has changed.
6. The member chooses to refresh, and the current itinerary is presented.

**Alternate flows**

**A1 — Sole member present.** No other member is on the itinerary. No other presence is shown.
**A2 — Member leaves.** The member closes the itinerary. They are removed from the presence
indication seen by others within a bounded interval.
**A3 — Badge not acted on.** The member does not refresh. Their view remains as it was, and any
save they attempt is still governed by `UC-C1`.

**Exception flows**

**E1 — Presence channel unavailable.** Presence and change notification cannot be established
or are lost. The itinerary remains fully readable and editable, and the presence area reports
that it is temporarily unavailable. Conflict protection is unaffected because it does not
depend on this channel.
**E2 — Presence information stale.** A member's presence could not be withdrawn — for example
their connection dropped. The system withdraws it after a bounded interval rather than showing
it indefinitely.

**Acceptance criteria**

**AC-C10 — Other members present are shown** *(main flow)*
> **Given** two members with the same trip's itinerary open
> **When** each views the itinerary
> **Then** each is shown that the other is currently present

**AC-C11 — A change raises a notification** *(main flow)*
> **Given** a member with the itinerary open
> **When** another member commits a change to it
> **Then** the member is shown that the itinerary has changed
> **And** can refresh to see the current version

**AC-C12 — Presence failure does not block editing** *(E1)*
> **Given** the presence channel is unavailable
> **When** a member opens the itinerary
> **Then** the itinerary is fully readable and editable
> **And** the presence area reports that it is temporarily unavailable
> **And** conflicting saves are still rejected as defined by `UC-C1`

**AC-C13 — Presence modifies nothing** *(main flow)*
> **Given** members present on an itinerary
> **When** presence is displayed or withdrawn
> **Then** no activity is added, changed, reordered or removed

---

## 11. Non-Functional Requirements

| ID | Requirement |
| --- | --- |
| NFR-1 | Core API endpoints respond within 500 ms under normal load. |
| NFR-2 | Passwords are stored as BCrypt hashes. |
| NFR-3 | All third-party API keys are held server-side and never reach the client. |
| NFR-4 | Failure of any external service degrades gracefully and does not break the rest of the application. |
| NFR-5 | The interface is responsive across desktop, tablet and mobile. |

NFR-4 is realised by `AC-W5`, `AC-M3`, `AC-M5`, `AC-D7`, `AC-R6` and `AC-C12`.

---

## 12. Decisions Log

### Resolved

| # | Decision | Outcome | Where it lands |
| --- | --- | --- | --- |
| 1 | Invitation delivery | In-app shareable link. No message is dispatched to an external channel, so no notification service actor is required. | `UC-T2`, `UC-T4`, §0.3, §0.4 |
| 2 | POI fallback policy | Hard failure. Without place data no draft is produced, because an ungrounded proposal would not be distinguishable from a general-purpose chatbot's output. | `UC-D1` E3, `AC-D9` |
| 3 | POI retrieval on the diagram | Modelled as its own use case, `UC-M3 Geocode and Cache POI Metadata`, included by both `UC-M2` and `UC-D1`. It appears exactly once on the diagram. | `UC-M3`, §13 |
| 4 | Front-end framework | React. | README §4, §5 |
| 5 | Presence and live status | **Reversed in Sprint 2 — see decision 9.** Originally out of scope: optimistic concurrency detects and reports conflicts after the fact, and the system does not broadcast who is editing what. | §0.4, superseded |
| 6 | Concurrency modelling | Modelled as its own epic with prefix **C** and three use cases (`UC-C1`–`UC-C3`), rather than as an exception flow of `UC-I2`. `UC-I2` E4 remains as narrative and refers to `UC-C1`. This reverses the position stated in the original §0.4. | §0.2, §0.4, §10, §13 |
| 7 | Conflict merging | Not performed. A conflicting save is rejected and reported so that the member can review and resubmit; the system never combines two versions of an activity. The board card originally read `Conflict Resolution UI and State Merging`; the merging half is dropped. | `UC-C2`, `AC-C8`, `FR-I10` |
| 8 | Map use case naming | `UC-M1`–`UC-M3` renamed to match the JIRA board: `View Daily Itinerary on Interactive Map`, `Search Places and Autocomplete POI`, `Geocode and Cache POI Metadata`. Autocomplete, geocoding and retention of resolved place data are behaviours the new names imply, so they are now specified rather than left out. | §4, `AC-M8`, `AC-M9` |
| 12 | Invitation rights | **Any trip member may invite.** Inviting is no longer reserved to the trip owner (`UC-T2` main flow, `FR-T5`). This reverses the original §0.3, where inviting was the owner's only distinguishing capability. | `UC-T2`, `FR-T5`, §0.3 |
| 13 | Trip Owner retained | Owner survives as an actor with two exclusive capabilities: revoking an invitation link (`UC-T2` A2) and removing a member (`UC-T5`). Deleting the actor entirely was considered and rejected — an actor with no exclusive use case cannot be justified on the diagram, and a trip where no one can revoke a leaked link has no way to close it. | §0.3, `UC-T2` A2, `UC-T5` |
| 17 | ~~Start-date timezone~~ | **Withdrawn by decision 23.** Removal no longer closes at the start date, so nothing turns on which timezone that date is evaluated in. | superseded |
| 18 | Database engine | **PostgreSQL**, matching the Lab 3 scaffold. The README previously named MySQL; it has been corrected. INFRA-5 draws the schema against PostgreSQL and INFRA-3 configures the application for it. | README, INFRA-3, INFRA-5 |
| 15 | ~~Removal window~~ | **Reversed by decision 23.** Originally: members could be removed only before the trip's start date, on the grounds that the group must still be able to account for money already spent together. `UC-E3` now provides that accounting. | superseded |
| 16 | ~~Invite/remove asymmetry~~ | **Withdrawn by decision 23.** Inviting and removal are now both open for the whole life of the trip; the asymmetry no longer exists. | superseded |
| 23 | Removal window and unsettled balances | **Removal is open for the whole life of the trip, but an unsettled balance blocks it.** The outstanding amount is stated and the removal is declined until the balance is settled, which both parties can do through `UC-E3`. Closing removal at the start date (decision 15) was rejected, since `UC-E3` provides a settlement path at any time. **This reverses the earlier form of this decision, which let the owner remove a member over an acknowledged balance.** Two things decided it. The group's own expectation is that membership ends when the money is square, not before. And the earlier form did not work: every settlement action requires current membership, so once someone was removed mid-balance, the payer could no longer mark a transfer sent and the recipient could no longer confirm one, leaving the amount outstanding with no way to clear it — the opposite of what `AC-T23` promised. A zero outstanding balance is not sufficient on its own, and the check also refuses while the member is party to a transfer awaiting confirmation or under dispute: the balance nets out, so a claimed payment plus a later expense in the other direction reads as square while the payment is still open. The cost is accepted: a member who refuses to settle cannot be removed. The ledger is still the record, and it survives departure (`AC-T27`). | `UC-T5`, `AC-T19`, `AC-T20`, `AC-T23`, `UC-E3` A3 |
| 14 | Removal is reversible and non-destructive | A removed member loses access, but their activities and expense records remain part of the trip (`AC-T18`) and they can rejoin through a valid link (`UC-T5` A3). Removal is an access decision, not a deletion. | `UC-T5` |
| 19 | Budget model | **Two levels.** A group budget allocated across spending categories, plus a personal budget per member set at creation (`UC-T1`) or on joining (`UC-T4`). The two are independent — a personal budget is not a share of the group budget. Rejected: a single group figure, which hides the member who is running out of money, and personal figures alone, which hide whether the group is on track. The summary additionally shows what each member has paid on the group's behalf against their own share. | `UC-B1`, `UC-T1`, `UC-T4`, `FR-B1`–`FR-B11` |
| 20 | Settlement | **In scope, as computation and record only.** `UC-E3 Settle Up` reduces the group's balances to a minimal set of transfers and records when a member marks one as paid. Money moves outside the system. This reverses the earlier position that settlement was out of scope. Decision 23 subsequently requires settlement before membership ends; a former member with a legacy outstanding balance must rejoin through an invitation before acting on transfers (`UC-E3` A3). Payment processing itself remains out of scope. | `UC-E3`, §0.4, §12 outstanding 2 |
| 21 | AI scope held to two capabilities | **Drafting (`UC-D1`) and reviewing (`UC-R1`) only.** Generated budget commentary was considered during prototyping and rejected: it would be a third LLM integration serving a feature the group can read off the summary itself, and every additional AI surface costs quota, latency and a failure path. | `UC-D1`, `UC-R1`, §0.4 |
| 22 | No federated sign-in | **Rejected.** Third-party sign-in appeared in the interface prototype and is not adopted. `UC-A1` and `UC-A2` remain the only ways in. It adds an external dependency and a second identity path for no requirement the project has. | `UC-A1`, `UC-A2`, §0.4 |
| 24 | Who records a settlement transfer | **Both parties, on their own side.** The payer marks a transfer as sent; the recipient confirms it has arrived; the transfer is settled only once both have, and counts against the balances until then. Payer-only was rejected because a member could clear what they owe by asserting a payment nobody received. Recipient-only was rejected because the payer would have no way to show they had acted. A recipient who says the money never arrived returns the transfer to the balances, and the payer's claim stays on the record — the system makes the disagreement visible rather than adjudicating it. | `UC-E3`, `AC-E8`, `AC-E11`–`AC-E13` |
| 25 | Expense splitting | **Even split only.** A recorded expense is divided equally among the participants selected for it. Weighted and custom shares are not adopted: selecting who shares an expense already covers the cases the group identified — the two people who split a drink, the three who took a taxi — and per-participant weights would add a second dimension of input to every expense for a case nobody has raised. | `FR-E2`, `UC-E2`, §12 |
| 26 | Leaving voluntarily | **In scope** as `UC-T6 Leave Trip`. Same outcome as removal with a different initiator, and subject to the same rules: an unsettled balance blocks it, contributions stay on the record, and rejoining through a valid link is possible. Holding leaving to the same rule as removal is not symmetry for its own sake — if leaving were the looser of the two, a member who owed money and could not be removed could simply let themselves out, and decision 23 would constrain nothing. The trip owner cannot leave, for the same reason they cannot be removed. Rejected: leaving out of scope, which would force a departing member to ask the owner to remove them at exactly the moment the group is least willing to. | `UC-T6`, `AC-T24`–`AC-T27` |
| 27 | `View Itinerary` resolved to `UC-T3` | **No such use case; the name is retired.** Earlier drafts used `View Itinerary` as the base of the **«extend»** relationships from `UC-W1` and `UC-M1`, but nothing defined it. `UC-T3 View Trip` already opens the trip's shared workspace and is what the `.puml` has always connected those arrows to, so all references now name `UC-T3`. Rejected: adding a `View Itinerary` use case, which would need a boundary against `UC-T3` that neither the requirements nor the interface distinguishes. | §3, `UC-W1`, `UC-M1`, §13, diagram |
| 28 | Spending categories | **A fixed set defined by the system:** `Transport`, `Accommodation`, `Food & Dining`, `Activities`, `Shopping`. Every expense carries exactly one, and the group budget is allocated across the same set. Free-text categories were rejected: `FR-B6` measures spending in a category against that category's allocation, and with free text a misspelling or a synonym creates a category no allocation covers, so the breakdown stops reconciling with the budget. The cost is that a group cannot invent a category; the set is deliberately broad enough that `Shopping` and `Activities` absorb what does not fit elsewhere. | `UC-E1`, `UC-B1`, `AC-E14`, `AC-B4`, `FR-E16`, schema |
| 31 | Which trip parameters are mandatory | **Required:** name, destination, dates, group size, and the creator's personal budget. **Optional:** group budget and stated interests. The group budget is optional because a group plans before it agrees what to spend, and `UC-B1` E1 already covers presenting a trip that has none; interests are optional because only `UC-D1` reads them and it does not depend on them. Both are nullable in the schema, so the earlier wording of `UC-T1` and `FR-T1` — which read as though all parameters were required — was inconsistent with both the schema and `UC-B1`. The personal budget stays required: `trip_members.personal_budget` is `NOT NULL` and the budget summary reports a figure for every member. | `UC-T1`, `AC-T1`, `AC-T29`, `FR-T1`, `UC-B1` E1, schema |
| 32 | Activities must be distinguishable within a day | **Two activities on the same day of a trip may not share a name or a start time.** Raised in tutor review of the itinerary feature, which identified that both were being accepted. The rule was implemented first and is recorded here so that it is a stated requirement rather than something discoverable only by reading `ActivityService`. Name comparison ignores case and surrounding spaces; activities without a start time are exempt from the start-time half and are compared on name only. Both halves reject with `400`, each with its own message, and an activity is never compared against itself when edited. | `FR-I14`, `UC-I1` E3, `UC-I2` E5, `AC-I13`—`AC-I16`, PR #30 |
| 33 | Category allocations need not exhaust the group budget | **An allocation may cover part of the group budget; only a total above it is rejected.** `FR-T26` says the budget is allocated "across the spending categories" without requiring the parts to sum to the whole. Requiring an exact sum would force a creator to commit every category at trip creation, which is the point at which they know least about how the trip will actually be spent; leaving part of the budget unallocated is a normal thing to want. Allocations on a trip with no group budget are refused rather than silently ignored, since there is nothing to allocate from. Implemented first in PR #39 and recorded here so the convention does not live only in the API contract. | `FR-T26`, `AC-T30`, `AC-T31`, PR #39 |
| 29 | Trip name | **Required at creation.** `trips.name` is `NOT NULL` in the schema and the interface prototype identifies trips by name, but no use case or requirement captured it — the field could not have been populated. Now recorded as step 3 of `UC-T1`. A name is how a member tells apart two trips to the same destination, so deriving one from the destination was rejected. | `UC-T1`, `AC-T28`, `FR-T1`, schema |
| 30 | Where a personal budget is exposed | **Membership-level, not trip-level.** A personal budget belongs to a member's membership of a trip (`trip_members`), not to the trip, so it does not appear in `TripResponse` — a trip has as many personal budgets as it has members, and a single trip representation cannot say whose. It is exposed through the budget summary (`FR-B8`), which reports every member's figure. | `UC-B1`, `FR-B8`, `FR-T27`, API contract §6.1 |
| 9 | Presence — reversal of decision 5 | **In scope.** Members see who else currently has the trip's itinerary open and are notified when it changes (`UC-C3`). Live cursors and character-level broadcasting remain out of scope. The reversal was made when the Sprint 2 board was built; it is recorded here rather than silently applied so that the change is answerable in the tutor Q&A. | §0.4, `UC-C3` |
| 34 | Minimality of the settlement is bounded | **The smallest set of transfers is guaranteed for up to thirteen outstanding balances; above that the group gets a near-minimal set.** `AC-E7` as first written asked for a provably minimal set with no bound, and `NFR-1` asks a core endpoint to answer in 500 ms. The exact search costs six to ten times more per balance added — 49 ms at thirteen, 310 ms at fourteen, 1.8 s at fifteen, 18 s at sixteen — so above fourteen the two cannot both hold. The bound counts outstanding balances rather than members, because a member who is square costs the search nothing. Branch-and-bound was measured and rejected as a fix: it removes about 30% of the work, since with realistic balances the optimum is almost always one transfer per person and there is little to prune. Rejected alternatives: capping trip membership, which is a product limit reaching `UC-T2`, `UC-T5` and the schema; and leaving the search unbounded, which trades a measurable `NFR-1` breach for a guarantee that costs, when it is given up, about one extra transfer in a fifth of cases. | `AC-E7`, `NFR-1`, `UC-E3`, PR #53 |
| 35 | How a dispute ends | **Two exits, each belonging to the one party entitled to it: the recipient may confirm a transfer they had disputed, and the payer may withdraw their own claim to have sent money.** `AC-E13` returned a disputed transfer to `proposed` and stopped there, and the only move from that state was the payer claiming to have sent it again — which the recipient can dispute again, so a disagreement had no end. Confirming belongs to the recipient because only they know whether the money arrived; withdrawing belongs to the payer because `AC-E13` keeps their claim on the record on purpose, and a recipient who could erase it would be deleting the evidence that criterion preserves. A withdrawal does not clear the debt: the amount stays in the outstanding balances and becomes available to the recomputation again, because the payer is saying the money did not move, not that it is forgiven. Rejected: a fourth `cancelled` state, which to mean anything would have to leave the balances and would then let a payer clear what they owe by claiming a payment and cancelling it; and letting either party take either exit. | `UC-E3` A4–A6, `AC-E12`, `AC-E13`, `AC-E15`, `AC-E16`, `FR-E11`, `FR-E17`, PR #59 |
| 36 | Where a draft's candidate places come from | **The map provider, with the places that distinguish the destination named by the model and located by the provider.** A map index alone answers with whatever is tagged near a point, which put a bus stop, a hotel's own car park and a shop called 第一餐厅 into real drafts. Where place verification is configured, the model is asked for the places a destination is known for and each name is looked up in the map provider within a bounded distance — 25 km for a city, 200 km for a region; only the ones found are kept, they go first, and every coordinate is the provider's (`AC-D10`). Fewer than two found means no draft rather than a weak one (`E6`). Rejected: drafting from a travel guide's listings (English Wikivoyage), which was built and measured on the UC-D1 branch and withdrawn when `UC-T10` arrived with this pipeline first — two pipelines for one question was the thing to avoid. Its code remains in the history of PR #66. | `UC-D1` step 6, A8, E6, `AC-D10`, `AC-D11`, `FR-D11`, PR #66, PR #69 |
| 37 | How "worth going to" is judged | **By the model, checked against the map provider, not by a measured signal.** Step 6 asks the model which places distinguish a destination and keeps only those the provider can find. Rejected for now: ordering candidates by English Wikipedia readership. It was built and measured on the UC-D1 branch — matched by name, because of 60 same-name pairs measured across two cities 25 were more than 30 m apart — but its matching relied on the area a place covers, which the earlier provider reported and the current one does not, so it cannot be carried over without being measured again. Recorded so that it is picked up as its own card rather than rediscovered. `UC-T7` keeps readership for ranking destinations, where it answers a different question. | `AC-D10`, `UC-T7`, PR #66 |
| 38 | The destination a member chose is stored, not re-resolved | **A trip records the identity of the city the member picked — name, region, country code, coordinates and the provider's identifier — and the server re-reads it from the provider rather than trusting what the client sent.** Destination was text alone, so every service resolved it again and could resolve it differently: the place provider answers `Osaka` with Osaka, Virginia before 大阪市, and the weather provider answers `Sydney, Canada` with Sydney, Australia. A typed destination still saves, without an identity; a draft for it needs its name and country to resolve to exactly one city (`E5`). The owner can change the destination later, which changes no activity and makes any draft preview built for the old one stale (`AC-D20`). Built in `UC-T10`; the coordinate-only version built in parallel on the UC-D1 branch was withdrawn so that the trips table has one definition. | `FR-T50`, `FR-T51`, `FR-W6`, `FR-D2`, `UC-T1`, `UC-W1`, `UC-D1` E5, PR #69 |
| 39 | What a brief may not change | **A brief shapes what goes into a draft; it cannot change the trip's dates or its destination.** A member wrote "perth one day trip" into the brief of a six-day Tokyo trip and was given six days of Tokyo with nothing saying why. By the time a draft is generated the trip exists and every member can see it, so a sentence that redirected it would leave the itinerary header describing one trip and its contents another. What was missing was being told, so the panel now states the scope before generating (`AC-D15`) and names the part of the brief it could not honour afterwards (`AC-D16`). That notice points at creating a trip rather than at editing this one: a trip's dates cannot be edited after creation, and although its owner can now change its destination, a member asking for a different trip in a brief is usually asking for another trip, not for this one to be moved. | `AC-D15`, `AC-D16`, `UC-T1` |
| 40 | A review is bounded in length, in size, and in how long the model may think | **Thirty days, twenty findings, and a capped reasoning budget.** The day bound is longer than drafting's fourteen because a review reads an itinerary that already exists rather than writing one, but a review's prompt is still the larger of the two, so it is bounded too. Past twenty findings a report stops being a report and becomes a list. The reasoning budget is measured rather than guessed: uncapped, one six-day itinerary took 25–42 seconds over four runs and 59–71 over two others, the upper end of which is past the client's own read timeout, so the feature would have failed intermittently in a way that looked like the provider being down. Capped, the same prompt answered in 14–18 seconds and found the same problems — the facts are measured before the model sees them, so there is less for it to work out than the uncapped behaviour suggests. | `AC-R8`, `AC-R9`, `UC-R1` E5 |
| 41 | What selecting a recommended destination does | **It creates the trip and starts a draft from the recommendation's outline.** `AC-T37` first said selection only prefilled the creation form, so that no trip existed until the user confirmed. As built and merged (PR #48, PR #69), selection creates the trip directly — asking only for the personal budget if it was not given — and opens a draft from the outline the user just chose, since the outline is what made them choose it. Recorded after the fact rather than reverted: the team reviewed and accepted the behaviour. What keeps it safe is that nothing reaches the itinerary without a draft being accepted, and a trip is never created twice (`AC-T50`). | `UC-T10`, `AC-T37`, `AC-T47`, `AC-T50`, `FR-T42`, PR #48, PR #69 |
| 42 | Changing a personal budget | **A member may change their own personal budget at any time; nobody may change anyone else's.** The figure was set once, when creating or joining a trip, and then fixed for the life of the trip — which is the moment a traveller knows least about what they will spend. A personal budget is a statement of intent about one's own money, so the trip owner has no more standing to set it than any other member, and the endpoint takes the member from the session rather than the request. The change is safe to allow because of where the figure is read: `BudgetService` uses it in exactly one place, to produce "remaining" and "exceeded". Shares come from `ExpenseShareCalculator` and balances from the recorded expenses, so raising a budget cannot write off a debt and lowering one cannot create one (`FR-B13`). Rejected: letting the owner set everyone's, which confuses a personal limit with the group budget they already control; and recomputing anything from the new figure, which would make a private intention move other people's money. | `UC-B1` A6, `AC-B8`, `FR-B12`, `FR-B13`, `FR-B10` |

### Outstanding

| # | Item | Affects |
| --- | --- | --- |
| 1 | ~~`UC-C3` needs a server-to-client push mechanism.~~ **Closed.** Polling, chosen in the Sprint 2 concurrency work: a ten-second heartbeat carrying the last revision the client saw, answered with the current revision, the other active members, and whether anyone else has committed a change since. Thirty seconds without a heartbeat drops the member. Requirements open item 2 carries the detail. | `UC-C3`, INFRA |
| 2 | ~~Removed members and settlement.~~ **Closed by the revised decision 23.** Removal and voluntary departure require a zero outstanding balance and no awaiting-confirmation or disputed transfer involving the member. Historical expenses and transfers remain recorded. A former member with a legacy outstanding balance must rejoin through an invitation to act on transfers (`UC-E3` A3). | `UC-T5` A2, `UC-E3` A3 |
| 3 | ~~A trip that has started can still be edited, but membership is frozen.~~ **Closed by decision 23.** Nothing closes at the start date: editing, expense recording, invitation and removal all remain open. | `UC-T5`, decision 23 |
| 4 | ~~Leaving voluntarily.~~ **Closed by decision 26.** Added as `UC-T6 Leave Trip`. | `UC-T6` |
| 8 | ~~`group_size` is required but has nowhere to live.~~ **Closed.** The column landed in the Itinerary epic’s Activity PR (`ac96b66`) and PR #19 (`ac02587`) added the mapping, both now on `main`: `model/Trip.java` maps the column and `CreateTripRequest`/`TripResponse` carry `groupSize`, matching the API contract. `FR-T1` records the value and `AC-D1` has something to read. | `FR-T1`, `FR-D1`, `AC-D1`, `UC-T1` |
| 5 | **Single versus multi-city trips, and a destination the forecast can resolve.** A trip currently carries one destination, and `UC-W1` retrieves one forecast for it. A multi-city trip — where the itinerary moves between cities and each day's weather follows the city the group is in that day — would change the trip's shape and the meaning of `AC-W1`. Held at single-destination for now. Sprint 3 added a second half, measured against the live provider: because the destination is text and no coordinates are stored with the trip, `Sydney, Canada` is answered with the forecast for Sydney, Australia, while `Sydney, Nova Scotia, Canada` resolves correctly. `UC-T7` and `UC-T10` now put names into that field that the member did not type, so the ambiguity arrives more often. ~~Storing the chosen place's coordinates on the trip would settle both halves.~~ **Second half closed by decision 38:** the trip now records the identity of the city the member picked, and the forecast, the draft and the review use its coordinates where it is present. The multi-city half remains open. | `UC-T1`, `UC-W1`, `UC-M1`, `UC-T7`, `UC-T10`, schema |
| 6 | ~~The removal window versus settlement.~~ **Closed by decision 23.** Removal is open for the whole life of the trip, but an unsettled balance blocks it until the two sides settle up. | `UC-T5`, decision 23 |
| 7 | ~~Who may mark a transfer as paid.~~ **Closed by decision 24.** The payer marks it as sent, the recipient confirms receipt, and it is settled only once both have. | `UC-E3`, `AC-E8`, `AC-E11` |

---

## 13. Notes for the Diagram Author

- `UC-T6 Leave Trip` is a new use case in the Trips epic with `Trip Member` as its primary actor.
  It is deliberately **not** a specialisation or extension of `UC-T5 Remove Member`: the two
  reach the same end state but have different actors and different preconditions, and drawing a
  relationship between them would suggest one is a variant of the other.
- `UC-E3 Settle Up` is a new use case in the Expenses epic with `Trip Member` as its primary
  actor. It has no **«include»** or **«extend»** relationship: it reads the balances that
  `UC-E2` produced but is reached independently, from the trip workspace.

- The four Sprint 3 Trips use cases are on the diagram with the relationships below. They were
  specified in October and the diagram is only catching up now; that is the gap this note exists
  to close.
- `UC-T7 Suggest Trending Destinations` and `UC-T8 Set a Trip Cover Image` both **«extend»**
  `UC-T1 Create Trip`. Each is optional behaviour on the creation form and a trip is created
  without either — `AC-T35` requires creation to proceed when the trending source is
  unavailable, and `UC-T8` A1 says a trip without a cover image is a normal trip. `UC-T8` is
  also reachable after creation, which the diagram cannot show because there is no `Edit Trip`
  use case; the actor association from `Trip Owner` carries that.
- `UC-T10 Recommend Destinations` has **no relationship arrow at all**, which is deliberate and
  worth being able to defend. Its specification says it *precedes* `UC-T1` and `UC-D1`, and
  precedence is not a UML relationship. It is not an **«include»**, because neither use case
  performs it; it is not an **«extend»**, because it is not optional behaviour inside either —
  a member can recommend destinations and never create the trip. Drawing an arrow would assert
  a dependency the specification does not have.
- `UC-T9 Share a Trip Album` likewise has no arrow to `UC-T8`, although its specification says
  it depends on `UC-T8` for storage and upload. That is an implementation dependency — the same
  table and the same upload path — and not a behavioural one: sharing an album does not perform
  setting a cover image. It is in the legend instead.
- `UC-T7` reaches a new external actor, `Trending Data Service`, drawn alongside the other
  external systems. The call originates from the back end like the rest of them.
- `UC-W1 Check Weather` appears **once** on the diagram with two relationship arrows into it:
  **«extend»** from `UC-T3 View Trip` (optional there) and **«include»** from `UC-R1` (mandatory
  there). The same use case being mandatory in one context and optional in another is
  legitimate UML and is worth being able to explain in the tutor Q&A.
- Concurrency has **three ovals**, in a `Concurrency` grouping: `UC-C1`, `UC-C2` and `UC-C3`.
  `UC-C1` is **«include»**d by `UC-I2`, `UC-I3`, `UC-I4` and `UC-D1` — it is the shared
  mechanism, so draw it once with four arrows into it rather than repeating it per editing use
  case. `UC-C2` **«extend»**s `UC-C1` (it occurs only when a save is rejected). `UC-C3`
  **«extend»**s `UC-T3 View Trip`, alongside `UC-W1` and `UC-M1`.
- `UC-C2` is named `Conflict Resolution UI` on the diagram. Merging is not performed, so the
  words "state merging" should not appear anywhere on it — see `AC-C8`.
- `UC-E2 Calculate Share` has no actor line. It connects only to `UC-E1` by an **«include»** arrow.
- `UC-M3 Geocode and Cache POI Metadata` likewise has no actor line to a human actor. It appears **once**,
  with **«include»** arrows into it from both `UC-M2 Search Places and Autocomplete POI` and
  `UC-D1 Generate Draft Itinerary`, and a line out to the `Map / POI Service` actor. Do not also draw place retrieval
  inside `UC-M2`.
- Invitation is two use cases, not one: `UC-T2 Invite Member` (any member obtains a link) and
  `UC-T4 Join Trip` (a registered user redeems it). They have different actors and different
  goals, so a single oval would hide one of them.
- `UC-T2` carries **two** actor lines: `Trip Member` for the main flow and `Trip Owner` for A2
  revocation. Two actors on one oval is legitimate where they reach different flows, and it is
  the clearest way to show that inviting is open to all while revoking is not.
- `Trip Owner` has exactly two things it can do that `Trip Member` cannot: revoke a link
  (`UC-T2` A2) and remove a member (`UC-T5`). `UC-T5` is the only oval connected to `owner`
  alone, so it is what justifies keeping the actor on the diagram at all.
- External system actors sit outside the system boundary on the right; human actors on the left.
- `AC-D2`, `AC-D3` and `AC-R2` together carry the project's central design claim from the
  README — that AI output is advisory and reaches the shared itinerary only through an explicit
  human acceptance step. These should survive any trimming of this document.
