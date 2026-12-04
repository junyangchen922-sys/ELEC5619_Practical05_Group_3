import { act } from 'react'
import { createRoot } from 'react-dom/client'
import { MemoryRouter, Route, Routes, Link, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { AppLayout } from './AppLayout'

const mocks = vi.hoisted(() => ({ get: vi.fn() }))
vi.mock('../auth/useSession', () => ({ useSession: () => ({ status: 'authenticated', user: { id: 1, displayName: 'Mia' } }) }))
vi.mock('../api/httpClient', () => ({ apiClient: { get: mocks.get }, apiUrl: path => path }))
vi.mock('../covers/useAutomaticTripCover', async original => ({ ...await original(), useAutomaticTripCover: trip => ({ trip, status: 'ready' }) }))
const trip = { id: 5, name: 'Melbourne with friends', destination: 'Melbourne', owner: false }
let root, container
beforeEach(() => {
  globalThis.IS_REACT_ACT_ENVIRONMENT = true
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {})
  mocks.get.mockReset().mockResolvedValue({ data: trip })
  container = document.createElement('div')
  document.body.append(container)
  root = createRoot(container)
})
afterEach(async () => { await act(async () => root.unmount()); container.remove(); vi.restoreAllMocks() })
function TripListProbe() {
  const location = useLocation()
  return <p role="status">{location.state?.tripUnavailableMessage}</p>
}
async function render() {
  await act(async () => root.render(<MemoryRouter initialEntries={['/trips/5']}><Routes>
    <Route element={<AppLayout />}>
      <Route path="/trips/:tripId" element={<><p>Trip content</p><Link to="/trips/6">Next trip</Link></>} />
      <Route path="/trips" element={<TripListProbe />} />
    </Route>
  </Routes></MemoryRouter>))
}

test('an open member view returns to My trips when refresh discovers deletion', async () => {
  await render()
  expect(container.textContent).toContain('Melbourne with friends')
  mocks.get.mockRejectedValueOnce({ status: 404 })
  await act(async () => window.dispatchEvent(new Event('focus')))
  expect(container.querySelector('[role="status"]').textContent).toContain('no longer available')
  expect(container.textContent).not.toContain('Trip content')
  expect(container.querySelector('nav[aria-label="Current trip"]')).toBeNull()
})

test('opening an already deleted trip shows the unavailable destination message', async () => {
  mocks.get.mockRejectedValue({ status: 404 })
  await render()
  expect(container.querySelector('[role="status"]').textContent).toContain('deleted by its owner')
  expect(container.querySelector('nav[aria-label="Current trip"]')).toBeNull()
})

test('a member whose trip access is removed loses the stale view on a forbidden trip GET', async () => {
  await render()
  mocks.get.mockRejectedValueOnce({ status: 403 })
  await act(async () => window.dispatchEvent(new Event('focus')))
  expect(container.querySelector('[role="status"]').textContent).toContain('no longer have access')
  expect(container.textContent).not.toContain('Trip content')
  expect(container.textContent).not.toContain('Melbourne with friends')
  expect(container.querySelector('nav[aria-label="Current trip"]')).toBeNull()
})

test('a temporary server error does not remove the active trip or claim deletion', async () => {
  await render()
  mocks.get.mockRejectedValueOnce({ status: 503 })
  await act(async () => window.dispatchEvent(new Event('focus')))
  expect(container.textContent).toContain('Melbourne with friends')
  expect(container.textContent).toContain('Trip content')
  expect(container.textContent).not.toContain('no longer available')
})

test('a late deletion response for the old trip cannot redirect a newly opened trip', async () => {
  await render()
  let rejectOld
  mocks.get.mockImplementationOnce(() => new Promise((resolve, reject) => { rejectOld = reject }))
  await act(async () => window.dispatchEvent(new Event('focus')))
  mocks.get.mockResolvedValue({ data: { ...trip, id: 6, name: 'Sydney trip' } })
  await act(async () => [...container.querySelectorAll('a')].find(a => a.textContent === 'Next trip').click())
  await act(async () => rejectOld({ status: 404 }))
  expect(container.textContent).toContain('Sydney trip')
  expect(container.textContent).toContain('Trip content')
  expect(container.textContent).not.toContain('no longer available')
})
