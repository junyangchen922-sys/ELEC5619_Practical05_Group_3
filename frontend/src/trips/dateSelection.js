const DAY = 86400000

// Keep the same day of the journey when its start moves, then clamp if the
// trip was shortened. UTC date-only arithmetic avoids daylight-saving jumps.
export function shiftedTripDay(selectedDay, previousTrip, nextTrip) {
  if (!nextTrip?.startDate || !nextTrip?.endDate) return selectedDay || ''
  if (!selectedDay) return nextTrip.startDate
  const selected = Date.parse(`${selectedDay}T00:00:00Z`)
  const previousStart = Date.parse(`${previousTrip?.startDate}T00:00:00Z`)
  const nextStart = Date.parse(`${nextTrip.startDate}T00:00:00Z`)
  const nextEnd = Date.parse(`${nextTrip.endDate}T00:00:00Z`)
  if (!Number.isFinite(selected)) return nextTrip.startDate
  const delta = Number.isFinite(previousStart) ? Math.round((nextStart - previousStart) / DAY) * DAY : 0
  return new Date(Math.min(nextEnd, Math.max(nextStart, selected + delta))).toISOString().slice(0, 10)
}

export function tripDatesChanged(previous, next) {
  return Boolean(previous && next && (previous.startDate !== next.startDate || previous.endDate !== next.endDate))
}
