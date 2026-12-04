import { act } from 'react'
import { Link, Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { ApiError, apiClient } from '../api/httpClient'
import { prepareTripCover, waitForTripCover } from '../api/tripCover'
import { mountComponent } from '../testing/mountComponent'
import { ExplorePage } from './ExplorePage'
import { ItineraryPage } from './ItineraryPage'

// Keep DraftPanel, useDraftItinerary, useTripSummary, ItineraryPage and the
// acceptance notice real. Only transport and unrelated external features are
// replaced, so a mocked draft component cannot conceal a broken handoff.
vi.mock('../api/httpClient', async original => ({
  ...await original(),
  apiClient: { get: vi.fn(), post: vi.fn(), delete: vi.fn() },
}))
vi.mock('../api/tripCover', () => ({ prepareTripCover: vi.fn(), waitForTripCover: vi.fn() }))
vi.mock('../weather/useTripWeather', () => ({ useTripWeather: () => ({ forDate: () => null }) }))
vi.mock('../weather/DayWeather', () => ({ DayWeather: () => null, WeatherNotice: () => null }))
vi.mock('../components/ItineraryPlacePreview', () => ({ ItineraryPlacePreview: () => null }))
vi.mock('../review/ReviewPanel', () => ({ ReviewPanel: () => null }))

const trip = {
  id: 17,
  name: 'Auckland, New Zealand getaway',
  destination: 'Auckland, New Zealand',
  startDate: '2026-12-01',
  endDate: '2026-12-05',
  groupSize: 5,
  groupBudget: 15000,
  personalBudget: 3000,
  interests: 'Food, Nature, Culture',
  hasCoverImage: true,
}
const options = ['Auckland, New Zealand', 'Hobart, Australia', 'Wellington, New Zealand'].map(destination => ({
  destination,
  reason: 'Food, gardens and a relaxed city break.',
  route: [destination],
  currency: 'AUD',
  budgetMin: 2500,
  budgetMax: 5000,
  days: [1, 2, 3, 4, 5].map(day => ({ day, summary: `Explore ${destination} on day ${day}.` })),
  costs: ['RETURN_TRANSPORT', 'ACCOMMODATION', 'MEALS', 'LOCAL_TRANSPORT', 'ACTIVITIES'].map(category => ({
    category, min: 500, max: 1000, basis: 'Whole group of five',
  })),
}))
const activities = [
  { name: 'Explore the harbour', activityType: 'ATTRACTION', activityDate: '2026-12-01', startTime: '10:00:00', locationName: 'Viaduct Harbour', latitude: -36.842, longitude: 174.759, notes: 'A gentle waterfront walk.' },
  { name: 'Optional gallery visit', activityType: 'ATTRACTION', activityDate: '2026-12-01', startTime: '12:00:00', locationName: 'Auckland Art Gallery', latitude: -36.851, longitude: 174.766, notes: null },
  { name: 'Walk through the gardens', activityType: 'ATTRACTION', activityDate: '2026-12-01', startTime: '14:00:00', locationName: 'Auckland Domain', latitude: -36.86, longitude: 174.775, notes: 'Leave time to relax.' },
]
const proposal = { itineraryVersion: 'empty-trip-17-v1', activities }
const expectedContext = JSON.stringify({ days: options[0].days, costs: options[0].costs, interests: trip.interests })

let page
let createdTrip
let persistedActivities
let generateResponse
let acceptResponse
const originalDialogMethods = Object.fromEntries(['showModal', 'close'].map(name => [name, Object.getOwnPropertyDescriptor(HTMLDialogElement.prototype, name)]))

function deferred() {
  let resolve, reject
  const promise = new Promise((yes, no) => { resolve = yes; reject = no })
  return { promise, resolve, reject }
}
function LocationProbe() {
  const location = useLocation()
  return <output data-location>{location.pathname}</output>
}
function Overview() {
  return <><h1>Trip overview</h1><Link to="/trips/17/itinerary">Open saved itinerary</Link></>
}
const input = name => page.container.querySelector(`input[name="${name}"]`)
const button = label => [...page.container.querySelectorAll('button')].find(node => node.textContent.trim() === label)
const route = () => page.container.querySelector('[data-location]').textContent
const postCalls = path => apiClient.post.mock.calls.filter(([url]) => url === path)
const draftDialog = () => page.container.querySelector('.recommendation-draft-dialog')

async function mountAndSearch() {
  // mountComponent uses StrictMode; effect replay must not buy a second draft.
  page = mountComponent(<Routes>
    <Route path="/explore" element={<><ExplorePage /><LocationProbe /></>} />
    <Route path="/trips/:tripId" element={<><Overview /><LocationProbe /></>} />
    <Route path="/trips/:tripId/itinerary" element={<><ItineraryPage /><LocationProbe /></>} />
  </Routes>, { route: '/explore' })
  await page.render()
  for (const [name, value] of Object.entries({
    groupSize: '5', startDate: '2026-12-01', endDate: '2026-12-05', budget: '15000', personalBudget: '3000',
  })) await page.type(input(name), value)
  await act(async () => {
    page.container.querySelector('.explore-search-form').dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  })
  expect(postCalls('/destinations/recommendations')).toHaveLength(1)
  expect(page.container.querySelectorAll('article.recommendation')).toHaveLength(3)
}

function expectOnlyOneTripAndCover() {
  expect(postCalls('/trips')).toHaveLength(1)
  expect(prepareTripCover).toHaveBeenCalledExactlyOnceWith(17)
  expect(waitForTripCover).toHaveBeenCalledTimes(1)
  expect(postCalls('/destinations/recommendations')).toHaveLength(1)
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.stubGlobal('ResizeObserver', class { observe() {} disconnect() {} })
  Object.defineProperty(HTMLDialogElement.prototype, 'showModal', { configurable: true, value() { this.open = true } })
  Object.defineProperty(HTMLDialogElement.prototype, 'close', { configurable: true, value() { this.open = false } })
  createdTrip = null
  persistedActivities = []
  generateResponse = async () => ({ data: structuredClone(proposal) })
  acceptResponse = async body => {
    expect(body.itineraryVersion).toBe(proposal.itineraryVersion)
    persistedActivities = body.activities.map((activity, index) => ({ ...activity, id: 101 + index, version: 0 }))
    return { data: structuredClone(persistedActivities) }
  }
  apiClient.get.mockImplementation(async path => {
    if (path === '/account') return { data: { departureCity: 'Sydney, Australia', interests: ['Food', 'Nature', 'Culture'] } }
    if (path === '/destinations/recommendations/status') return { data: { available: true } }
    if (path === '/trips/17') return { data: structuredClone(createdTrip) }
    if (path === '/trips/17/activities') return { data: structuredClone(persistedActivities) }
    throw new Error(`Unexpected GET ${path}`)
  })
  apiClient.post.mockImplementation(async (path, body) => {
    if (path === '/destinations/recommendations') return { data: { options: structuredClone(options) } }
    if (path === '/trips') {
      expect(createdTrip).toBeNull()
      expect(body).not.toHaveProperty('activities')
      createdTrip = { ...trip, ...body }
      return { status: 201, data: structuredClone(createdTrip) }
    }
    if (path === '/trips/17/draft') {
      expect(createdTrip?.id).toBe(17)
      return generateResponse(body)
    }
    if (path === '/trips/17/draft/accept') return acceptResponse(body)
    if (path.startsWith('/trips/17/presence')) return { data: { otherMembers: [], revision: 1 } }
    throw new Error(`Unexpected POST ${path}`)
  })
  apiClient.delete.mockResolvedValue({ data: null })
  prepareTripCover.mockResolvedValue({ data: trip })
  waitForTripCover.mockResolvedValue(undefined)
})

afterEach(async () => {
  await page?.unmount()
  page = null
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
  for (const [name, descriptor] of Object.entries(originalDialogMethods)) {
    if (descriptor) Object.defineProperty(HTMLDialogElement.prototype, name, descriptor)
    else delete HTMLDialogElement.prototype[name]
  }
})

test('recommendation creation waits for the cover, generates once in StrictMode, and persists only the accepted subset', async () => {
  const image = deferred()
  const generation = deferred()
  waitForTripCover.mockReturnValue(image.promise)
  generateResponse = () => generation.promise
  await mountAndSearch()
  await page.click(button('Create this trip'))

  expect(route()).toBe('/explore')
  expect(createdTrip).toMatchObject({ id: 17, groupSize: 5, groupBudget: 15000, personalBudget: 3000, interests: trip.interests })
  expect(postCalls('/trips/17/draft')).toHaveLength(0)
  expect(persistedActivities).toEqual([])

  await act(async () => image.resolve())
  expect(draftDialog()?.open).toBe(true)
  expect(postCalls('/trips/17/draft')).toEqual([['/trips/17/draft', { brief: null, recommendationContext: expectedContext }]])
  expect(button('Skip for now · open trip').disabled).toBe(true)
  expect(postCalls('/trips/17/draft/accept')).toHaveLength(0)

  await act(async () => generation.resolve({ data: structuredClone(proposal) }))
  expect(draftDialog().textContent).toContain('Nothing is added until you accept it.')
  expect(button('Add 3 to itinerary')).toBeDefined()
  expect(postCalls('/trips/17/draft')).toHaveLength(1)
  expect(postCalls('/trips/17/draft/accept')).toHaveLength(0)
  expect(postCalls('/trips/17/activities')).toHaveLength(0)
  expect(persistedActivities).toEqual([])

  const omitted = [...draftDialog().querySelectorAll('label')].find(label => label.textContent.includes('Optional gallery visit'))
  await page.click(omitted.querySelector('input[type="checkbox"]'))
  await page.click(button('Add 2 to itinerary'))

  expect(postCalls('/trips/17/draft/accept')).toEqual([['/trips/17/draft/accept', {
    itineraryVersion: proposal.itineraryVersion, activities: [activities[0], activities[2]],
  }]])
  expect(route()).toBe('/trips/17/itinerary')
  expect(apiClient.get).toHaveBeenCalledWith('/trips/17/activities')
  expect(persistedActivities.map(activity => activity.name)).toEqual(['Explore the harbour', 'Walk through the gardens'])
  expect(page.text()).toContain('2 activities added from the draft.')
  expect(page.text()).toContain('Explore the harbour')
  expect(page.text()).toContain('Walk through the gardens')
  expect(page.text()).not.toContain('Optional gallery visit')
  expect(draftDialog()).toBeNull()
  expectOnlyOneTripAndCover()
})

test('a failed automatic draft can be retried without creating another trip or repeating the cover', async () => {
  let attempts = 0
  generateResponse = async () => {
    if (++attempts === 1) throw new ApiError('Provider unavailable', { status: 503 })
    return { data: structuredClone(proposal) }
  }
  await mountAndSearch()
  await page.click(button('Create this trip'))
  expect(draftDialog()?.open).toBe(true)
  expect(draftDialog().querySelector('[role="alert"]').textContent).toContain('Drafting is temporarily unavailable')
  expect(button('Generate draft').disabled).toBe(false)
  expect(button('Skip for now · open trip').disabled).toBe(false)
  expect(persistedActivities).toEqual([])
  expect(postCalls('/trips/17/draft/accept')).toHaveLength(0)

  await page.click(button('Generate draft'))
  expect(button('Add 3 to itinerary')).toBeDefined()
  expect(postCalls('/trips/17/draft')).toEqual([
    ['/trips/17/draft', { brief: null, recommendationContext: expectedContext }],
    ['/trips/17/draft', { brief: null, recommendationContext: expectedContext }],
  ])
  expect(persistedActivities).toEqual([])
  expect(postCalls('/trips/17/draft/accept')).toHaveLength(0)
  expectOnlyOneTripAndCover()
})

test('failed acceptance retains the selected proposal and reports success only after an explicit successful retry', async () => {
  const save = acceptResponse
  let attempts = 0
  acceptResponse = async body => {
    if (++attempts === 1) throw new ApiError('Could not save the selected activities. Please retry.', { status: 503 })
    return save(body)
  }
  await mountAndSearch()
  await page.click(button('Create this trip'))
  await page.click(button('Add 3 to itinerary'))

  expect(route()).toBe('/explore')
  expect(draftDialog()?.open).toBe(true)
  expect(draftDialog().querySelector('[role="alert"]').textContent).toContain('Could not save the selected activities')
  expect(button('Add 3 to itinerary').disabled).toBe(false)
  expect(page.text()).not.toContain('activities added from the draft.')
  expect(persistedActivities).toEqual([])
  expect(postCalls('/trips/17/draft/accept')).toHaveLength(1)

  await page.click(button('Add 3 to itinerary'))
  expect(postCalls('/trips/17/draft/accept')).toHaveLength(2)
  expect(postCalls('/trips/17/draft/accept')[1][1]).toEqual(postCalls('/trips/17/draft/accept')[0][1])
  expect(route()).toBe('/trips/17/itinerary')
  expect(page.text()).toContain('3 activities added from the draft.')
  expect(persistedActivities).toHaveLength(3)
  expect(postCalls('/trips/17/draft')).toHaveLength(1)
  expectOnlyOneTripAndCover()
})

test('skipping the preview keeps the created trip and leaves its saved itinerary empty', async () => {
  await mountAndSearch()
  await page.click(button('Create this trip'))
  expect(button('Add 3 to itinerary')).toBeDefined()
  await page.click(button('Skip for now · open trip'))

  expect(route()).toBe('/trips/17')
  expect(createdTrip?.id).toBe(17)
  expect(persistedActivities).toEqual([])
  expect(postCalls('/trips/17/draft/accept')).toHaveLength(0)
  const itineraryLink = [...page.container.querySelectorAll('a')].find(link => link.textContent === 'Open saved itinerary')
  await act(async () => itineraryLink.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true })))
  expect(route()).toBe('/trips/17/itinerary')
  expect(page.text()).toContain('No activities yet')
  expect(page.text()).not.toContain('added from the draft.')
  expect(postCalls('/trips/17/draft')).toHaveLength(1)
  expect(postCalls('/trips/17/draft/accept')).toHaveLength(0)
  expectOnlyOneTripAndCover()
})
