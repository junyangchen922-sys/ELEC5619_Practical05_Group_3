import { act, useState } from 'react'
import { Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { ItineraryPage } from './ItineraryPage'
import { mountComponent } from '../testing/mountComponent'

const api = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), put: vi.fn(), delete: vi.fn() }))
vi.mock('../api/httpClient', async original => ({ ...await original(), apiClient: api }))
vi.mock('../weather/useTripWeather', () => ({ useTripWeather: () => ({ forDate: () => null }) }))
vi.mock('../weather/DayWeather', () => ({ DayWeather: () => null }))
vi.mock('../components/ItineraryPlacePreview', () => ({ ItineraryPlacePreview: () => null }))
vi.mock('../components/PlaceAutocomplete', () => ({ PlaceAutocomplete: () => null }))
vi.mock('../draft/DraftPanel', () => ({ DraftPanel: function DraftPanel() {
  const [brief, setBrief] = useState('')
  return <input aria-label="Draft brief" value={brief} onChange={event => setBrief(event.target.value)}/>
} }))

const original = { id: 9, name: 'Museum visit', activityDate: '2026-11-03', startTime: '10:00:00', activityType: 'ATTRACTION', locationName: 'Museum', version: 1 }
let page, activities, presencePoll, changed, failActivities
beforeEach(() => {
  Object.values(api).forEach(mock => mock.mockReset())
  activities = [{ ...original }]
  changed = false
  failActivities = false
  api.get.mockImplementation(async path => {
    if (path === '/trips/5') return { data: { id: 5, destination: 'Melbourne', startDate: '2026-11-01', endDate: '2026-11-03' } }
    if (path.endsWith('/activities')) {
      if (failActivities) throw new Error('Activities temporarily unavailable')
      return { data: structuredClone(activities) }
    }
    throw new Error(path)
  })
  api.post.mockImplementation(async path => {
    if (path.includes('/presence')) return { data: { otherMembers: [{ displayName: 'Alice' }], revision: changed ? 2 : 1, changedByAnotherMember: changed } }
    if (path.endsWith('/review')) return { data: { outcome: 'FINDINGS', findings: [{ date: '2026-11-03', category: 'TRAVEL_TIME', summary: 'Allow time to travel.', activityIds: [9] }] } }
    throw new Error(path)
  })
  api.delete.mockResolvedValue({})
  vi.spyOn(window, 'setInterval').mockImplementation((callback, delay) => { if (delay === 10000) presencePoll = callback; return 1 })
  vi.spyOn(window, 'clearInterval').mockImplementation(() => {})
  vi.stubGlobal('ResizeObserver', class { observe() {} disconnect() {} })
  Element.prototype.scrollIntoView = vi.fn()
})
afterEach(async () => { await page?.unmount(); page = null; vi.restoreAllMocks(); vi.unstubAllGlobals() })
async function render(section) {
  page = mountComponent(<Routes><Route path="/trips/:tripId/*" element={<ItineraryPage/>}/></Routes>, { route: `/trips/5/${section}` })
  await page.render()
}
function button(label) {
  const result = [...page.container.querySelectorAll('button')].find(item => item.textContent.trim() === label)
  expect(result).toBeTruthy()
  return result
}

test('a review finding navigates to its activity day and focuses the expanded itinerary stop', async () => {
  await render('review')
  await page.click(button('Review itinerary'))
  const link = page.container.querySelector('.review-finding-links a')
  expect(link.getAttribute('href')).toBe('/trips/5/itinerary?date=2026-11-03&activity=9')
  await act(async () => link.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true })))
  const target = page.container.querySelector('#itinerary-activity-9')
  expect(target).not.toBeNull()
  expect(target.querySelector('.timeline-trigger').getAttribute('aria-expanded')).toBe('true')
  expect(document.activeElement).toBe(target)
})

test('collaborator presence updates refresh review activities and keep the existing report visibly stale', async () => {
  await render('review')
  await page.click(button('Review itinerary'))
  expect(page.text()).toContain('Allow time to travel.')
  expect(page.text()).not.toContain('changed since this review')
  activities = [{ ...original, name: 'Changed museum stop', version: 2 }]
  changed = true
  await act(async () => presencePoll())
  expect(page.text()).toContain('Itinerary changed · Refresh')
  expect(page.text()).toContain('changed since this review')
  expect(page.text()).toContain('Allow time to travel.')
  expect(page.container.querySelector('.review-finding-links a').textContent).toBe('Changed museum stop')
  await page.click(button('Review again'))
  expect(page.text()).not.toContain('changed since this review')
})

test('failed background refresh preserves the report and disables review until data is refreshed', async () => {
  await render('review')
  await page.click(button('Review itinerary'))
  failActivities = true
  await act(async () => window.dispatchEvent(new Event('focus')))
  expect(page.text()).toContain('Allow time to travel.')
  expect(page.text()).toContain('latest itinerary could not be verified')
  expect(button('Review again').disabled).toBe(true)
  failActivities = false
  activities = [{ ...original, version: 2 }]
  await page.click(button('Retry itinerary refresh'))
  expect(button('Review again').disabled).toBe(false)
  expect(page.text()).toContain('changed since this review')
})

test('draft inputs survive successful and failed collaborator refreshes', async () => {
  await render('draft')
  await page.type(page.container.querySelector('[aria-label="Draft brief"]'), 'A quiet morning by the harbour')
  changed = true
  await act(async () => presencePoll())
  expect(page.container.querySelector('[aria-label="Draft brief"]').value).toBe('A quiet morning by the harbour')
  failActivities = true
  await act(async () => window.dispatchEvent(new Event('focus')))
  expect(page.container.querySelector('[aria-label="Draft brief"]').value).toBe('A quiet morning by the harbour')
  expect(page.text()).toContain('Activities temporarily unavailable')
})


test('a delayed older refresh cannot replace the latest collaborator activities', async () => {
  await render('review')
  await page.click(button('Review itinerary'))
  let finishOld
  let deferNext = true
  const getNormally = api.get.getMockImplementation()
  api.get.mockImplementation(async path => {
    if (path.endsWith('/activities') && deferNext) {
      deferNext = false
      return new Promise(resolve => { finishOld = resolve })
    }
    return getNormally(path)
  })
  await act(async () => window.dispatchEvent(new Event('focus')))
  activities = [{ ...original, name: 'Newest shared stop', version: 3 }]
  changed = true
  await act(async () => presencePoll())
  expect(page.container.querySelector('.review-finding-links a').textContent).toBe('Newest shared stop')
  await act(async () => finishOld({ data: [{ ...original, name: 'Outdated response', version: 2 }] }))
  expect(page.container.querySelector('.review-finding-links a').textContent).toBe('Newest shared stop')
  expect(page.text()).toContain('changed since this review')
})
