# INFRA-12 responsive layout verification

Verified on 13 October 2026 against a local PostgreSQL test database and the
running frontend/backend. The test trip included located and unlocated activities.

| Viewport | Pages checked | Result |
| --- | --- | --- |
| 390 × 844 (mobile) | Login, register, trips, create trip, trip overview, itinerary, map, expenses, budget, members, invitation, not found | No document-level horizontal overflow; headings, forms and navigation remained usable. |
| 768 × 1024 (tablet) | Same 12 pages | No document-level horizontal overflow. |
| 1440 × 900 (desktop) | Same 12 pages | No document-level horizontal overflow. |

The in-trip tabs intentionally scroll horizontally on mobile. All six tabs
remain reachable; switching from Itinerary to Members worked at 390 px. The
map's tile canvas and decorative trip-card cover intentionally clip their own
content; neither clipped surrounding controls.

Core workflow checks:

- Created a trip using an autocomplete destination and confirmed its saved
  destination on the overview page. Selecting the Canadian result for Sydney
  retained "Sydney, Canada" rather than the ambiguous name alone.
- Added an activity from the itinerary at 390 px and confirmed it appeared in
  the itinerary.
- Opened Resolve for an unlocated activity, confirmed the location search was
  focused, selected a place and saved it. The map then showed both markers.
- Opened an unlocated activity from the map in the itinerary editor and
  confirmed the matching activity and location field were ready for input.
- Visually checked mobile map, itinerary, expenses, trip overview and invitation,
  plus the tablet budget layout.
- With the local place provider deliberately unavailable, both the activity
  location and trip destination fields explained the failure. Manual activity
  and trip creation still completed successfully at 390 px.

No layout defects were found at the checked sizes. This record covers the tested
fixtures and viewports; it does not assert that every possible content length or
device has been tested.
