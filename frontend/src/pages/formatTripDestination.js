// Keep the provider's location context so identical place names remain distinct.
export function formatTripDestination(place) {
  const name = place.name.trim()
  const description = place.description?.trim()
  return description ? `${name}, ${description}` : name
}
