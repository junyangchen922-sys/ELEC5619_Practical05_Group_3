import { act } from 'react'
import { createRoot } from 'react-dom/client'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'

vi.mock('../api/httpClient', () => ({
  ApiError: class ApiError extends Error {},
  apiClient: { get: vi.fn(), post: vi.fn(), put: vi.fn(), delete: vi.fn() },
}))
vi.mock('../weather/useTripWeather', () => ({ useTripWeather: () => ({ forDate: () => null }) }))
vi.mock('../weather/DayWeather', () => ({ DayWeather: () => null }))
vi.mock('../components/ReferencePlaceMap', () => ({ ReferencePlaceMap: () => null }))
vi.mock('../components/ItineraryPlacePreview', () => ({ ItineraryPlacePreview: () => null }))
vi.mock('../components/ActivityPhoto', () => ({ ActivityPhotoPicker: () => null }))
vi.mock('../draft/DraftPanel', () => ({ DraftPanel: () => null }))
vi.mock('../review/ReviewPanel', () => ({ ReviewPanel: () => null }))
vi.mock('../components/PlaceAutocomplete', () => ({ PlaceAutocomplete: ({ value, onChange, onSelect }) => <><input aria-label="Place search" value={value} onChange={event => onChange(event.target.value)} /><button onClick={() => onSelect({ name: 'Selected museum', latitude: -37, longitude: 145 })}>Choose result</button></> }))
vi.mock('../components/DesignFlow', () => ({
  Breadcrumb: ({ trip }) => <span>{trip?.name}</span>,
  DayTabs: ({ value, onChange }) => <input aria-label="Selected day" value={value} onChange={event => onChange(event.target.value)} />,
  DesignDialog: ({ children }) => <div role="dialog">{children}</div>,
}))

const { apiClient } = await import('../api/httpClient')
const { MapPage } = await import('./MapPage')
const { ItineraryPage } = await import('./ItineraryPage')
const { useTripSummary } = await import('../draft/useTripSummary')

let container, root, trip
beforeEach(() => {
  globalThis.IS_REACT_ACT_ENVIRONMENT = true
  trip = { id: 1, name: 'Journey', destination: 'Melbourne', startDate: '2026-11-01', endDate: '2026-11-06' }
  container = document.createElement('div')
  document.body.append(container)
  apiClient.get.mockImplementation(async path => {
    if (path === '/trips/1') return { data: { ...trip } }
    if (path.includes('/map?')) return { data: { activities: [] } }
    if (path.endsWith('/activities')) return { data: [] }
    throw new Error(`Unexpected request: ${path}`)
  })
  apiClient.post.mockResolvedValue({ data: { changedByAnotherMember: true, revision: 1, otherMembers: [] } })
  apiClient.delete.mockResolvedValue({})
})
afterEach(async () => {
  await act(async () => root?.unmount())
  container.remove()
  vi.clearAllMocks()
})
async function mount(element, path) {
  await act(async () => {
    root = createRoot(container)
    root.render(<MemoryRouter initialEntries={[path]}><Routes><Route path="/trips/:tripId/*" element={element} /></Routes></MemoryRouter>)
  })
}
async function input(node, value) {
  await act(async () => {
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(node, value)
    node.dispatchEvent(new Event('input', { bubbles: true }))
  })
}
async function click(label) {
  const button = [...container.querySelectorAll('button')].find(node => node.textContent.trim() === label)
  expect(button).toBeTruthy()
  await act(async () => button.click())
}
async function refresh() {
  await act(async () => window.dispatchEvent(new CustomEvent('trip-updated', { detail: { tripId: 1 } })))
}

test('map follows the selected relative day, preserves place input, and reloads collaborative changes', async () => {
  await mount(<MapPage />, '/trips/1/map')
  await input(container.querySelector('[aria-label="Selected day"]'), '2026-11-03')
  await click('Find a place')
  await input(container.querySelector('[aria-label="Place search"]'), 'museum near hotel')
  const before = apiClient.get.mock.calls.filter(([path]) => path.includes('/map?')).length
  await refresh()
  expect(apiClient.get.mock.calls.filter(([path]) => path.includes('/map?'))).toHaveLength(before + 1)
  trip = { ...trip, startDate: '2026-12-01', endDate: '2026-12-06' }
  await refresh()
  expect(container.querySelector('[aria-label="Selected day"]').value).toBe('2026-12-03')
  expect(container.querySelector('[aria-label="Place search"]').value).toBe('museum near hotel')
  expect(container.querySelector('a.design-outline-action').getAttribute('href')).toBe('/trips/1/itinerary?date=2026-12-03')
  expect(apiClient.get).toHaveBeenCalledWith('/trips/1/map?date=2026-12-03')
})

test('itinerary refresh preserves unsaved inputs, moves selected day, and explicit refresh reloads metadata and activities', async () => {
  await mount(<ItineraryPage />, '/trips/1/itinerary')
  await input(container.querySelector('[aria-label="Selected day"]'), '2026-11-03')
  await click('+ Add activity')
  await input(container.querySelector('input[name="name"]'), 'Unfinished personal plan')
  const activityCalls = () => apiClient.get.mock.calls.filter(([path]) => path.endsWith('/activities')).length
  const before = activityCalls()
  await refresh()
  expect(activityCalls()).toBe(before + 1)
  trip = { ...trip, startDate: '2026-12-01', endDate: '2026-12-06' }
  await refresh()
  expect(container.querySelector('[aria-label="Selected day"]').value).toBe('2026-12-03')
  expect(container.querySelector('input[name="name"]').value).toBe('Unfinished personal plan')
  expect(container.querySelector('input[name="activityDate"]').value).toBe('2026-11-03')
  expect(activityCalls()).toBe(before + 2)
  const tripCalls = apiClient.get.mock.calls.filter(([path]) => path === '/trips/1').length
  await click('Itinerary changed · Refresh')
  expect(activityCalls()).toBe(before + 3)
  expect(apiClient.get.mock.calls.filter(([path]) => path === '/trips/1')).toHaveLength(tripCalls + 1)
})

test('a delayed old map response cannot replace shifted-day stops', async () => {
  let finishOld
  apiClient.get.mockImplementation(async path => {
    if (path === '/trips/1') return { data: { ...trip } }
    if (path.endsWith('date=2026-11-01')) return new Promise(resolve => { finishOld = resolve })
    return { data: { activities: [{ id: 2, name: 'New day stop', latitude: -37, longitude: 145 }] } }
  })
  await mount(<MapPage />, '/trips/1/map')
  trip = { ...trip, startDate: '2026-12-01', endDate: '2026-12-06' }
  await refresh()
  expect(container.textContent).toContain('New day stop')
  await act(async () => finishOld({ data: { activities: [{ id: 1, name: 'Stale stop', latitude: -37, longitude: 145 }] } }))
  expect(container.textContent).toContain('New day stop')
  expect(container.textContent).not.toContain('Stale stop')
})

test('draft trip summary updates without discarding the surrounding draft view', async () => {
  function Summary() { const value = useTripSummary(1); return <p>{value?.name} {value?.startDate}</p> }
  await mount(<Summary />, '/trips/1/draft')
  trip = { ...trip, name: 'Updated journey', startDate: '2026-12-01', endDate: '2026-12-06' }
  await refresh()
  expect(container.textContent).toContain('Updated journey 2026-12-01')
})


test('map refresh shows another member’s stops chronologically without losing the search input', async () => {
  let stops = [{ id: 1, name: 'Old stop', startTime: '10:00', latitude: -37, longitude: 145 }]
  apiClient.get.mockImplementation(async path => path === '/trips/1' ? { data: { ...trip } } : { data: { activities: stops } })
  await mount(<MapPage />, '/trips/1/map')
  await click('Find a place')
  await input(container.querySelector('[aria-label="Place search"]'), 'unfinished query')
  stops = [
    { id: 2, name: 'Lunch', startTime: '13:00', sortOrder: 0, latitude: -37, longitude: 145 },
    { id: 3, name: 'Morning stop', startTime: '09:00', sortOrder: 2, latitude: -37, longitude: 145 },
    { id: 4, name: 'Anytime stop', startTime: null, sortOrder: 1, latitude: -37, longitude: 145 },
  ]
  await refresh()
  expect(container.querySelector('[aria-label="Place search"]').value).toBe('unfinished query')
  await click('Day stops')
  expect([...container.querySelectorAll('.map-select-stop')].map(node => node.textContent)).toEqual(['Morning stop', 'Lunch', 'Anytime stop'])
  expect(container.textContent).not.toContain('Old stop')
})

test('a saved map activity remains confirmed when refresh fails and retry only reads', async () => {
  await mount(<MapPage />, '/trips/1/map')
  await click('Find a place'); await click('Choose result')
  apiClient.get.mockRejectedValueOnce(new Error('map offline'))
  await click('Add to this day')
  expect(container.textContent).toContain('Selected museum added')
  expect(container.textContent).toContain('Saved successfully, but the map could not refresh')
  expect(container.textContent).not.toContain('Add to this day')
  const writes = apiClient.post.mock.calls.length
  await click('Refresh map')
  expect(apiClient.post).toHaveBeenCalledTimes(writes)
  expect(container.textContent).not.toContain('Saved successfully, but the map could not refresh')
})
