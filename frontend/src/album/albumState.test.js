import test from 'node:test'
import assert from 'node:assert/strict'
import { createAlbumStore, filterPhotos, tripDays, dayLabel, validatePhoto } from './albumState.js'
const deferred = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
test('a late initial list cannot erase an uploaded photo', async () => {
  const request = deferred(); const store = createAlbumStore({ get: () => request.promise }, 7)
  const loading = store.load(); store.add({ id: 1 }); request.resolve({ data: [] }); await loading
  assert.deepEqual(store.getSnapshot().photos, [{ id: 1 }])
})
test('a list started before deletion cannot resurrect the deleted photo', async () => {
  const request = deferred(); const store = createAlbumStore({ get: () => request.promise }, 7)
  store.add({ id: 1 }); const loading = store.load(); store.remove(1)
  request.resolve({ data: [{ id: 1 }] }); await loading
  assert.deepEqual(store.getSnapshot().photos, [])
})
test('only the most recent refresh can publish data or errors', async () => {
  const first = deferred(), second = deferred(); let count = 0
  const store = createAlbumStore({ get: () => (++count === 1 ? first : second).promise }, 7)
  const a = store.load(), b = store.load(); second.resolve({ data: [{ id: 2 }] }); await b
  first.reject(new Error('Old request failed')); await a
  assert.equal(store.getSnapshot().error, ''); assert.equal(store.getSnapshot().photos[0].id, 2)
})
test('failed refresh keeps the last good list and is retryable', async () => {
  let fail = true
  const store = createAlbumStore({ get: async () => { if (fail) throw new Error('Offline'); return { data: [] } } }, 7)
  store.add({ id: 1 }); await store.load()
  assert.equal(store.getSnapshot().photos.length, 1); assert.equal(store.getSnapshot().error, 'Offline')
  fail = false; await store.load(); assert.equal(store.getSnapshot().error, ''); assert.equal(store.getSnapshot().photos.length, 0)
})
test('unmount invalidation rejects the old trip response', async () => {
  const request = deferred(); const store = createAlbumStore({ get: () => request.promise }, 7)
  const loading = store.load(); store.invalidate(); request.resolve({ data: [{ id: 7 }] }); await loading
  assert.equal(store.getSnapshot().photos.length, 0)
})
test('day and uploader filters compose; undated photos are not assigned to day one', () => {
  const photos = [{ id: 1, uploadedBy: 3, photoDate: '2026-10-26' }, { id: 2, uploadedBy: 4, photoDate: null }]
  assert.deepEqual(filterPhotos(photos, '2026-10-26', '3'), [photos[0]])
  assert.deepEqual(filterPhotos(photos, 'undated', 'all'), [photos[1]])
  assert.equal(dayLabel({ startDate: '2026-10-26', endDate: '2026-10-29' }, null), 'No day selected')
})
test('trip days are inclusive and stable across a daylight saving boundary', () => {
  const days = tripDays({ startDate: '2026-10-03', endDate: '2026-10-05' })
  assert.deepEqual(days.map(d => d.date), ['2026-10-03', '2026-10-04', '2026-10-05'])
  assert.deepEqual(tripDays({ startDate: 'bad', endDate: 'bad' }), [])
})
test('client rejects empty, oversized and unsupported images', () => {
  assert.ok(validatePhoto({ type: 'image/png', size: 0 }))
  assert.ok(validatePhoto({ type: 'image/jpeg', size: 2097153 }))
  assert.ok(validatePhoto({ type: 'image/svg+xml', size: 100 }))
  assert.equal(validatePhoto({ type: 'image/png', size: 2097152 }), '')
})
