import { afterEach, expect, test, vi } from 'vitest'
import { notifyTripUpdated, subscribeTripRefresh } from './tripRefresh'

let stop
afterEach(() => { stop?.(); stop = undefined; vi.restoreAllMocks(); vi.useRealTimers() })

test('refreshes matching membership changes and returning to a visible page', async () => {
  const refresh = vi.fn(async () => {})
  vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible')
  stop = subscribeTripRefresh(refresh, { tripId: 5, pollInterval: 0 })
  notifyTripUpdated(7)
  expect(refresh).not.toHaveBeenCalled()
  notifyTripUpdated('5')
  await Promise.resolve()
  expect(refresh).toHaveBeenCalledTimes(1)
  window.dispatchEvent(new Event('focus'))
  await Promise.resolve()
  expect(refresh).toHaveBeenCalledTimes(2)
  document.dispatchEvent(new Event('visibilitychange'))
  await Promise.resolve()
  expect(refresh).toHaveBeenCalledTimes(3)
})

test('coalesces refresh bursts without overlapping a pending request', async () => {
  let finish
  const refresh = vi.fn().mockImplementationOnce(() => new Promise(resolve => { finish = resolve })).mockResolvedValue(undefined)
  stop = subscribeTripRefresh(refresh, { tripId: 5, immediate: true, pollInterval: 0 })
  notifyTripUpdated(5)
  notifyTripUpdated(5)
  notifyTripUpdated(5)
  expect(refresh).toHaveBeenCalledTimes(1)
  finish()
  await Promise.resolve()
  expect(refresh).toHaveBeenCalledTimes(2)
})

test('polls remote membership changes only while visible and removes all listeners on cleanup', async () => {
  vi.useFakeTimers()
  const visibility = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden')
  const refresh = vi.fn(async () => {})
  stop = subscribeTripRefresh(refresh, { tripId: 5 })
  await vi.advanceTimersByTimeAsync(60000)
  expect(refresh).not.toHaveBeenCalled()
  visibility.mockReturnValue('visible')
  await vi.advanceTimersByTimeAsync(30000)
  expect(refresh).toHaveBeenCalledTimes(1)
  stop()
  notifyTripUpdated(5)
  window.dispatchEvent(new Event('focus'))
  document.dispatchEvent(new Event('visibilitychange'))
  await vi.advanceTimersByTimeAsync(60000)
  expect(refresh).toHaveBeenCalledTimes(1)
})

test('cleanup cancels a queued refresh after an outstanding request completes', async () => {
  let finish
  const refresh = vi.fn(() => new Promise(resolve => { finish = resolve }))
  stop = subscribeTripRefresh(refresh, { tripId: 5, immediate: true, pollInterval: 0 })
  notifyTripUpdated(5)
  stop()
  finish()
  await Promise.resolve()
  expect(refresh).toHaveBeenCalledTimes(1)
})
