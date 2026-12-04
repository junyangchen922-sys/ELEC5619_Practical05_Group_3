// groupSize is the planned party size used by discovery and trip creation.
// Saved trips display the current membership count returned by the server.
export function travellerLabel(count) {
  if (!Number.isInteger(count) || count < 0) return 'Members unavailable'
  return `${count} ${count === 1 ? 'traveller' : 'travellers'}`
}
