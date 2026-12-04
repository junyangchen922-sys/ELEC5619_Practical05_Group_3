import { Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { mountComponent } from '../testing/mountComponent'
import { ItineraryPage } from './ItineraryPage'
const mocks = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), accept: vi.fn(), generate: vi.fn() }))
const trip = { id: 5, name: 'Christmas break', destination: 'Sydney', startDate: '2026-12-20', endDate: '2026-12-22' }
const suggestions = [
  { id: 11, activityDate: '2026-12-20', startTime: '10:00', name: 'Visit the harbour', activityType: 'ATTRACTION', locationName: 'Sydney Harbour' },
  { id: 12, activityDate: '2026-12-20', startTime: '12:00', name: 'Unselected suggestion', activityType: 'ATTRACTION', locationName: 'Sydney' },
  { id: 13, activityDate: '2026-12-20', startTime: '14:00', name: 'Explore the gardens', activityType: 'ATTRACTION', locationName: 'Botanic Garden' },
]
vi.mock('../api/httpClient', async original => ({ ...await original(), apiClient: { get: mocks.get, post: mocks.post, delete: vi.fn(async () => ({})) } }))
vi.mock('../draft/useTripSummary', () => ({ useTripSummary: () => trip }))
vi.mock('../draft/useDraftItinerary', () => ({ useDraftItinerary: () => ({ generate: mocks.generate, accept: mocks.accept, proposal: { activities: suggestions }, selected: new Set([0, 2]), generating: false, accepting: false, toggle: vi.fn(), discard: vi.fn() }) }))
vi.mock('../weather/useTripWeather', () => ({ useTripWeather: () => ({ forDate: () => null }) }))
vi.mock('../weather/DayWeather', () => ({ DayWeather: () => null }))
vi.mock('../components/ItineraryPlacePreview', () => ({ ItineraryPlacePreview: () => null }))
vi.mock('../review/ReviewPanel', () => ({ ReviewPanel: () => null }))
let page, saved
beforeEach(() => {
  vi.stubGlobal('ResizeObserver', class { observe() {} disconnect() {} })
  saved = []
  mocks.get.mockReset().mockImplementation(async path => {
    if (path === '/trips/5') return { data: trip }
    if (path === '/trips/5/activities') return { data: structuredClone(saved) }
    throw new Error(`Unexpected GET ${path}`)
  })
  mocks.post.mockReset().mockResolvedValue({ data: { otherMembers: [], revision: 1 } })
  mocks.accept.mockReset().mockImplementation(async () => { saved = [suggestions[0], suggestions[2]]; return saved })
})
afterEach(async () => { await page?.unmount(); page = null; vi.clearAllMocks(); vi.unstubAllGlobals() })
async function render() {
  page = mountComponent(<Routes>
    <Route path="/trips/:tripId/draft" element={<ItineraryPage />} />
    <Route path="/trips/:tripId/itinerary" element={<ItineraryPage />} />
  </Routes>, { route: '/trips/5/draft' })
  await page.render()
}
test('accepting a subset navigates to a refreshed itinerary and announces the actual added count', async () => {
  await render()
  await page.click([...page.container.querySelectorAll('button')].find(b => b.textContent === 'Add 2 to itinerary'))
  expect(page.text()).toContain('2 activities added from the draft.')
  expect(page.text()).toContain('Visit the harbour')
  expect(page.text()).toContain('Explore the gardens')
  expect(page.text()).not.toContain('Unselected suggestion')
  expect(page.container.querySelector('[aria-label="AI draft itinerary"]')).toBeNull()
})
test('unsuccessful draft acceptance stays on the proposal without a success notification', async () => {
  mocks.accept.mockResolvedValue(null)
  await render()
  await page.click([...page.container.querySelectorAll('button')].find(b => b.textContent === 'Add 2 to itinerary'))
  expect(page.container.querySelector('[aria-label="AI draft itinerary"]')).not.toBeNull()
  expect(page.text()).not.toContain('added from the draft.')
})
