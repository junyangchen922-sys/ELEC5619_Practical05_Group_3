# Tutor Review — Work Items

What the tutor raised on 22 September 2026 and what each of us does about it. A to-do list for the
Jira board, agreed in PR #44: the six open questions were answered unanimously, and the scope
clarifications that came back with them are folded into the items below.

Not a specification: nothing here changes a requirement. Where a new use case is proposed, it says
so, and the requirement text is still to be written.

**Existing board items keep their current owners.** Only the new work below is assigned.

---

## 1. The tutor's eight points

| # | Point |
| --- | --- |
| 1 | The front end needs visual work |
| 2 | Redesign the interaction, not just the CSS — features are scattered and moving between them is confusing |
| 3 | Give the project its own character; several groups are converging on the same result |
| 4 | Suggestions as you type in place search |
| 5 | Trending searches, drawn from real-world data outside the app |
| 6 | A cover image the owner uploads when creating a trip |
| 7 | A shared photo album for the group |
| 8 | When an activity cannot be added, say why, say which activity it clashes with, and let the member jump to it |

Points 1 to 3 are the brief. Points 4 to 8 are examples of what answering it might look like.

---

## 2. New items and who takes them

Hours are one person's working hours. Each item sits with whoever already owns that part of the
codebase, which matters more than an even split: an earlier draft of this document put the shared
visual rules with the member who has touched the stylesheets twice, which is how you get rules
nobody can apply.

### Jialin Zheng — 6h, plus two to estimate

| Title | Component | Est. | Answers |
| --- | --- | --- | --- |
| `[INFRA-16] Apply the agreed visual design` | Infrastructure | TBC | Points 1, 2 — **do first, §3** |
| `[UC-T7] Trending destinations on trip creation` | Trips | 6h | Point 5 — approach is the owner's call, §4 |
| `[UC-T10] AI destination recommendations` | Trips | TBC | Additional scope, see below |

`INFRA-16` goes here because the stylesheets are already largely one person's work: seven of the
eleven CSS files, and five of the eleven commits to `App.css`. Estimate to be set by the owner —
§5 was written on the assumption that no design existed, and one now does, so the work is applying
it rather than inventing the rules.

**`UC-T7` is the dropdown shown before the member types**, in the destination field on trip
creation. Nothing more than that.

**`UC-T10` is a separate feature and does not replace it.** Given a departure city, group size,
travel dates, budget and an optional country filter, it suggests three trip options, each with its
reasons, a budget range and a route overview; choosing one prefills the trip creation form for the
member to confirm. Day-by-day activities stay with `UC-D1`. It earns its place rather than being
more work for its own sake: the product is currently useless to anyone who has not already decided
where to go, and nothing on the board addressed that. Estimate to be set by the owner before the
acceptance criteria are written.

### Shutong Cai — 11h

| Title | Component | Est. | Answers |
| --- | --- | --- | --- |
| `[UC-T8] Upload a trip cover image` | Trips | 6h | Point 6 |
| `[ITINERARY][BUG] Name the conflicting activity and link to it` | Itinerary | 3h | Point 8 |
| `[INFRA-17] Add settlement_transfers table` | Infrastructure | 2h | Blocks `SCRUM-111` |

The bug falls in the Itinerary epic. `INFRA-17` is schema work, which the Sprint 0 role table
assigns here, and @yzhu0289 is already coordinating it directly.

`UC-T8` crosses an epic boundary — cover images are Trips — and is placed here deliberately. It is
mostly a schema column and an upload endpoint with a small amount of interface, and this project
has twice lost work that spanned two modules without a single name against it. A clear owner
matters more than a clean epic line.

**`UC-T7` is the dropdown shown before the member types**, in the destination field on trip
creation. Nothing more than that.

**`UC-T10` is a separate feature and does not replace it.** Given a departure city, group size,
travel dates, budget and an optional country filter, it suggests three trip options. It earns its
place rather than being more work for its own sake: the product is currently useless to anyone who
has not already decided where to go, and nothing on the board addressed that. Estimate to be set
by the owner before the acceptance criteria are written.

### Molin Li — 9h

| Title | Component | Est. | Answers |
| --- | --- | --- | --- |
| `[UC-D1] Rank grounded places by real-world attention` | AI Draft | 4h | Points 3, 5 |
| `[UC-D1] Let the brief influence which place categories are retrieved` | AI Draft | 4h | Defect |
| `[UC-D1] Show which trip and dates the draft is built for` | AI Draft | 1h | Defect |

The first also wraps the Wikimedia call as a service, which `[UC-T7]` reuses rather than reaching
the same provider a second way.

The second two are defects found while testing the draft by hand: typing "show some clubs" has no
effect on what is retrieved, and a brief naming another city is ignored without saying so.

**The brief steers which kinds of places are retrieved; it cannot change the trip's destination or
dates.** The reason is that by the time a brief is written the trip already exists, so a sentence
that redirected it would leave the itinerary header saying one thing and the content another —
and the header is what the rest of the group sees. Choosing where to go belongs before a trip is
created, which is `UC-T10`. Two different moments rather than a conflict.

### Junyang Chen — 10h

| Title | Component | Est. | Answers |
| --- | --- | --- | --- |
| `[UI-1] In-trip tab navigation` | Infrastructure | 3h | Point 2 |
| `[MAP][BUG] FR-M3: offer a way to resolve unlocated activities` | Map | 3h | Point 8 |
| `[UC-M2] Reuse place autocomplete on itinerary and trip creation` | Map | 4h | Point 4 |

`UI-1` is routing and shared components rather than visual design, which the Sprint 0 role table
assigns here.

`FR-M3` requires three things — identify activities with no location, **offer a way to resolve
them**, and still show the rest. `MapPage.jsx:242` does the first and third. It says "3 activities
need a location" and gives nowhere to go.

`UC-M2` is not new work. The autocomplete already exists and is good (`MapPage.jsx:95`: 350 ms
debounce, in-flight request cancelled per keystroke, degrades on provider failure). It is simply
not where it is needed — the add-activity form still asks members to type latitude and longitude
by hand (`ItineraryPage.jsx:812-839`), and trip creation takes a destination with no lookup at
all, which is why a trip can be saved with a destination no map service recognises.

**Both items are reuse, and the estimates assume it.** `UC-M2` means extracting the existing
component and using it in those two forms: no new provider, no redesign of the search flow.
`FR-M3` means routing each unlocated activity into the edit flow that already exists, while the
located ones keep displaying. If either turns out to need a new backend workflow instead,
re-estimate rather than absorbing it.

### Yashi Zhu — no new items

`SCRUM-111 [UC-E3] Settle Up` and `[UC-B1]` are the largest block of remaining scope on their
own, and `SCRUM-111` is blocked on `[INFRA-17]`.

### Backlog, unassigned

| Title | Component | Est. | Note |
| --- | --- | --- | --- |
| `[UC-T9] Shared trip album` | Trips | 5h | Reuses `[UC-T8]`'s storage and upload path, so it follows that item and its owner. If `[UC-T8]` does not land, drop this |

### Already tracked, listed so nobody re-raises it

`UC-E3` Settle Up is **not** missing: it is `SCRUM-111`, with seven acceptance criteria and eight
subtasks already broken out, and its requirement text already written as `FR-E8`–`FR-E15`. An
earlier draft of this document proposed creating it, which was wrong. The story had been marked
Done with nothing started; the status is corrected and the subtasks are taken.

It is blocked on `[INFRA-17] Add settlement_transfers table` — renamed from `INFRA-15` to avoid
clashing with the completed story of that number.

---

## 3. Order of work

Only two of the new items block anyone.

```mermaid
flowchart LR
  A["INFRA-16<br/>apply design · Jialin"] --> C["UC-T7 · UC-T10<br/>Jialin"]
  A --> D["MAP BUG · UC-M2<br/>Junyang"]
  A --> E["UC-T8 · ITINERARY BUG<br/>Shutong"]
  B["UI-1<br/>tab nav · Junyang"] --> C
  F["UC-D1 x3<br/>Molin — no dependency"]
  G["INFRA-17<br/>Shutong — no dependency"]
```

Anything built before `[INFRA-16]` lands will be restyled afterwards, which is why it goes first
rather than last. Nothing on the existing board depends on it, so settling the visual rules costs
the team almost no waiting.

---

## 4. `[UC-T7]` — what the owner is handed

The approach is the owner's decision. These are the facts, each checked against a live request
rather than assumed.

| Source | Key needed | Verdict |
| --- | --- | --- |
| Wikimedia Pageviews | No | **Works.** Kiyomizu-dera 9,565 views/month against Ginkaku-ji 1,755 and Nanzen-ji 1,008 — the ordering is right |
| Wikipedia GeoSearch | No | **Works.** Resolves a coordinate to its article within 8–26 m |
| Wikipedia top articles | No | **Not usable.** The global top 40 is news and entertainment; no travel destination appears |
| Amadeus Travel API | Yes | **Unverified.** It has a real most-booked-destinations endpoint, but how much data the free test tier carries is unknown |

**The first decision is whether to chase real trending or accept well-known.** Amadeus is closest
to what the tutor described and carries genuine booking trends, but needs an hour of verification
before any code is written — if the test tier is empty for our destinations there is no point
opening it. Wikipedia pageviews are free, keyless and stable, but measure fame rather than what is
trending now.

**Constraint:** a new external service follows the INFRA-6 pattern — shared client, timeout,
failures wrapped in `ExternalServiceException`, and degradation that does not take the page with it.

---

## 5. `[INFRA-16]` — what to keep from this section

**A visual design now exists that this section predates.** It was written assuming nobody had time
to produce one, so its job was to stop five pages drifting further apart, not to replace a design.
Where the design answers a question below, the design wins and the rule here is noise. What is
worth keeping either way:

**One file, `frontend/src/theme.css`, imported once, and nobody writes a raw colour again.** The
values come from the design; the discipline is what this section is for. The table below is a
fallback for anything the design does not specify, not a competing proposal.

| Decide | Rule |
| --- | --- |
| Colour | **Eleven values, no more.** Accent, body text, muted text, border, card surface, page background (**not white**), plus success, error, warning, info |
| Spacing | Multiples of 4px only: 4, 8, 12, 16, 24, 32, 48. A number not on this list does not go in a stylesheet |
| Radius | Two values — one for controls, one for cards |
| Type | Three sizes, two weights |
| Shadow | One, used on cards only |

**Method: restyle one page rather than design in the abstract.** The itinerary page is the right
one — 876 lines carrying forms, cards, the conflict panel, presence and the draft panel. Rules that
hold there hold everywhere; rules proven on a simple page break on the first hard one.

The deliverable is a page you can open, not a document. Then a 30-minute review, and the tokens are
**frozen** — after that, changing one needs the group. Without freezing, five people will each
nudge them in five pull requests and we end up back here.

**Do not:** add a component library this late, build dark mode, add animation, or change fonts.

**Why one owner and not two.** Two things have already fallen through this project because the
requirement said what the system should do without saying who does it. The weather interface:
`FR-W1`–`FR-W5` were Sprint 1, the backend was built and tested, and the front end never called it
once — the ownership table gives Weather to one person and the itinerary page to another, so the
presentation step had no owner and sat unbuilt for a sprint. `FR-M3` failed the same way. **Cross-
cutting work with no single name against it does not happen.**

**Interaction, which is the larger half of point 2, is two decisions:**

1. **Where things live.** One tab bar inside a trip: Itinerary · Map · Expenses · Members, in a
   fixed position. Today, getting from the itinerary to the same trip's map means going back out
   through the trip page. Five pages, no lateral movement — that is the whole of "scattered".
2. **What an error says.** One rule: **what happened, what caused it, and what you can do next.**
   We routinely say only the first. "An activity with the same name already exists on this date"
   never says which one; "3 activities need a location" offers no way to fix them. The tutor's
   point 8 and `FR-M3` are the same defect in two places — we detect a problem and abandon the
   member with it.

**Keeping it from drifting:** a pull request that changes the interface includes a screenshot. No
meeting, no document, and we already review each other's pull requests.

---
## 6. Settled, and what is left

The six open questions were answered in PR #44 by @jzhe0226, @jche0043 and @yzhu0289, unanimously.

### Decided

| | Decision |
| --- | --- |
| Split and owners | As written in §2. Revised after the vote: visual work to the member who wrote most of the stylesheets, navigation to the owner of routing and shared components, schema to the schema owner |
| Image storage | Postgres `bytea`, capped around 2 MB, resized on upload. No new infrastructure, runs on every member's machine, survives a demo on a laptop |
| `[UC-T7]` data source | Spend an hour verifying whether Amadeus's free tier carries data for our destinations; fall back to Wikipedia pageviews if it does not (§4) |
| `UC-E3` | Already tracked as `SCRUM-111`. Nothing to create |
| Brief's power in the AI draft | Steers which kinds of places are retrieved; cannot change the trip's destination or dates |
| `UC-D1` status | Pull request first, Done when it merges |

### To do

- [ ] Raise the board items from §2, with the scope notes in their descriptions
- [ ] @jzhe0226 — estimate `[INFRA-16]` against the design, and `[UC-T10]` after scoping it
- [ ] @jzhe0226 — the one-hour Amadeus feasibility check for `[UC-T7]`
- [ ] @scai0187 and @yzhu0289 — `[INFRA-17]`, which `SCRUM-111` is blocked on
- [x] Open the `UC-D1` pull request — #45

### Requirement text still to write

New use cases need `FR-` numbers and acceptance criteria before work starts. Everything else here
is a defect fix or an enhancement within an existing requirement and needs no document change.
`UC-E3` does not appear: `FR-E8`–`FR-E15` are already written.

- [ ] `[UC-T7]` Trending destinations — after the `UC-T7` verification above
- [ ] `[UC-T8]` Trip cover image
- [ ] `[UC-T9]` Shared album — only if `[UC-T8]` lands
- [ ] `[UC-T10]` AI destination recommendations — after the estimate is set
- [ ] `[UI-1]` In-trip navigation — may fit under an existing `NFR` rather than a new use case
- [ ] The brief boundary above, which is currently written down nowhere
