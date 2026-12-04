import { act } from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { mountComponent } from '../testing/mountComponent'
import { notifyTripUpdated } from '../trips/tripRefresh'
import { useLocation } from 'react-router-dom'

vi.mock('../api/httpClient', () => ({ apiClient: { get: vi.fn() } }))
vi.mock('../components/TripCover', () => ({ TripCover: () => null }))
const { apiClient } = await import('../api/httpClient')
const { TripListPage } = await import('./TripListPage')

let page
const trip = { id: 5, name: 'Melbourne getaway', destination: 'Melbourne', startDate: '2999-11-01', endDate: '2999-11-06', groupSize: 2, memberCount: 3 }
beforeEach(() => { apiClient.get.mockReset(); vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible') })
afterEach(async () => { await page?.unmount(); vi.restoreAllMocks(); vi.useRealTimers() })

function LocationProbe() {
  const location = useLocation()
  return <output>{JSON.stringify(location)}</output>
}

test('saved trips use actual membership and refresh after local or remote changes', async () => {
  apiClient.get.mockResolvedValue({ data: [trip] })
  page = mountComponent(<TripListPage />)
  await page.render()
  expect(page.text()).toContain('3 travellers')
  expect(page.text()).not.toContain('2 travellers')
  apiClient.get.mockResolvedValue({ data: [{ ...trip, memberCount: 4 }] })
  await act(async () => window.dispatchEvent(new Event('focus')))
  expect(page.text()).toContain('4 travellers')
  apiClient.get.mockResolvedValue({ data: [{ ...trip, name: 'Christmas trip', memberCount: 1 }] })
  await act(async () => notifyTripUpdated(5))
  expect(page.text()).toContain('Christmas trip')
  expect(page.text()).toContain('1 traveller')
  expect(page.text()).not.toContain('1 travellers')
})

test('missing membership data is not replaced with the planned party size', async () => {
  apiClient.get.mockResolvedValue({ data: [{ ...trip, memberCount: undefined }] })
  page = mountComponent(<TripListPage />)
  await page.render()
  expect(page.text()).toContain('Members unavailable')
  expect(page.text()).not.toContain('2 travellers')
})

test('deletion success is dismissible and consumed without removing unrelated route state', async () => {
  apiClient.get.mockResolvedValue({ data: [] })
  page = mountComponent(<><TripListPage /><LocationProbe /></>, { route: {
    pathname: '/trips', search: '?view=all', hash: '#collection',
    state: { tripDeletion: { tripId: 5, name: trip.name }, retained: 'keep' },
  } })
  await page.render()
  expect(page.container.querySelector('[role="status"]').textContent).toContain('“Melbourne getaway” was deleted for everyone.')
  const destination = JSON.parse(page.container.querySelector('output').textContent)
  expect(destination).toMatchObject({ pathname: '/trips', search: '?view=all', hash: '#collection', state: { retained: 'keep' } })
  await page.click(page.container.querySelector('[aria-label="Dismiss trip notice"]'))
  expect(page.text()).not.toContain('was deleted for everyone')
  await page.unmount()
  page = mountComponent(<TripListPage />, { route: destination })
  await page.render()
  expect(page.text()).not.toContain('was deleted for everyone')
})

test('an unavailable trip explanation is shown once and consumed from history state', async () => {
  apiClient.get.mockResolvedValue({ data: [] })
  const message = 'This trip is no longer available. It may have been deleted by its owner.'
  page = mountComponent(<><TripListPage /><LocationProbe /></>, { route: { pathname: '/trips', state: { tripUnavailableMessage: message } } })
  await page.render()
  expect(page.container.querySelector('[role="status"]').textContent).toContain(message)
  expect(JSON.parse(page.container.querySelector('output').textContent).state).toBeNull()
})

test('a trip in progress shares the current/upcoming filter but keeps its own status', async () => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-11-03T12:00:00'))
  apiClient.get.mockResolvedValue({ data: [{ ...trip, startDate: '2026-11-01', endDate: '2026-11-06' }] })
  page = mountComponent(<TripListPage />)
  await page.render()
  expect(page.container.querySelector('[aria-pressed="true"]').textContent).toBe('Current & upcoming')
  expect(page.container.querySelector('.eyebrow').textContent).toBe('01 / IN PROGRESS')
  expect(page.text()).toContain(trip.name)
})
