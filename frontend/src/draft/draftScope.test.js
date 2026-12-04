import test from 'node:test'
import assert from 'node:assert/strict'
import { formatTripDates, tripDayCount, unusedBriefLength } from './draftScope.js'

test('a trip that starts and ends on the same day is one day', () => {
  assert.equal(tripDayCount('2026-12-20', '2026-12-20'), 1)
  assert.equal(tripDayCount('2026-12-20', '2026-12-25'), 6)
})

test('a day count is not invented from missing or impossible dates', () => {
  assert.equal(tripDayCount(null, '2026-12-25'), null)
  assert.equal(tripDayCount('2026-12-25', '2026-12-20'), null)
  assert.equal(tripDayCount('not a date', '2026-12-25'), null)
})

test('a day count is not thrown off by the hour the dates are read in', () => {
  // Parsed at midnight local time rather than as UTC instants: a range read
  // from a UTC offset would otherwise come out a day short or a day long.
  assert.equal(tripDayCount('2026-10-04', '2026-10-05'), 2)
  assert.equal(tripDayCount('2026-04-05', '2026-04-06'), 2)
})

test('dates are shown in the same form as the trip page', () => {
  assert.equal(formatTripDates('2026-12-20', '2026-12-25'), '20 Dec 2026 – 25 Dec 2026')
  assert.equal(formatTripDates('2026-12-20', null), null)
})

test('a brief asking for a trip of another length is reported with its own words', () => {
  // The case this exists for, written the way the member wrote it.
  assert.equal(unusedBriefLength('perth one day trip', 6), 'one day trip')
  assert.equal(unusedBriefLength('a 3-day itinerary, relaxed pace', 6), '3-day itinerary')
  assert.equal(unusedBriefLength('week-long getaway', 6), 'week-long getaway')
  assert.equal(unusedBriefLength('make it two days', 6), 'make it two days')
})

test('a length that matches the trip is not reported', () => {
  assert.equal(unusedBriefLength('a six day trip, lots of walking', 6), null)
  assert.equal(unusedBriefLength('one day trip', 1), null)
  assert.equal(unusedBriefLength('week-long trip', 7), null)
})

test('a length about part of the trip is left alone', () => {
  // The false positive worth avoiding. Two days in Kyoto is a request about a
  // stretch of a six-day trip across Japan, not a claim about its length, and
  // telling that member their brief was ignored would be wrong.
  assert.equal(unusedBriefLength('two days in Kyoto, then Osaka', 6), null)
  assert.equal(unusedBriefLength('one big dinner, lots of walking', 6), null)
  assert.equal(unusedBriefLength('three nights somewhere quiet', 6), null)
})

test('"only" and "just" mark part of the trip, not its length', () => {
  // Found in review of #66: these read like instructions, but each names a
  // stretch of a longer trip, the same as "two days in Kyoto".
  assert.equal(unusedBriefLength('just a day in Nara', 6), null)
  assert.equal(unusedBriefLength('only one day at the beach, rest in Tokyo', 6), null)
  assert.equal(unusedBriefLength('just two days of skiing', 6), null)
  // An instruction that names the trip itself is still read.
  assert.equal(unusedBriefLength('keep it a week', 6), 'keep it a week')
})

test('a plural with no number is not a length', () => {
  // Found in review of #66: these were read as one day each.
  assert.equal(unusedBriefLength('just days of hiking', 6), null)
  assert.equal(unusedBriefLength('only days with good weather', 6), null)
  assert.equal(unusedBriefLength('make it days not nights', 6), null)
  // The singular still means one: a day trip is one day.
  assert.equal(unusedBriefLength('day trip', 6), 'day trip')
})

test('a weekend is two or three days and anything else is not', () => {
  assert.equal(unusedBriefLength('weekend trip, nothing before 10am', 2), null)
  assert.equal(unusedBriefLength('weekend trip', 3), null)
  assert.equal(unusedBriefLength('weekend trip', 6), 'weekend trip')
})

test('nothing is reported without a brief or without a trip length', () => {
  assert.equal(unusedBriefLength('', 6), null)
  assert.equal(unusedBriefLength('   ', 6), null)
  assert.equal(unusedBriefLength(null, 6), null)
  assert.equal(unusedBriefLength('one day trip', null), null)
})
