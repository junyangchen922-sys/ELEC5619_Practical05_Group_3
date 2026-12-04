import { act, useEffect } from 'react'
import { Link, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { mountComponent } from '../testing/mountComponent'
import { apiClient } from '../api/httpClient'
import { prepareTripCover, waitForTripCover } from '../api/tripCover'
import { CreateTripPage } from './CreateTripPage'
import { ExplorePage } from './ExplorePage'

vi.mock('../api/httpClient', () => ({ apiClient: { get: vi.fn(), post: vi.fn() } }))
vi.mock('../api/tripCover', () => ({ prepareTripCover: vi.fn(), waitForTripCover: vi.fn(), uploadTripCover: vi.fn() }))
vi.mock('../components/DestinationInput', () => ({ DestinationInput: ({ value, onChange }) => <input aria-label="Destination" name="destination" value={value} onChange={event => onChange(event.target.value)} /> }))
vi.mock('../components/TripCover', () => ({ CoverPicker: () => null }))
vi.mock('../draft/DraftPanel', () => ({ DraftPanel: ({ tripId, recommendationContext, autoGenerate, onBusyChange, onAccepted }) => {
  useEffect(() => { onBusyChange?.(false) }, [onBusyChange])
  return <section data-draft-preview data-trip-id={tripId} data-auto-generate={String(autoGenerate)}><p>Draft preview</p><output data-draft-context>{recommendationContext}</output><button type="button" onClick={() => onAccepted(2)}>Accept two draft activities</button></section>
} }))

let page
const savedTrip = { id: 17, destination: 'Kyoto', hasCoverImage: true, coverTheme: { bg: '#123456' } }
function deferred() {
  let resolve, reject
  const promise = new Promise((yes, no) => { resolve = yes; reject = no })
  return { promise, resolve, reject }
}
function LocationProbe() {
  const location = useLocation()
  return <><output data-location>{location.pathname}{location.search}</output><output data-route-state>{JSON.stringify(location.state)}</output></>
}
async function mount(route = '/explore') {
  page = mountComponent(<>
    <Link data-leave to="/trips">My trips navigation</Link>
    <Routes>
      <Route path="/explore" element={<ExplorePage />} />
      <Route path="/trips/new" element={<CreateTripPage />} />
      <Route path="/trips" element={<h1>My trips</h1>} />
      <Route path="/trips/:tripId" element={<h1>Trip overview</h1>} />
      <Route path="/trips/:tripId/itinerary" element={<h1>Trip itinerary</h1>} />
    </Routes>
    <LocationProbe />
  </>, { route })
  await page.render()
}
const input = name => page.container.querySelector(`input[name="${name}"]`)
const location = () => page.container.querySelector('[data-location]').textContent
const button = text => [...page.container.querySelectorAll('button')].find(node => node.textContent.includes(text))
async function submit(selector) {
  await act(async () => page.container.querySelector(selector).dispatchEvent(new Event('submit', { bubbles: true, cancelable: true })))
}
async function leave() {
  await act(async () => page.container.querySelector('[data-leave]').dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true })))
}
async function fillCreate() {
  for (const [name, value] of Object.entries({ name: 'After exams', destination: 'Kyoto', startDate: '2026-11-01', endDate: '2026-11-02', groupSize: '2', groupBudget: '3000', personalBudget: '1000' })) await page.type(input(name), value)
}
async function findOptions() {
  for (const [name, value] of Object.entries({ startDate: '2026-11-01', endDate: '2026-11-02', budget: '3000', personalBudget: '1000' })) await page.type(input(name), value)
  await submit('.explore-search-form')
}
const options = ['Kyoto', 'Paris', 'Lisbon'].map(destination => ({
  destination, reason: 'A varied city break.', route: [destination], budgetMin: 1000, budgetMax: 2000, currency: 'AUD',
  days: [1, 2].map(day => ({ day, summary: 'Explore the city' })),
  costs: ['RETURN_TRANSPORT', 'ACCOMMODATION', 'MEALS', 'LOCAL_TRANSPORT', 'ACTIVITIES'].map((category, index) => ({ category, min: index ? 0 : 1000, max: index ? 0 : 2000, basis: 'Whole group' })),
}))
beforeEach(() => {
  vi.resetAllMocks()
  HTMLDialogElement.prototype.showModal = function () { this.open = true }
  HTMLDialogElement.prototype.close = function () { this.open = false }
  apiClient.get.mockImplementation(async path => ({ data: path.endsWith('/status') ? { available: true } : path === '/account' ? { departureCity: 'Sydney, Australia', interests: ['Food', 'Culture'] } : savedTrip }))
  apiClient.post.mockImplementation(async path => ({ data: path === '/destinations/recommendations' ? { options } : savedTrip }))
  prepareTripCover.mockResolvedValue({ data: savedTrip })
  waitForTripCover.mockResolvedValue(undefined)
})
afterEach(async () => { await page?.unmount() })

test('creation disables Cancel while submitting and a late POST cannot checkpoint or navigate after leaving', async () => {
  const response = deferred()
  apiClient.post.mockReturnValue(response.promise)
  await mount('/trips/new')
  await fillCreate()
  await submit('.create-trip-form')
  expect(page.container.querySelector('.create-trip-cancel').disabled).toBe(true)
  expect(page.text()).toContain('the trip may still be saved')
  await leave()
  await act(async () => response.resolve({ data: savedTrip }))
  expect(location()).toBe('/trips')
  expect(apiClient.post).toHaveBeenCalledTimes(1)
})

test('leaving creation while the image is loading cannot open Overview later', async () => {
  const image = deferred()
  waitForTripCover.mockReturnValue(image.promise)
  await mount('/trips/new')
  await fillCreate()
  await submit('.create-trip-form')
  expect(location()).toBe('/trips/new?resume=17')
  await leave()
  await act(async () => image.resolve())
  expect(location()).toBe('/trips')
})

test('cover retry reuses the saved trip and opens Overview only after its image is ready', async () => {
  prepareTripCover.mockRejectedValueOnce(new Error('Cover service unavailable'))
  await mount('/trips/new')
  await fillCreate()
  await submit('.create-trip-form')
  expect(location()).toBe('/trips/new?resume=17')
  expect(page.text()).toContain('Cover service unavailable')
  const image = deferred()
  waitForTripCover.mockReturnValue(image.promise)
  await page.click(button('Prepare cover & continue'))
  expect(location()).toBe('/trips/new?resume=17')
  expect(apiClient.post).toHaveBeenCalledTimes(1)
  await act(async () => image.resolve())
  expect(location()).toBe('/trips/17')
})

test('an uncertain create does not offer a second POST', async () => {
  apiClient.post.mockRejectedValue(new Error('Connection lost'))
  await mount('/trips/new')
  await fillCreate()
  await submit('.create-trip-form')
  expect(page.text()).toContain('Check My Trips before creating another trip')
  expect(page.container.querySelector('.create-trip-form')).toBeNull()
  expect(apiClient.post).toHaveBeenCalledTimes(1)
})

test('saved account departure and interests prefill recommendations', async () => {
  await mount()
  expect(input('departure').value).toBe('Sydney, Australia')
  expect(input('interests').value).toBe('Food, Culture')
  expect(page.text()).toContain('Interests are saved to the trip you choose')
})

test('a late account response preserves each field the user edited', async () => {
  const account = deferred()
  apiClient.get.mockImplementation(path => path === '/account' ? account.promise : Promise.resolve({ data: { available: true } }))
  await mount()
  await page.type(input('departure'), 'Melbourne')
  await page.type(input('interests'), 'Nature')
  await act(async () => account.resolve({ data: { departureCity: 'Sydney', interests: ['Food'] } }))
  expect(input('departure').value).toBe('Melbourne')
  expect(input('interests').value).toBe('Nature')
})

test('a late account response still prefills untouched interests when departure was edited', async () => {
  const account = deferred()
  apiClient.get.mockImplementation(path => path === '/account' ? account.promise : Promise.resolve({ data: { available: true } }))
  await mount()
  await page.type(input('departure'), 'Melbourne')
  await act(async () => account.resolve({ data: { departureCity: 'Sydney', interests: ['Food'] } }))
  expect(input('departure').value).toBe('Melbourne')
  expect(input('interests').value).toBe('Food')
})

test('recommended creation uses the searched preference snapshot and a failed cover has a safe exit', async () => {
  prepareTripCover.mockRejectedValue(new Error('Cover unavailable'))
  await mount()
  await findOptions()
  expect(apiClient.post.mock.calls[0][1]).not.toHaveProperty('interests')
  await page.type(input('interests'), 'Nature')
  await page.type(input('departure'), 'Perth')
  await page.click(button('Create this trip'))
  expect(apiClient.post).toHaveBeenCalledWith('/trips', expect.objectContaining({ interests: 'Food, Culture' }))
  expect(location()).toBe('/explore')
  expect(page.container.querySelector('dialog').open).toBe(true)
  expect(page.text()).toContain('Cover unavailable')
  await page.click(button('Keep trip and return to My trips'))
  expect(location()).toBe('/trips')
  expect(apiClient.post.mock.calls.filter(([path]) => path === '/trips')).toHaveLength(1)
})

test('recommended creation never navigates back after leaving during image preparation', async () => {
  const image = deferred()
  waitForTripCover.mockReturnValue(image.promise)
  await mount()
  await findOptions()
  await page.click(button('Create this trip'))
  expect(location()).toBe('/explore')
  expect(button('Keep trip and return to My trips')).toBeUndefined()
  await leave()
  await act(async () => image.resolve())
  expect(location()).toBe('/trips')
})

test('a late recommended creation response does not begin cover navigation after leaving', async () => {
  const createResponse = deferred()
  apiClient.post.mockImplementation(path => path === '/trips' ? createResponse.promise : Promise.resolve({ data: { options } }))
  await mount()
  await findOptions()
  await page.click(button('Create this trip'))
  await leave()
  await act(async () => createResponse.resolve({ data: savedTrip }))
  expect(location()).toBe('/trips')
  expect(prepareTripCover).not.toHaveBeenCalled()
})

test('a recommended trip opens its automatic draft only after the cover is ready and acceptance keeps the added count', async () => {
  const image = deferred()
  waitForTripCover.mockReturnValue(image.promise)
  await mount()
  await findOptions()
  await page.click(button('Create this trip'))
  expect(page.container.querySelector('[data-draft-preview]')).toBeNull()
  expect(page.text()).toContain('before drafting your daily activities')
  await page.type(input('interests'), 'Nature')
  await act(async () => image.resolve())
  const preview = page.container.querySelector('[data-draft-preview]')
  expect(preview.dataset.tripId).toBe('17')
  expect(preview.dataset.autoGenerate).toBe('true')
  expect(page.container.querySelector('.recommendation-draft-dialog').open).toBe(true)
  expect(page.container.querySelector('dialog[aria-label="Preparing destination cover"]')).toBeNull()
  expect(JSON.parse(page.container.querySelector('[data-draft-context]').textContent)).toEqual({ days: options[0].days, costs: options[0].costs, interests: 'Food, Culture' })
  expect(page.text()).toContain('Nothing is added until you accept it.')
  expect(location()).toBe('/explore')
  expect(apiClient.post.mock.calls.map(([path]) => path)).toEqual(['/destinations/recommendations', '/trips'])
  await page.click(button('Accept two draft activities'))
  expect(location()).toBe('/trips/17/itinerary')
  expect(JSON.parse(page.container.querySelector('[data-route-state]').textContent)).toEqual({ draftAcceptance: { tripId: '17', count: 2 } })
  expect(apiClient.post.mock.calls.filter(([path]) => path === '/trips')).toHaveLength(1)
})

test('explicitly skipping the recommendation draft opens the saved trip with its original context', async () => {
  await mount()
  await findOptions()
  await page.click(button('Create this trip'))
  expect(location()).toBe('/explore')
  expect(page.text()).toContain('Skipping keeps the trip and discards this unsaved preview.')
  expect(button('Skip for now · open trip').disabled).toBe(false)
  await page.click(button('Skip for now · open trip'))
  expect(location()).toBe('/trips/17')
  const state = JSON.parse(page.container.querySelector('[data-route-state]').textContent)
  expect(JSON.parse(state.recommendationContext)).toEqual({ days: options[0].days, costs: options[0].costs, interests: 'Food, Culture' })
  expect(state).not.toHaveProperty('draftAcceptance')
  expect(apiClient.post.mock.calls.map(([path]) => path)).toEqual(['/destinations/recommendations', '/trips'])
})
