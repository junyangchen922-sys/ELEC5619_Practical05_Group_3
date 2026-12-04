import { act } from 'react'
import { Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { ItineraryPage } from './ItineraryPage'
import { ApiError } from '../api/httpClient'
import { mountComponent } from '../testing/mountComponent'

const mocks = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), put: vi.fn(), delete: vi.fn() }))
vi.mock('../api/httpClient', async original => ({ ...await original(), apiClient: mocks }))
vi.mock('../weather/useTripWeather', () => ({ useTripWeather: () => ({ forDate: () => null }) }))
vi.mock('../weather/DayWeather', () => ({ DayWeather: () => null }))
vi.mock('../components/ItineraryPlacePreview', () => ({ ItineraryPlacePreview: () => null }))
vi.mock('../draft/DraftPanel', () => ({ DraftPanel: () => null }))
vi.mock('../review/ReviewPanel', () => ({ ReviewPanel: () => null }))
vi.mock('../components/PlaceAutocomplete', () => ({ PlaceAutocomplete: ({ value, onChange, id }) => <input id={id} value={value} onChange={event => onChange(event.target.value)} /> }))

const original = { id: 9, name: 'Museum visit', activityDate: '2026-11-01', startTime: '10:00:00', activityType: 'ATTRACTION', locationName: 'Melbourne Museum', latitude: -37.8, longitude: 144.9, notes: 'Original notes', version: 1, hasPhoto: true }
let page, activities
beforeEach(() => {
  for (const mock of Object.values(mocks)) mock.mockReset()
  activities = [{ ...original }]
  mocks.get.mockImplementation(async path => {
    if (path === '/trips/5') return { data: { id: 5, name: 'Our holiday', destination: 'Melbourne', startDate: '2026-11-01', endDate: '2026-11-03' } }
    if (path === '/trips/5/activities') return { data: structuredClone(activities) }
    throw new Error(`Unexpected GET: ${path}`)
  })
  mocks.post.mockImplementation(async path => {
    if (path.includes('/presence')) return { data: { otherMembers: [], revision: 1 } }
    return { data: {} }
  })
  mocks.delete.mockResolvedValue({})
  vi.stubGlobal('ResizeObserver', class { observe() {} disconnect() {} })
  vi.spyOn(window, 'requestAnimationFrame').mockImplementation(callback => { callback(); return 1 })
  vi.spyOn(window, 'cancelAnimationFrame').mockImplementation(() => {})
  vi.spyOn(window, 'confirm').mockReturnValue(true)
  HTMLDialogElement.prototype.showModal = function () { this.open = true }
  HTMLDialogElement.prototype.close = function () { this.open = false }
  Element.prototype.scrollIntoView = vi.fn()
})
afterEach(async () => { await page?.unmount(); page = null; vi.restoreAllMocks(); vi.unstubAllGlobals() })

async function render(route = '/trips/5/itinerary') {
  page = mountComponent(<Routes><Route path="/trips/:tripId/itinerary" element={<ItineraryPage />} /></Routes>, { route })
  await page.render()
}
function button(label, within = page.container) {
  const found = [...within.querySelectorAll('button')].find(node => node.textContent.trim() === label)
  expect(found, `Button ${label}`).toBeTruthy()
  return found
}
function dialog() { return page.container.querySelector('dialog[open]') }
async function edit() {
  await page.click(page.container.querySelector('.timeline-trigger'))
  await page.click(button('Edit activity'))
}
async function submit() { await act(async () => dialog().querySelector('form').dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))) }

test('ordinary save failure is visible and focused inside the open editor without losing input', async () => {
  mocks.put.mockRejectedValue(new ApiError('The service is temporarily unavailable', { status: 503 }))
  await render(); await edit()
  expect(dialog().querySelector('input[type="file"]')).toBeNull()
  expect(dialog().textContent).not.toContain('Activity photo')
  await page.type(dialog().querySelector('[name="name"]'), 'My revised museum visit')
  await submit()
  expect(dialog().querySelector('[role="alert"]').textContent).toContain('temporarily unavailable')
  expect(dialog().querySelector('[name="name"]').value).toBe('My revised museum visit')
  expect(document.activeElement).toBe(dialog().querySelector('[aria-label="Activity feedback"]'))
  expect(page.container.querySelectorAll('[aria-label="Activity feedback"]')).toHaveLength(1)
  expect(button('Save changes').disabled).toBe(false)
  expect(mocks.put.mock.calls[0][1]).not.toHaveProperty('photoBase64')
  expect(mocks.put.mock.calls[0][1]).not.toHaveProperty('photo')
  expect(mocks.put.mock.calls[0][1]).toMatchObject({ latitude: -37.8, longitude: 144.9 })
})

test('409 details and reapply stay inside the editor, retry with the latest version and close only after success', async () => {
  let finishSave
  mocks.put.mockImplementationOnce(async () => {
    activities = [{ ...original, name: 'Changed by friend', version: 2 }]
    throw new ApiError('Concurrent update', { status: 409 })
  }).mockImplementationOnce(() => new Promise(resolve => { finishSave = resolve }))
  await render(); await edit()
  await page.type(dialog().querySelector('[name="name"]'), 'My pending museum edit')
  await submit()
  const conflict = dialog().querySelector('[aria-label="Itinerary conflict"]')
  expect(conflict.textContent).toContain('Changed by friend')
  expect(conflict.textContent).toContain('My pending museum edit')
  await page.click(button('Reapply my input and resubmit', dialog()))
  expect(mocks.put.mock.calls[0][1].version).toBe(1)
  expect(mocks.put.mock.calls[1]).toEqual(['/trips/5/activities/9', expect.objectContaining({ version: 2, name: 'My pending museum edit' })])
  expect(button('Discard my changes', dialog()).disabled).toBe(true)
  await page.click(dialog().querySelector('[aria-label="Close dialog"]'))
  expect(dialog()).not.toBeNull()
  await act(async () => { activities = [{ ...activities[0], name: 'My pending museum edit', version: 3 }]; finishSave({ data: activities[0] }) })
  expect(dialog()).toBeNull()
  expect(page.text()).toContain('Activity updated successfully.')
})

test('a failed reapply remains visible in the editor, and discarding restores the saved view', async () => {
  mocks.put.mockImplementationOnce(async () => {
    activities = [{ ...original, name: 'Saved by friend', version: 2 }]
    throw new ApiError('Concurrent update', { status: 409 })
  }).mockRejectedValueOnce(new ApiError('Retry failed; try again later', { status: 503 }))
  await render(); await edit()
  await page.type(dialog().querySelector('[name="name"]'), 'Pending edit')
  await submit()
  await page.click(button('Reapply my input and resubmit', dialog()))
  expect(dialog().textContent).toContain('Retry failed; try again later')
  expect(dialog().querySelector('[name="name"]').value).toBe('Pending edit')
  await page.click(button('Discard my changes', dialog()))
  expect(dialog()).toBeNull()
  expect(page.text()).toContain('Saved by friend')
  expect(page.text()).not.toContain('Pending edit')
})

test('a remotely removed activity can be added as new using preserved input from the conflict dialog', async () => {
  mocks.put.mockImplementationOnce(async () => { activities = []; throw new ApiError('Removed', { status: 404 }) })
  await render(); await edit()
  await page.type(dialog().querySelector('[name="name"]'), 'Keep my planned visit')
  await submit()
  expect(dialog().textContent).toContain('was removed')
  await page.click(button('Use my input to add a new activity', dialog()))
  expect(dialog().querySelector('[name="name"]').value).toBe('Keep my planned visit')
  await submit()
  expect(mocks.post).toHaveBeenCalledWith('/trips/5/activities', expect.objectContaining({ name: 'Keep my planned visit' }))
  const payload = mocks.post.mock.calls.find(([path]) => path === '/trips/5/activities')[1]
  expect(payload).not.toHaveProperty('version')
  expect(dialog()).toBeNull()
})

test('duplicate activity feedback is inspectable inside the modal without discarding the proposed activity', async () => {
  mocks.post.mockImplementation(async path => {
    if (path.includes('/presence')) return { data: {} }
    throw new ApiError('This activity overlaps an existing visit', { status: 400, data: { conflictingActivityId: 9, conflictingActivityName: original.name } })
  })
  await render()
  await page.click(button('+ Add activity'))
  await page.type(dialog().querySelector('[name="name"]'), 'My additional visit')
  await submit()
  await page.click(button(`View conflicting activity: ${original.name}`, dialog()))
  const details = dialog().querySelector('[aria-label="Conflicting activity"]')
  expect(details.textContent).toContain('Melbourne Museum')
  expect(details.textContent).toContain('10:00')
  expect(document.activeElement).toBe(details)
  expect(dialog().querySelector('[name="name"]').value).toBe('My additional visit')
})

test('delete conflicts retain page-level feedback and can delete the latest saved version', async () => {
  mocks.delete.mockImplementation(async path => {
    if (path.includes('version=1')) {
      activities = [{ ...original, name: 'New saved name', version: 2 }]
      throw new ApiError('Concurrent update', { status: 409 })
    }
    if (path.includes('version=2')) activities = []
    return {}
  })
  await render()
  await page.click(page.container.querySelector('.timeline-trigger'))
  await page.click(button('Remove'))
  expect(dialog()).toBeNull()
  expect(page.container.querySelector('[aria-label="Itinerary conflict"]').textContent).toContain('New saved name')
  await page.click(button('Delete the current version'))
  expect(mocks.delete).toHaveBeenCalledWith('/trips/5/activities/9?version=2')
  expect(page.text()).toContain('Activity deleted successfully.')
})

test('activities follow scheduled times with Anytime last and no manual reorder actions', async () => {
  activities = [
    { ...original, id: 10, name: 'Anytime walk', startTime: null, sortOrder: 0 },
    { ...original, id: 11, name: 'Late lunch', startTime: '15:00:00', sortOrder: 1 },
    { ...original, id: 12, name: 'Early museum', startTime: '09:00:00', sortOrder: 2 },
  ]
  const saved = structuredClone(activities)
  await render()
  expect([...page.container.querySelectorAll('.timeline-trigger strong')].map(item => item.textContent)).toEqual(['Early museum', 'Late lunch', 'Anytime walk'])
  expect(page.text()).not.toContain('Reorder')
  expect(page.container.querySelector('[aria-label^="Move "]')).toBeNull()
  expect(mocks.put).not.toHaveBeenCalled()
  expect(activities).toEqual(saved)
})

test('changing a saved location manually clears the old coordinates and leaves existing photo data untouched', async () => {
  mocks.put.mockResolvedValue({})
  await render(); await edit()
  await page.type(dialog().querySelector('#activity-location'), 'A different museum')
  await submit()
  expect(mocks.put).toHaveBeenCalledWith('/trips/5/activities/9', expect.objectContaining({ locationName: 'A different museum', latitude: null, longitude: null, version: 1 }))
  expect(mocks.put.mock.calls[0][1]).not.toHaveProperty('photoBase64')
})

test('day and activity deep links open the correct day, expand, focus and scroll to the stop', async () => {
  activities.push({ ...original, id: 10, activityDate: '2026-11-03', name: 'Last day visit' })
  await render('/trips/5/itinerary?date=2026-11-03&activity=10')
  const target = page.container.querySelector('#itinerary-activity-10')
  expect(target).not.toBeNull()
  expect(target.querySelector('.timeline-trigger').getAttribute('aria-expanded')).toBe('true')
  expect(target.querySelector('.timeline-detail').hidden).toBe(false)
  expect(page.container.querySelector('#itinerary-activity-9')).toBeNull()
  expect(document.activeElement).toBe(target)
  expect(target.scrollIntoView).toHaveBeenCalled()
})

test('missing deep-link activities give feedback and invalid days fall back to the trip range', async () => {
  await render('/trips/5/itinerary?date=invalid&activity=404')
  expect(page.text()).toContain('This activity could not be found')
  expect(page.container.querySelector('#itinerary-activity-9')).not.toBeNull()
})

test('the existing edit-location deep link still opens a usable editor', async () => {
  await render('/trips/5/itinerary?editActivity=9')
  expect(dialog()).not.toBeNull()
  expect(dialog().querySelector('[name="name"]').value).toBe('Museum visit')
  expect(dialog().querySelector('#activity-location').value).toBe('')
})

test('background refresh keeps pending form input and its original concurrency version', async () => {
  mocks.put.mockRejectedValue(new ApiError('Save intentionally paused', { status: 503 }))
  await render(); await edit()
  await page.type(dialog().querySelector('[name="name"]'), 'My unfinished change')
  activities = [{ ...original, name: 'Friend changed the activity', version: 2 }]
  await act(async () => window.dispatchEvent(new Event('focus')))
  expect(dialog().querySelector('[name="name"]').value).toBe('My unfinished change')
  expect(page.container.querySelector('.timeline-trigger strong').textContent).toBe('Friend changed the activity')
  await submit()
  expect(mocks.put.mock.calls[0][1]).toMatchObject({ name: 'My unfinished change', version: 1 })
})
