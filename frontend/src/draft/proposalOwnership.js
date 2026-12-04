/**
 * A proposal belongs to the trip it was drafted for.
 *
 * Keying the panel by trip and clearing the hook's state both stop a stale
 * proposal being shown under another trip, but both depend on the component
 * lifecycle behaving as expected. This does not: the proposal records its own
 * trip, and acceptance refuses anything that does not match.
 *
 * It matters because the conflict check cannot catch this. An itinerary with
 * nothing in it produces the same version marker in every trip — the digest of
 * an empty set — so a proposal carried over from one trip passes FR-D10 in the
 * next and is written there, provided the dates happen to overlap.
 *
 * Trip ids arrive from the route as strings and from the API as numbers, so
 * they are compared as strings rather than with ===.
 */
export function proposalBelongsTo(proposal, tripId) {
  if (!proposal || proposal.tripId === undefined || proposal.tripId === null) {
    return false
  }
  if (tripId === undefined || tripId === null) {
    return false
  }
  return String(proposal.tripId) === String(tripId)
}
