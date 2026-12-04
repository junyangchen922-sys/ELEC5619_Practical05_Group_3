import test from 'node:test'
import assert from 'node:assert/strict'
import { chronologicalActivities } from './activityOrder.js'

test('chronological display places Anytime last without rescheduling or mutating activities', () => {
  const activities = [
    { id: 1, activityDate: '2026-11-01', startTime: null, sortOrder: 0 },
    { id: 2, activityDate: '2026-11-02', startTime: '07:00:00', sortOrder: 0 },
    { id: 3, activityDate: '2026-11-01', startTime: '15:00:00', sortOrder: 1 },
    { id: 4, activityDate: '2026-11-01', startTime: '09:00:00', sortOrder: 2 },
  ].map(Object.freeze)
  Object.freeze(activities)
  assert.deepEqual(chronologicalActivities(activities).map(item => item.id), [4, 3, 1, 2])
  assert.deepEqual(activities.map(item => item.startTime), [null, '07:00:00', '15:00:00', '09:00:00'])
})

test('same-time stops retain saved order with a deterministic id fallback', () => {
  const activities = [
    { id: 10, activityDate: '2026-11-01', startTime: '09:00:00', sortOrder: 1 },
    { id: 2, activityDate: '2026-11-01', startTime: '09:00:00', sortOrder: 1 },
    { id: 3, activityDate: '2026-11-01', startTime: '09:00:00', sortOrder: 0 },
  ]
  assert.deepEqual(chronologicalActivities(activities).map(item => item.id), [3, 2, 10])
})
