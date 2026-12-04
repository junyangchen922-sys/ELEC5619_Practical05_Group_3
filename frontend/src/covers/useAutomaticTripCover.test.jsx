import { act, StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { useAutomaticTripCover, coverThemeStyle } from './useAutomaticTripCover'
import { TripCover } from '../components/TripCover'
const mocks = vi.hoisted(() => ({ ensure: vi.fn() }))
vi.mock('../auth/useSession', () => ({ useSession: () => ({ status: 'authenticated', user: { id: 1 } }) }))
vi.mock('../api/tripCover', () => ({ ensureTripCover: mocks.ensure }))
vi.mock('../api/httpClient', () => ({ apiUrl: value => '/api' + value }))
const theme = { bg: '#234536', deep: '#15251a', soft: '#ccddee', accent: '#eeddcc' }
function complete(trip) { return { ...trip, hasCoverImage: true, coverTheme: theme, coverThemeVersion: 2, coverRevision: 'v2-prepared' } }
function Probe({ trip }) {
  const automatic = useAutomaticTripCover(trip)
  return <div className="theme" style={coverThemeStyle(automatic.trip)}>
    <TripCover trip={trip} />
    <p role="status">{automatic.status}</p>
    {automatic.error && <p role="alert">{automatic.error}</p>}
    <button onClick={automatic.retry}>Retry</button>
  </div>
}
let root, container
beforeEach(() => {
  globalThis.IS_REACT_ACT_ENVIRONMENT = true
  mocks.ensure.mockReset()
  container = document.createElement('div'); document.body.append(container); root = createRoot(container)
})
afterEach(async () => { await act(async () => root.unmount()); container.remove() })
async function render(trip) { await act(async () => root.render(<StrictMode><Probe trip={trip} /></StrictMode>)) }
test('an old trip automatically prepares once across the image, theme and StrictMode and updates both', async () => {
  const trip = { id: 101, destination: 'Melbourne, Australia', hasCoverImage: false, owner: true }
  mocks.ensure.mockResolvedValue({ data: complete(trip) })
  await render(trip)
  expect(mocks.ensure).toHaveBeenCalledTimes(1)
  expect(container.querySelector('img').src).toContain('/trips/101/cover?v=v2-prepared')
  expect(container.querySelector('.theme').style.getPropertyValue('--bg')).toBe(theme.bg)
  expect(container.querySelector('.theme').style.getPropertyValue('--bg-rgb')).toBe('35,69,54')
})
test('an existing photograph without a theme is repaired without requiring owner editing rights', async () => {
  const trip = { id: 102, destination: 'Sydney, Australia', hasCoverImage: true, owner: false }
  mocks.ensure.mockResolvedValue({ data: complete(trip) })
  await render(trip)
  expect(mocks.ensure).toHaveBeenCalledWith(102)
  expect(container.querySelector('.theme').style.getPropertyValue('--deep')).toBe(theme.deep)
})
test('a complete cover and palette produce no repair request', async () => {
  await render(complete({ id: 103, destination: 'Paris' }))
  expect(mocks.ensure).not.toHaveBeenCalled()
})
test('a saved manual palette is not automatically replaced or re-extracted', async () => {
  const manual = { ...complete({ id: 110, destination: 'Melbourne' }), coverThemeMode: 'manual', coverRevision: 'm2-saved', coverTheme: { ...theme, bg: '#51443c' } }
  await render(manual)
  expect(mocks.ensure).not.toHaveBeenCalled()
  expect(container.querySelector('.theme').style.getPropertyValue('--bg')).toBe('#51443c')
})
test('provider failure stays visible without retry loops and explicit retry updates the image and palette', async () => {
  const trip = { id: 104, destination: 'Kyoto', hasCoverImage: false }
  mocks.ensure.mockRejectedValueOnce(new Error('Photo provider unavailable'))
  await render(trip)
  expect(container.querySelector('[role="alert"]').textContent).toBe('Photo provider unavailable')
  await render({ ...trip })
  expect(mocks.ensure).toHaveBeenCalledTimes(1)
  mocks.ensure.mockResolvedValue({ data: complete(trip) })
  await act(async () => container.querySelector('button').click())
  expect(mocks.ensure).toHaveBeenCalledTimes(2)
  expect(container.querySelector('img')).not.toBeNull()
  expect(container.querySelector('[role="alert"]')).toBeNull()
})
test('a late result for the previous trip cannot recolour a newly opened trip', async () => {
  const old = { id: 105, destination: 'Lisbon', hasCoverImage: false }
  let resolve
  mocks.ensure.mockImplementationOnce(() => new Promise(done => { resolve = done }))
  await render(old)
  const next = complete({ id: 106, destination: 'Berlin' })
  next.coverTheme = { ...theme, bg: '#443322' }
  await render(next)
  await act(async () => resolve({ data: complete(old) }))
  expect(container.querySelector('.theme').style.getPropertyValue('--bg')).toBe('#443322')
  expect(container.querySelector('img').src).toContain('/trips/106/cover')
})
test('a saved but unreadable image is labelled as a load failure rather than absent or regenerated', async () => {
  await render(complete({ id: 107, destination: 'Melbourne' }))
  await act(async () => container.querySelector('img').dispatchEvent(new Event('error')))
  expect(container.textContent).toContain('Cover photo could not be loaded')
  expect(mocks.ensure).not.toHaveBeenCalled()
})

test('a fully populated old palette is upgraded once and is not repeatedly repaired', async () => {
  const old = { ...complete({ id: 108, destination: 'Melbourne' }), coverThemeVersion: 1, coverRevision: 'old-palette' }
  const upgraded = complete(old)
  mocks.ensure.mockResolvedValue({ data: upgraded })
  await render(old)
  expect(mocks.ensure).toHaveBeenCalledTimes(1)
  expect(container.querySelector('img').src).toContain('v=v2-prepared')
  await render({ ...old })
  expect(mocks.ensure).toHaveBeenCalledTimes(1)
  await render(upgraded)
  expect(mocks.ensure).toHaveBeenCalledTimes(1)
})

test('an asynchronous theme upgrade never restores an old name, date or member count', async () => {
  const old = { id: 109, destination: 'Sydney', name: 'Old name', startDate: '2026-11-01', memberCount: 2, hasCoverImage: true, coverTheme: theme }
  let resolve
  mocks.ensure.mockImplementationOnce(() => new Promise(done => { resolve = done }))
  function Details({ trip }) {
    const automatic = useAutomaticTripCover(trip)
    return <p>{automatic.trip.name} / {automatic.trip.startDate} / {automatic.trip.memberCount} / {automatic.trip.coverThemeVersion}</p>
  }
  await act(async () => root.render(<Details trip={old} />))
  await act(async () => root.render(<Details trip={{ ...old, name: 'New name', startDate: '2026-11-08', memberCount: 3 }} />))
  await act(async () => resolve({ data: complete(old) }))
  expect(container.textContent).toBe('New name / 2026-11-08 / 3 / 2')
})


test('a late cover from a same-name destination cannot attach to its replacement location', async () => {
  const old = { id: 111, destination: 'Springfield', hasCoverImage: false, coverRevision: 'old', destinationLocation: { latitude: 1, longitude: 2 } }
  const next = { ...old, coverRevision: 'changed', destinationLocation: { latitude: 3, longitude: 4 } }
  let finishOld, finishNext
  mocks.ensure.mockImplementationOnce(() => new Promise(done => { finishOld = done }))
    .mockImplementationOnce(() => new Promise(done => { finishNext = done }))
  await render(old)
  await render(next)
  await act(async () => finishOld({ data: complete(old) }))
  expect(container.querySelector('.theme').style.getPropertyValue('--bg')).toBe('')
  expect(container.querySelector('.theme > p[role="status"]').textContent).toBe('loading')
  await act(async () => finishNext({ data: { ...complete(next), coverTheme: { ...theme, bg: '#654321' } } }))
  expect(container.querySelector('.theme').style.getPropertyValue('--bg')).toBe('#654321')
})
