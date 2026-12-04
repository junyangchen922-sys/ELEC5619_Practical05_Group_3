import test from 'node:test'
import assert from 'node:assert/strict'
import { visibleTrips, tripStatus, localDateKey } from './tripListView.js'
const trips = [
  { id: 1, name: 'Next trip', destination: 'Sydney', startDate: '2026-10-20', endDate: '2026-10-24' },
  { id: 2, name: 'Today', destination: 'Kyoto', startDate: '2026-10-01', endDate: '2026-10-08' },
  { id: 3, name: 'Earlier', destination: 'Melbourne', startDate: '2026-09-01', endDate: '2026-09-04' },
]
test('ongoing and last-day trips remain visible with upcoming; input order is not mutated', () => {
  assert.deepEqual(visibleTrips(trips, 'upcoming', '', '2026-10-08').map(t => t.id), [2, 1])
  assert.equal(tripStatus(trips[1], '2026-10-08'), 'In progress')
  assert.deepEqual(trips.map(t => t.id), [1, 2, 3])
})
test('past includes a trip only after its last local calendar day', () => {
  assert.deepEqual(visibleTrips(trips, 'past', '', '2026-10-09').map(t => t.id), [2, 3])
  assert.equal(localDateKey(new Date(2026, 9, 8, 23, 59)), '2026-10-08')
})
test('search matches names and destinations case-insensitively within the selected category', () => {
  assert.deepEqual(visibleTrips(trips, 'upcoming', ' SYDNEY ', '2026-10-08').map(t => t.id), [1])
  assert.deepEqual(visibleTrips(trips, 'past', 'Sydney', '2026-10-08'), [])
})
