import test from 'node:test'
import assert from 'node:assert/strict'
import {
  coverageNotes,
  groupFindingsByDate,
  itinerarySignature,
  reportBelongsTo,
  reportIsStale,
} from './reviewReport.js'

const finding = (date, category, summary = 'Something to look at') => ({
  date, category, summary, activityIds: [],
})

test('findings are grouped by day in date order', () => {
  const grouped = groupFindingsByDate([
    finding('2026-12-22', 'EMPTY_DAY'),
    finding('2026-12-20', 'TRAVEL_TIME'),
    finding('2026-12-21', 'WEATHER'),
  ])

  assert.deepEqual(grouped.map(([date]) => date), ['2026-12-20', '2026-12-21', '2026-12-22'])
})

test('several findings on one day stay together, travel problems first', () => {
  const grouped = groupFindingsByDate([
    finding('2026-12-23', 'WEATHER'),
    finding('2026-12-23', 'OVERLOADED_DAY'),
    finding('2026-12-23', 'TRAVEL_TIME'),
  ])

  assert.equal(grouped.length, 1)
  assert.deepEqual(grouped[0][1].map((item) => item.category),
    ['TRAVEL_TIME', 'OVERLOADED_DAY', 'WEATHER'])
})

test('a finding with no day is skipped rather than given a heading of its own', () => {
  // The backend drops these, so one arriving here is a bug upstream. Rendering
  // it under "undefined" would hide that; dropping it keeps the report honest.
  const grouped = groupFindingsByDate([
    { category: 'WEATHER', summary: 'No date' },
    finding('2026-12-20', 'TRAVEL_TIME'),
  ])

  assert.equal(grouped.length, 1)
  assert.equal(grouped[0][0], '2026-12-20')
})

test('nothing to group is an empty list, not a crash', () => {
  assert.deepEqual(groupFindingsByDate([]), [])
  assert.deepEqual(groupFindingsByDate(undefined), [])
  assert.deepEqual(groupFindingsByDate(null), [])
})

test('a report drafted for one trip is not shown under another', () => {
  assert.equal(reportBelongsTo({ tripId: 8 }, 9), false)
  assert.equal(reportBelongsTo({ tripId: 8 }, 8), true)
  // The route gives a string, the API gives a number.
  assert.equal(reportBelongsTo({ tripId: 8 }, '8'), true)
  assert.equal(reportBelongsTo({ tripId: '8' }, 8), true)
  assert.equal(reportBelongsTo({ tripId: 1 }, 11), false)
  assert.equal(reportBelongsTo(null, 8), false)
  assert.equal(reportBelongsTo({}, 8), false)
  assert.equal(reportBelongsTo({ tripId: 8 }, null), false)
})

test('an unavailable forecast is stated once, not as every date', () => {
  // E3. Listing six dates would read as six separate problems.
  const notes = coverageNotes({
    weatherAssessed: false,
    datesWithoutForecast: [],
    activitiesNotAssessed: [],
  })

  assert.equal(notes.length, 1)
  assert.match(notes[0], /Weather could not be checked/)
  assert.match(notes[0], /distance and scheduling only/)
})

test('a partial forecast names the dates it could not assess', () => {
  // A2 / AC-R5.
  const notes = coverageNotes({
    weatherAssessed: true,
    datesWithoutForecast: ['2026-12-24', '2026-12-25'],
    activitiesNotAssessed: [],
  })

  assert.equal(notes.length, 1)
  assert.match(notes[0], /2026-12-24, 2026-12-25/)
})

test('unlocated activities are named when their names are known', () => {
  const notes = coverageNotes(
    { weatherAssessed: true, datesWithoutForecast: [], activitiesNotAssessed: [7] },
    { 7: 'Lunch with the family' },
  )

  assert.equal(notes.length, 1)
  assert.match(notes[0], /Lunch with the family/)
  assert.match(notes[0], /to and from it/)
})

test('unlocated activities fall back to a count when the names are not to hand', () => {
  const notes = coverageNotes(
    { weatherAssessed: true, datesWithoutForecast: [], activitiesNotAssessed: [7, 9] },
    {},
  )

  assert.match(notes[0], /2 activities/)
  assert.match(notes[0], /to and from them/)
})

test('a report with full coverage says nothing about what it missed', () => {
  const notes = coverageNotes({
    weatherAssessed: true,
    datesWithoutForecast: [],
    activitiesNotAssessed: [],
  })

  assert.deepEqual(notes, [])
})

test('the signature changes when an activity is edited, added or removed', () => {
  const base = [{ id: 1, version: 0 }, { id: 2, version: 0 }]

  assert.equal(itinerarySignature(base), itinerarySignature([...base].reverse()),
    'the order the API returned must not count as a change')
  assert.notEqual(itinerarySignature(base), itinerarySignature([{ id: 1, version: 1 }, { id: 2, version: 0 }]))
  assert.notEqual(itinerarySignature(base), itinerarySignature([...base, { id: 3, version: 0 }]))
  assert.notEqual(itinerarySignature(base), itinerarySignature([{ id: 1, version: 0 }]))
  assert.equal(itinerarySignature([]), '')
  assert.equal(itinerarySignature(undefined), '')
})

test('an activity with no version still produces a stable signature', () => {
  // Nothing in the page guarantees the field is present on every shape.
  assert.equal(itinerarySignature([{ id: 1 }]), itinerarySignature([{ id: 1, version: 0 }]))
})

test('a report is stale once the itinerary has moved on', () => {
  assert.equal(reportIsStale({ signature: '1:0' }, '1:0'), false)
  assert.equal(reportIsStale({ signature: '1:0' }, '1:1'), true)
  // An empty itinerary at both ends is not a change.
  assert.equal(reportIsStale({ signature: '' }, ''), false)
  assert.equal(reportIsStale({ signature: '' }, '1:0'), true)
  // Nothing to compare against is not a reason to claim staleness.
  assert.equal(reportIsStale(null, '1:0'), false)
  assert.equal(reportIsStale({}, '1:0'), false)
  assert.equal(reportIsStale({ signature: '1:0' }, null), false)
})
