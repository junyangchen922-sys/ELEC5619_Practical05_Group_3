/**
 * The rules the review panel renders by, kept out of the component so they can
 * be tested. The project's frontend tests run under `node --test` and cannot
 * mount a component, so a rule that matters either lives here or is not tested
 * at all — the same reason `draft/proposalOwnership.js` exists.
 */

/** Order findings are shown in within a day: the ones about getting around first. */
const CATEGORY_ORDER = ['TRAVEL_TIME', 'OVERLOADED_DAY', 'WEATHER', 'EMPTY_DAY']

export const CATEGORY_LABELS = {
  TRAVEL_TIME: 'Travel time',
  OVERLOADED_DAY: 'Busy day',
  WEATHER: 'Weather',
  EMPTY_DAY: 'Empty day',
}

/**
 * A report belongs to the trip it was produced for.
 *
 * The same hazard the draft panel has: the route reuses the itinerary
 * component when only the parameter changes, so a report for trip 8 can still
 * be on screen under trip 9. A review writes nothing, so a stale one cannot
 * corrupt anything — but it would describe another trip's itinerary as though
 * it were this one's, which is worse than showing nothing.
 */
export function reportBelongsTo(report, tripId) {
  if (!report || report.tripId === undefined || report.tripId === null) return false
  if (tripId === undefined || tripId === null) return false
  return String(report.tripId) === String(tripId)
}

/**
 * Groups findings by the day they affect, in date order, with each day's
 * findings in a stable order.
 *
 * AC-R1 requires every finding to name its day, and the backend drops any that
 * does not, so a finding without a date here would be a bug rather than a case
 * to render. It is skipped rather than grouped under a heading of "undefined".
 */
export function groupFindingsByDate(findings) {
  const byDate = new Map()

  for (const finding of findings ?? []) {
    if (!finding?.date) continue
    const existing = byDate.get(finding.date)
    if (existing) {
      existing.push(finding)
    } else {
      byDate.set(finding.date, [finding])
    }
  }

  return [...byDate.entries()]
    .sort(([left], [right]) => left.localeCompare(right))
    .map(([date, items]) => [
      date,
      [...items].sort((left, right) => rank(left.category) - rank(right.category)),
    ])
}

function rank(category) {
  const index = CATEGORY_ORDER.indexOf(category)
  return index === -1 ? CATEGORY_ORDER.length : index
}

/**
 * What the report says it could not assess, as sentences rather than as flags
 * for the component to interpret.
 *
 * AC-R5 asks the report to state which dates could not be assessed for
 * weather. The unlocated-activity line is the same idea applied to distance:
 * a gap in what was checked should be visible, because a member reading "no
 * problems found" is entitled to know what was not looked at.
 */
export function coverageNotes(report, activityNames = {}) {
  const notes = []
  if (!report) return notes

  if (report.weatherAssessed === false) {
    notes.push('Weather could not be checked for this trip, so the review covers distance and scheduling only.')
  } else if (report.datesWithoutForecast?.length) {
    const dates = report.datesWithoutForecast.join(', ')
    notes.push(`No forecast was available for ${dates}, so those dates were not checked for weather.`)
  }

  if (report.activitiesNotAssessed?.length) {
    const named = report.activitiesNotAssessed
      .map((id) => activityNames[id])
      .filter(Boolean)
    const subject = named.length === report.activitiesNotAssessed.length && named.length > 0
      ? named.join(', ')
      : `${report.activitiesNotAssessed.length} ${report.activitiesNotAssessed.length === 1 ? 'activity' : 'activities'}`
    notes.push(`No location is recorded for ${subject}, so travel time to and from ${report.activitiesNotAssessed.length === 1 ? 'it' : 'them'} was not checked.`)
  }

  return notes
}

/**
 * A marker for the itinerary as this page currently has it.
 *
 * Deliberately not the server's `itineraryVersion`: that is a SHA-256 of the
 * id and version of every activity, and reproducing it here would mean two
 * implementations of one marker that have to agree forever. This only ever
 * compares against itself, so it needs to change when the itinerary does and
 * nothing more.
 */
export function itinerarySignature(activities) {
  return (activities ?? [])
    .filter((activity) => activity?.id != null)
    .map((activity) => `${activity.id}:${activity.version ?? 0}`)
    .sort()
    .join(',')
}

/**
 * True when the itinerary has been edited since the report was produced.
 *
 * Not required by any acceptance criterion. The itinerary is shared, and a
 * report describing a plan two other members have since changed is worse than
 * no report, so the panel says so rather than letting it pass as current.
 */
export function reportIsStale(report, currentSignature) {
  if (!report || report.signature === undefined || report.signature === null) return false
  if (currentSignature === undefined || currentSignature === null) return false
  return report.signature !== currentSignature
}
