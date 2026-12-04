import { act, useEffect } from 'react'
import { Link, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { mountComponent } from '../testing/mountComponent'
import { apiClient } from '../api/httpClient'
import { prepareTripCover, waitForTripCover } from '../api/tripCover'
import { ExplorePage } from './ExplorePage'

vi.mock('../api/httpClient', () => ({ apiClient: { get: vi.fn(), post: vi.fn() } }))
vi.mock('../api/tripCover', () => ({ prepareTripCover: vi.fn(), waitForTripCover: vi.fn() }))
vi.mock('../draft/DraftPanel', () => ({ DraftPanel: ({ tripId, recommendationContext, autoGenerate, onBusyChange }) => {
  useEffect(() => { onBusyChange?.(false) }, [onBusyChange])
  return <section data-draft-preview data-trip-id={tripId} data-auto-generate={String(autoGenerate)}><p>Draft preview</p><output data-draft-context>{recommendationContext}</output></section>
} }))

const options = ['Kyoto', 'Paris', 'Lisbon'].map(destination => ({
  destination, reason: 'A varied city break.', route: [destination], budgetMin: 1000, budgetMax: 2000, currency: 'AUD',
  days: [1, 2].map(day => ({ day, summary: 'Explore the city' })),
  costs: ['RETURN_TRANSPORT', 'ACCOMMODATION', 'MEALS', 'LOCAL_TRANSPORT', 'ACTIVITIES'].map((category, index) => ({ category, min: index ? 0 : 1000, max: index ? 0 : 2000, basis: 'Whole group' })),
}))
const savedTrip = { id: 17, destination: 'Kyoto', hasCoverImage: true, coverTheme: { bg: '#123456' } }
const createTrip = vi.fn()
let page
const originalScrollIntoView = HTMLElement.prototype.scrollIntoView

function deferred() {
  let resolve, reject
  const promise = new Promise((yes, no) => { resolve = yes; reject = no })
  return { promise, resolve, reject }
}
function creationError(status, requestAttempted) {
  return Object.assign(new Error('Could not save this trip.'), { status, requestAttempted })
}
function LocationProbe() {
  const location = useLocation()
  return <><output data-location>{location.pathname}</output><output data-context>{location.state?.recommendationContext || ''}</output></>
}
async function mount() {
  page = mountComponent(<>
    <Link data-leave to="/trips">My trips navigation</Link>
    <Routes>
      <Route path="/explore" element={<ExplorePage />} />
      <Route path="/trips" element={<h1>My trips</h1>} />
      <Route path="/trips/:tripId" element={<h1>Trip overview</h1>} />
    </Routes>
    <LocationProbe />
  </>, { route: '/explore' })
  await page.render()
}
const input = name => page.container.querySelector(`input[name="${name}"]`)
const button = (text, scope = page.container) => [...scope.querySelectorAll('button')].find(node => node.textContent.trim().startsWith(text))
const card = (index = 0) => page.container.querySelectorAll('.recommendation')[index]
const retry = () => button('Retry creating this trip')
const checkbox = () => page.container.querySelector('.explore-creation-check input')
const location = () => page.container.querySelector('[data-location]').textContent
const recommendationCalls = () => apiClient.post.mock.calls.filter(([path]) => path === '/destinations/recommendations')
function expectSavedTripDraft() {
  expect(location()).toBe('/explore')
  const preview = page.container.querySelector('[data-draft-preview]')
  expect(preview.dataset.tripId).toBe('17')
  expect(preview.dataset.autoGenerate).toBe('true')
  expect(page.container.querySelector('.recommendation-draft-dialog').open).toBe(true)
}
async function submit(selector) {
  await act(async () => page.container.querySelector(selector).dispatchEvent(new Event('submit', { bubbles: true, cancelable: true })))
}
async function findOptions(personalBudget = '1000') {
  for (const [name, value] of Object.entries({ startDate: '2026-11-01', endDate: '2026-11-02', budget: '3000', personalBudget })) await page.type(input(name), value)
  await submit('.explore-search-form')
  expect(page.container.querySelectorAll('.recommendation')).toHaveLength(3)
}

beforeEach(() => {
  vi.resetAllMocks()
  page = null
  HTMLDialogElement.prototype.showModal = function () { this.open = true }
  HTMLDialogElement.prototype.close = function () { this.open = false }
  HTMLElement.prototype.scrollIntoView = vi.fn()
  apiClient.get.mockImplementation(async path => ({ data: path.endsWith('/status') ? { available: true } : { departureCity: 'Sydney, Australia', interests: ['Food', 'Culture'] } }))
  createTrip.mockResolvedValue({ data: savedTrip })
  apiClient.post.mockImplementation((path, payload) => path === '/trips' ? createTrip(payload) : Promise.resolve({ data: { options } }))
  prepareTripCover.mockResolvedValue({ data: savedTrip })
  waitForTripCover.mockResolvedValue(undefined)
})
afterEach(async () => {
  await page?.unmount()
  if (originalScrollIntoView) HTMLElement.prototype.scrollIntoView = originalScrollIntoView
  else delete HTMLElement.prototype.scrollIntoView
})

test('a rejected create focuses feedback inside its card and preserves all recommendation options', async () => {
  createTrip.mockRejectedValueOnce(creationError(422, true))
  await mount()
  await findOptions()
  await page.click(button('Create this trip', card(1)))
  const alert = card(1).querySelector('[role="alert"]')
  expect(alert.textContent).toContain('Could not save this trip.')
  expect(document.activeElement).toBe(alert)
  expect(HTMLElement.prototype.scrollIntoView).toHaveBeenCalledWith({ block: 'nearest', behavior: 'smooth' })
  expect(page.container.querySelector('.folio-explore-form [role="alert"]')).toBeNull()
  expect(card(0).querySelector('[role="alert"]')).toBeNull()
  expect(page.container.querySelectorAll('.recommendation')).toHaveLength(3)
  expect(retry().disabled).toBe(false)
  expect(checkbox()).toBeNull()
  expect(recommendationCalls()).toHaveLength(1)
  expect(prepareTripCover).not.toHaveBeenCalled()
})

test('a pre-POST secure-request failure can retry without a duplicate-creation confirmation', async () => {
  createTrip.mockRejectedValueOnce(creationError(503, false))
  await mount()
  await findOptions()
  await page.click(button('Create this trip'))
  expect(checkbox()).toBeNull()
  expect(retry().disabled).toBe(false)
  await page.click(retry())
  expect(createTrip).toHaveBeenCalledTimes(2)
  expect(createTrip.mock.calls[1][0]).toBe(createTrip.mock.calls[0][0])
  expect(recommendationCalls()).toHaveLength(1)
  expectSavedTripDraft()
})

test('retry retains the modal personal budget and exact original payload after the search form changes', async () => {
  createTrip.mockRejectedValueOnce(creationError(422, true))
  prepareTripCover.mockRejectedValue(new Error('Cover unavailable'))
  await mount()
  await findOptions('')
  await page.click(button('Create this trip'))
  expect(createTrip).not.toHaveBeenCalled()
  await page.type(page.container.querySelector('#creation-personal-budget'), '1234.56')
  await submit('.personal-budget-dialog form')
  const originalPayload = createTrip.mock.calls[0][0]
  expect(originalPayload).toMatchObject({ destination: 'Kyoto', personalBudget: 1234.56, groupBudget: 3000, startDate: '2026-11-01', endDate: '2026-11-02', interests: 'Food, Culture' })
  for (const [name, value] of Object.entries({ departure: 'Perth', startDate: '2027-01-01', endDate: '2027-01-08', budget: '8000', personalBudget: '777', interests: 'Nature' })) await page.type(input(name), value)
  expect(card().querySelector('[role="alert"]')).not.toBeNull()
  await page.click(retry())
  expect(createTrip).toHaveBeenCalledTimes(2)
  expect(createTrip.mock.calls[1][0]).toBe(originalPayload)
  expect(createTrip.mock.calls[1][0]).toEqual(originalPayload)
  expect(recommendationCalls()).toHaveLength(1)
  expect(page.text()).toContain('Your trip is saved.')
  expect(page.text()).toContain('Cover unavailable')
  expect(page.container.querySelector('.explore-creation-recovery')).toBeNull()
})

test.each([undefined, 0, 408, 503, 201, 302])('an uncertain status %s keeps creation and new searches locked until an explicit checked retry', async status => {
  createTrip.mockRejectedValue(creationError(status, true))
  await mount()
  await findOptions()
  await page.click(button('Create this trip'))
  expect(card().querySelector('[role="alert"]').textContent).toContain('could not confirm whether this trip was saved')
  if (status >= 100) expect(card().textContent).toContain(`HTTP ${status}`)
  const tripsLink = card().querySelector('a[target="_blank"]')
  expect(tripsLink.getAttribute('href')).toBe('/trips')
  expect(tripsLink.rel).toContain('noopener')
  expect(checkbox().closest('label').textContent).toBe('I checked My trips and this trip is not there.')
  expect(checkbox().checked).toBe(false)
  expect(retry().disabled).toBe(true)
  expect(button('Create this trip', card(1)).disabled).toBe(true)
  expect(button('Find destinations').disabled).toBe(true)
  // Even direct submit events must not discard unresolved creation feedback.
  await submit('.explore-search-form')
  await page.click(retry())
  expect(createTrip).toHaveBeenCalledTimes(1)
  expect(recommendationCalls()).toHaveLength(1)
  expect(page.container.querySelectorAll('.recommendation')).toHaveLength(3)
  await page.click(checkbox())
  expect(retry().disabled).toBe(false)
  await page.click(retry())
  expect(createTrip).toHaveBeenCalledTimes(2)
  expect(createTrip.mock.calls[1][0]).toBe(createTrip.mock.calls[0][0])
  expect(recommendationCalls()).toHaveLength(1)
  expect(checkbox().checked).toBe(false)
  expect(retry().disabled).toBe(true)
})

test.each([undefined, null, {}, { data: {} }, { data: { id: 0 } }, { data: { id: 'wrong-id' } }])('a creation response without a usable ID %j is uncertain and cannot open cover preparation', async response => {
  createTrip.mockResolvedValueOnce(response)
  await mount()
  await findOptions()
  await page.click(button('Create this trip'))
  expect(card().textContent).toContain('without a usable trip ID')
  expect(retry().disabled).toBe(true)
  expect(checkbox().checked).toBe(false)
  expect(prepareTripCover).not.toHaveBeenCalled()
  expect(location()).toBe('/explore')
  await page.click(checkbox())
  await page.click(retry())
  expect(createTrip).toHaveBeenCalledTimes(2)
  expect(recommendationCalls()).toHaveLength(1)
  expectSavedTripDraft()
})

test('local context validation fails before POST and does not require checking My trips', async () => {
  const tooLong = options.map(option => ({ ...option, costs: option.costs.map((cost, index) => ({ ...cost, basis: index ? cost.basis : 'x'.repeat(6500) })) }))
  apiClient.post.mockImplementation((path, payload) => path === '/trips' ? createTrip(payload) : Promise.resolve({ data: { options: tooLong } }))
  await mount()
  await findOptions()
  await page.click(button('Create this trip'))
  expect(card().textContent).toContain('outline is too long')
  expect(checkbox()).toBeNull()
  expect(retry().disabled).toBe(false)
  expect(createTrip).not.toHaveBeenCalled()
  await page.click(retry())
  expect(createTrip).not.toHaveBeenCalled()
  expect(recommendationCalls()).toHaveLength(1)
})

test('Creating trip feedback and the synchronous lock prevent duplicate initial and retry submissions', async () => {
  const first = deferred()
  const second = deferred()
  createTrip.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise)
  await mount()
  await findOptions()
  const createButton = button('Create this trip')
  await act(async () => {
    createButton.dispatchEvent(new MouseEvent('click', { bubbles: true }))
    createButton.dispatchEvent(new MouseEvent('click', { bubbles: true }))
  })
  expect(createTrip).toHaveBeenCalledTimes(1)
  expect(button('Creating trip…').disabled).toBe(true)
  expect(button('Find destinations').disabled).toBe(true)
  expect(prepareTripCover).not.toHaveBeenCalled()
  await act(async () => first.reject(creationError(422, true)))
  const retryButton = retry()
  await act(async () => {
    retryButton.dispatchEvent(new MouseEvent('click', { bubbles: true }))
    retryButton.dispatchEvent(new MouseEvent('click', { bubbles: true }))
  })
  expect(createTrip).toHaveBeenCalledTimes(2)
  expect(button('Creating trip…').disabled).toBe(true)
  await act(async () => second.resolve({ data: savedTrip }))
  expectSavedTripDraft()
  expect(recommendationCalls()).toHaveLength(1)
})

test('a cover failure retries only the cover and carries the original recommendation context into the draft and optional skip', async () => {
  prepareTripCover.mockRejectedValueOnce(new Error('Cover service unavailable'))
  await mount()
  await findOptions()
  await page.click(button('Create this trip'))
  expect(page.text()).toContain('Your trip is saved.')
  expect(page.container.querySelector('dialog').open).toBe(true)
  expect(retry()).toBeUndefined()
  await page.type(input('interests'), 'Nature')
  await page.click(button('Retry cover'))
  expect(createTrip).toHaveBeenCalledTimes(1)
  expect(recommendationCalls()).toHaveLength(1)
  expect(prepareTripCover).toHaveBeenCalledTimes(2)
  expect(prepareTripCover.mock.calls).toEqual([[17], [17]])
  expectSavedTripDraft()
  expect(JSON.parse(page.container.querySelector('[data-draft-context]').textContent)).toEqual({ days: options[0].days, costs: options[0].costs, interests: 'Food, Culture' })
  await page.click(button('Skip for now · open trip'))
  expect(location()).toBe('/trips/17')
  expect(JSON.parse(page.container.querySelector('[data-context]').textContent)).toEqual({ days: options[0].days, costs: options[0].costs, interests: 'Food, Culture' })
})

test('leaving while a creation retry is pending prevents late feedback, cover preparation and navigation', async () => {
  const response = deferred()
  createTrip.mockRejectedValueOnce(creationError(422, true)).mockReturnValueOnce(response.promise)
  await mount()
  await findOptions()
  await page.click(button('Create this trip'))
  await page.click(retry())
  await page.click(page.container.querySelector('[data-leave]'))
  await act(async () => response.resolve({ data: savedTrip }))
  expect(location()).toBe('/trips')
  expect(prepareTripCover).not.toHaveBeenCalled()
  expect(page.container.querySelector('[role="alert"]')).toBeNull()
  expect(createTrip).toHaveBeenCalledTimes(2)
})

test('creation feedback still works in environments without scrollIntoView', async () => {
  delete HTMLElement.prototype.scrollIntoView
  createTrip.mockRejectedValueOnce(creationError(422, true))
  await mount()
  await findOptions()
  await page.click(button('Create this trip'))
  expect(document.activeElement).toBe(card().querySelector('[role="alert"]'))
  expect(retry().disabled).toBe(false)
})
