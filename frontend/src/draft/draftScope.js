/**
 * UC-D1: what a draft is being built for, and what in a brief it cannot honour.
 *
 * The defect this exists for: a member wrote "perth one day trip" into the
 * brief of a six-day Tokyo trip and was given a six-day Tokyo itinerary, with
 * nothing anywhere saying why. Taking the destination and dates from the trip
 * rather than from the brief is the agreed behaviour (PR #44, question 5) —
 * by the time a draft is generated the trip exists and every member can see
 * it, so a sentence that redirected it would leave the itinerary header
 * describing one trip and its contents another. What was missing is that the
 * panel never said so, so a reasonable input was ignored in silence and the
 * member waited twenty seconds to find that out.
 */

const WORDS = {
  a: 1, an: 1, one: 1, two: 2, three: 3, four: 4, five: 5, six: 6,
  seven: 7, eight: 8, nine: 9, ten: 10, eleven: 11, twelve: 12,
}

const NUMBER = Object.keys(WORDS).join('|') + '|\\d{1,2}'
const TRIP = 'trip|itinerary|holiday|vacation|getaway|break|stay|visit'

/**
 * A length attached to the trip itself: "one day trip", "a 3-day itinerary",
 * "week-long getaway", and "day trip", which means one day without saying so.
 */
const ATTACHED = new RegExp(
  `\\b(?:(${NUMBER})[\\s-]+)?(day|days|week|weeks)[\\s-]*(?:long[\\s-]*)?(?:${TRIP})\\b`, 'i')

/** "weekend trip", "weekend break". Two or three days, depending who is asked. */
const WEEKEND = new RegExp(`\\bweekend[\\s-]*(?:${TRIP})\\b`, 'i')

/**
 * The length given as an instruction rather than as a description.
 *
 * "Make it" and "keep it" only. "Only" and "just" read like instructions but
 * mostly mark a stretch of the trip -- "just a day in Nara", "only one day at
 * the beach, rest in Tokyo" -- which is the "two days in Kyoto" case again.
 */
const INSTRUCTED = new RegExp(
  `\\b(?:make it|keep it)\\s+(?:(${NUMBER})[\\s-]+)?(day|days|week|weeks)\\b`, 'i')

/** Days the trip covers, counting both ends: one day when it starts and ends together. */
export function tripDayCount(startDate, endDate) {
  if (!startDate || !endDate) return null
  const start = Date.parse(`${startDate}T00:00:00`)
  const end = Date.parse(`${endDate}T00:00:00`)
  if (Number.isNaN(start) || Number.isNaN(end) || end < start) return null
  return Math.round((end - start) / 86400000) + 1
}

/** The same short form the trip page uses, so the two read as one trip. */
export function formatTripDates(startDate, endDate) {
  const format = (value) => new Intl.DateTimeFormat('en-AU', {
    day: 'numeric', month: 'short', year: 'numeric',
  }).format(new Date(`${value}T00:00:00`))

  if (!startDate || !endDate) return null
  return `${format(startDate)} – ${format(endDate)}`
}

/**
 * The phrase in which a brief asks for a trip of a different length, or null.
 *
 * Deliberately narrow, because the cost of a false positive is high: telling a
 * member their brief was ignored when it was not is worse than saying nothing.
 * "Two days in Kyoto" on a six-day trip across Japan is about part of the
 * trip, not a claim about its length, so a length is only read when it is
 * attached to the trip itself — "one day trip", "a three-day stay" — or given
 * as an instruction, "make it two days". That is how the member who found this
 * wrote it.
 *
 * Nights are not read at all. "Three nights" is three or four days depending
 * on when you fly, and guessing wrong here produces exactly the false alarm
 * the rest of this function is shaped to avoid.
 */
export function unusedBriefLength(brief, tripDays) {
  if (typeof brief !== 'string' || !brief.trim() || !tripDays) return null

  const weekend = brief.match(WEEKEND)
  if (weekend) {
    // Two or three days are both weekends. Anything else is not.
    return tripDays < 2 || tripDays > 3 ? phrase(weekend) : null
  }

  const match = brief.match(ATTACHED) ?? brief.match(INSTRUCTED)
  if (!match) return null

  const asked = days(match[1], match[2])
  return asked !== null && asked !== tripDays ? phrase(match) : null
}

function days(number, unit) {
  // No number reads as one only in the singular: "day trip" is one day, but
  // "days of hiking" is no length at all.
  if (number === undefined && /s$/i.test(unit)) return null
  const count = number === undefined ? 1 : WORDS[number.toLowerCase()] ?? Number(number)
  if (!Number.isFinite(count) || count < 1) return null
  return unit.toLowerCase().startsWith('week') ? count * 7 : count
}

/** The member's own words, tidied, so the notice quotes them rather than paraphrasing. */
function phrase(match) {
  return match[0].replace(/\s+/g, ' ').trim()
}
