import { act } from 'react'
import { Route, Routes, useLocation, useNavigate, useNavigationType } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { TripDetailPage } from './TripDetailPage'
import { TripListPage } from './TripListPage'
import { mountComponent } from '../testing/mountComponent'
import { manualTheme } from '../covers/manualTheme'
import { AppLayout } from '../layouts/AppLayout'

const mocks = vi.hoisted(() => ({ get: vi.fn(), put: vi.fn(), remove: vi.fn() }))
vi.mock('../api/httpClient', () => ({ apiClient: { get: mocks.get, put: mocks.put, delete: mocks.remove }, apiUrl: path => `/api${path}` }))
vi.mock('../api/tripCover', () => ({ uploadTripCover: vi.fn() }))
vi.mock('../auth/useSession', () => ({ useSession: () => ({ status: 'authenticated', user: { id: 1, displayName: 'Mia' } }) }))
vi.mock('../covers/useAutomaticTripCover', async importOriginal => ({ ...(await importOriginal()), useAutomaticTripCover: trip => ({ trip }) }))
vi.mock('../components/TripCover', () => ({ TripCover: () => null, CoverPicker: () => null }))
vi.mock('../components/TripDestinationPicker', () => ({ TripDestinationPicker: () => null }))
vi.mock('./TripMembersPage', () => ({ TripMembersPage: () => null }))
vi.mock('../weather/useTripWeather', () => ({ useTripWeather: () => ({ forDate: () => null }) }))
vi.mock('../weather/DayWeather', () => ({ DayWeather: () => null }))

let page, trip, activities
beforeEach(() => {
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {})
  mocks.get.mockReset()
  mocks.put.mockReset()
  mocks.remove.mockReset()
  trip = { id: 5, owner: true, name: 'Melbourne getaway', destination: 'Melbourne, Australia', startDate: '2026-11-01', endDate: '2026-11-06', groupSize: 2, memberCount: 3 }
  activities = [{ id: 9, name: 'Museum visit', activityDate: '2026-11-02', startTime: '10:00', activityType: 'attraction' }]
  mocks.get.mockImplementation(async path => ({ data: path === '/trips' ? [] : path.endsWith('/activities') ? structuredClone(activities) : { ...trip } }))
  vi.stubGlobal('ResizeObserver', class { observe() {} disconnect() {} })
  vi.stubGlobal('matchMedia', () => ({ matches: false, addEventListener: vi.fn(), removeEventListener: vi.fn() }))
  HTMLDialogElement.prototype.showModal = function () { this.open = true }
  HTMLDialogElement.prototype.close = function () { this.open = false }
})
afterEach(async () => { await page?.unmount(); page = null; vi.restoreAllMocks(); vi.unstubAllGlobals() })

async function render() {
  page = mountComponent(<><Routes><Route path="/trips/:tripId" element={<TripDetailPage />} /><Route path="/trips" element={<TripListPage />} /></Routes><LocationProbe /></>, { route: '/trips/5' })
  await page.render()
}
function button(text) { return [...page.container.querySelectorAll('button')].find(node => node.textContent === text) }
async function submit() { await act(async () => page.container.querySelector('.trip-edit-form').dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))) }
function LocationProbe() {
  const location = useLocation()
  const navigate = useNavigate()
  const action = useNavigationType()
  return <><output data-testid="location">{JSON.stringify({ pathname: location.pathname, state: location.state, action })}</output><button type="button" onClick={() => navigate(-1)}>Back in history</button></>
}

test('Overview displays actual members and shows the owner an edit entry beside the trip name', async () => {
  await render()
  expect(page.container.querySelector('a[href="/trips/5/members"]').textContent).toBe('3 travellers')
  expect(page.container.querySelector('.hero-trip-caption').textContent).toContain('Melbourne getawayEdit trip')
  await page.click(button('Edit trip'))
  expect(page.container.querySelector('dialog[aria-label="Edit trip details"]')).not.toBeNull()
  expect(page.container.querySelector('[name="name"]').value).toBe('Melbourne getaway')
})

test('members can view the trip but cannot open its name/date editor', async () => {
  trip.owner = false
  trip.memberCount = 1
  await render()
  expect(button('Edit trip')).toBeUndefined()
  expect(button('Theme')).toBeUndefined()
  expect(button('Delete trip')).toBeUndefined()
  expect(page.container.querySelector('a[href="/trips/5/members"]').textContent).toBe('1 traveller')
})

test('the owner opens a separate delete area and confirmed deletion replaces the trip route with a list notice', async () => {
    let deleted = false
    mocks.remove.mockImplementation(async () => { deleted = true; return null })
    mocks.get.mockImplementation(async path => {
      if (path === '/trips') return { data: [] }
      if (deleted) throw Object.assign(new Error('Trip not found'), { status: 404 })
      return { data: path.endsWith('/activities') ? structuredClone(activities) : { ...trip } }
    })
    page = mountComponent(<><Routes><Route element={<AppLayout />}><Route path="/trips/:tripId" element={<TripDetailPage />} /><Route path="/trips" element={<TripListPage />} /></Route></Routes><LocationProbe /></>, { route: '/trips/5' })
    await page.render()
    expect(page.container.querySelector('.trip-delete-area button').textContent).toBe('Delete trip')
    await page.click(button('Delete trip'))
    expect(page.container.querySelector('dialog[aria-label="Delete trip?"]')).not.toBeNull()
    await page.type(page.container.querySelector('[name="confirmationName"]'), trip.name)
    await act(async () => page.container.querySelector('.trip-delete-form').dispatchEvent(new Event('submit', { bubbles: true, cancelable: true })))
    expect(mocks.remove).toHaveBeenCalledExactlyOnceWith('/trips/5', { body: { confirmationName: trip.name } })
    expect(page.container.querySelector('dialog')).toBeNull()
    expect(page.container.querySelector('#my-trips-heading')).not.toBeNull()
    expect(page.container.querySelector('[role="status"]').textContent).toContain('“Melbourne getaway” was deleted for everyone.')
    expect(JSON.parse(page.container.querySelector('output').textContent)).toEqual({ pathname: '/trips', state: null, action: 'REPLACE' })
    await page.click(button('Back in history'))
    expect(page.container.querySelector('#my-trips-heading')).not.toBeNull()
    expect(page.container.querySelector('.trip-hero')).toBeNull()
})

test('saving name and dates shifts the selected day, reloads activities and publishes the saved trip', async () => {
  mocks.put.mockImplementation(async (_path, body) => {
    trip = { ...trip, name: body.name, startDate: body.startDate, endDate: body.endDate }
    activities = [{ ...activities[0], activityDate: '2026-12-02' }]
    return { data: { ...trip } }
  })
  const changed = vi.fn()
  window.addEventListener('trip-updated', changed)
  try {
    await render()
    await page.click(page.container.querySelector('[aria-label="Day 2, 2026-11-02"]'))
    await page.click(button('Edit trip'))
    await page.type(page.container.querySelector('[name="name"]'), '  Christmas with friends  ')
    await page.type(page.container.querySelector('[name="startDate"]'), '2026-12-01')
    await page.type(page.container.querySelector('[name="endDate"]'), '2026-12-06')
    expect(page.text()).toContain('Activities will move 30 days later.')
    await submit()
    expect(mocks.put).toHaveBeenCalledWith('/trips/5', {
      name: 'Christmas with friends', startDate: '2026-12-01', endDate: '2026-12-06',
      expectedName: 'Melbourne getaway', expectedStartDate: '2026-11-01', expectedEndDate: '2026-11-06',
    })
    expect(page.container.querySelector('dialog')).toBeNull()
    expect(page.container.querySelector('.hero-trip-caption').textContent).toContain('Christmas with friends')
    expect(page.container.querySelector('[aria-label="Day 2, 2026-12-02"]').getAttribute('aria-pressed')).toBe('true')
    expect(page.container.querySelector('.chapter-list').textContent).toContain('Museum visit')
    expect(changed).toHaveBeenCalledTimes(1)
    expect(changed.mock.calls[0][0].detail.tripId).toBe('5')
  } finally { window.removeEventListener('trip-updated', changed) }
})

test('a date-range conflict preserves the form and existing trip instead of silently dropping activities', async () => {
  mocks.put.mockRejectedValue(Object.assign(new Error('1 activity would fall outside the new trip dates. Extend the end date or move the activity first.'), { status: 409 }))
  await render()
  await page.click(button('Edit trip'))
  await page.type(page.container.querySelector('[name="endDate"]'), '2026-11-01')
  await submit()
  expect(page.container.querySelector('dialog [role="alert"]').textContent).toContain('1 activity would fall outside')
  expect(page.container.querySelector('[name="endDate"]').value).toBe('2026-11-01')
  expect(page.container.querySelector('.hero-meta strong').textContent).toContain('6 Nov 2026')
  expect(button('Save changes').disabled).toBe(false)
})

test('an album date conflict stays inside the editor and the owner can correct the range and retry', async () => {
  const message = 'Album photos dated 2026-11-01 fall outside the new trip dates. Keep these photo dates within the trip range. Nothing was changed.'
  mocks.put.mockRejectedValueOnce(Object.assign(new Error(message), { status: 409 }))
    .mockImplementationOnce(async (_path, body) => {
      trip = { ...trip, name: body.name, startDate: body.startDate, endDate: body.endDate }
      return { data: { ...trip } }
    })
  await render()
  await page.click(button('Edit trip'))
  await page.type(page.container.querySelector('[name="name"]'), 'Extended holiday')
  await page.type(page.container.querySelector('[name="startDate"]'), '2026-11-02')
  await page.type(page.container.querySelector('[name="endDate"]'), '2026-11-07')
  await submit()

  const dialog = page.container.querySelector('dialog[aria-label="Edit trip details"]')
  expect(dialog.open).toBe(true)
  expect(dialog.querySelector('[role="alert"]').textContent).toBe(message)
  expect(dialog.querySelector('[name="name"]').value).toBe('Extended holiday')
  expect(dialog.querySelector('[name="startDate"]').value).toBe('2026-11-02')
  expect(dialog.querySelector('[name="endDate"]').value).toBe('2026-11-07')
  expect(page.container.querySelector('.hero-trip-caption').textContent).toContain('Melbourne getaway')
  expect(page.container.querySelector('.hero-meta strong').textContent).toContain('6 Nov 2026')
  expect(button('Save changes').disabled).toBe(false)

  await page.type(dialog.querySelector('[name="startDate"]'), '2026-11-01')
  await submit()
  expect(mocks.put).toHaveBeenCalledTimes(2)
  expect(mocks.put.mock.calls[1][1]).toMatchObject({
    name: 'Extended holiday', startDate: '2026-11-01', endDate: '2026-11-07',
    expectedName: 'Melbourne getaway', expectedStartDate: '2026-11-01', expectedEndDate: '2026-11-06',
  })
  expect(page.container.querySelector('dialog')).toBeNull()
  expect(page.container.querySelector('.hero-trip-caption').textContent).toContain('Extended holiday')
  expect(page.container.querySelector('.hero-meta strong').textContent).toContain('7 Nov 2026')
})

test('an owner can reschedule after the planned start without a calendar-based lock', async () => {
  trip = { ...trip, startDate: '2000-11-01', endDate: '2000-11-06' }
  activities = []
  mocks.put.mockImplementation(async (_path, body) => {
    trip = { ...trip, startDate: body.startDate, endDate: body.endDate }
    return { data: { ...trip } }
  })
  await render()
  await page.click(button('Edit trip'))
  const start = page.container.querySelector('[name="startDate"]')
  await page.type(start, '2000-11-02')
  await page.type(page.container.querySelector('[name="endDate"]'), '2000-11-07')
  expect(start.checkValidity()).toBe(true)
  expect(page.container.querySelector('.trip-edit-form').checkValidity()).toBe(true)
  await submit()
  expect(mocks.put).toHaveBeenCalledExactlyOnceWith('/trips/5', {
    name: 'Melbourne getaway', startDate: '2000-11-02', endDate: '2000-11-07',
    expectedName: 'Melbourne getaway', expectedStartDate: '2000-11-01', expectedEndDate: '2000-11-06',
  })
  expect(page.container.querySelector('dialog')).toBeNull()
})

test('refreshing another browser\'s changes updates member count without replacing the open edit snapshot', async () => {
  mocks.put.mockRejectedValue(Object.assign(new Error('Trip details have changed. Reopen the editor and try again.'), { status: 409 }))
  await render()
  await page.click(button('Edit trip'))
  await page.type(page.container.querySelector('[name="name"]'), 'My pending edit')
  trip = { ...trip, name: 'Changed elsewhere', memberCount: 4 }
  await act(async () => window.dispatchEvent(new Event('focus')))
  expect(page.container.querySelector('a[href="/trips/5/members"]').textContent).toBe('4 travellers')
  expect(page.container.querySelector('[name="name"]').value).toBe('My pending edit')
  await submit()
  expect(mocks.put.mock.calls[0][1].expectedName).toBe('Melbourne getaway')
  expect(page.container.querySelector('dialog [role="alert"]').textContent).toContain('Reopen the editor')
})

test('an empty name is rejected before making a write and cancel leaves trip data unchanged', async () => {
  await render()
  await page.click(button('Edit trip'))
  await page.type(page.container.querySelector('[name="name"]'), '   ')
  await submit()
  expect(mocks.put).not.toHaveBeenCalled()
  expect(page.container.querySelector('dialog [role="alert"]').textContent).toContain('between 1 and 150')
  await page.click(button('Cancel'))
  expect(page.container.querySelector('dialog')).toBeNull()
  expect(page.container.querySelector('.hero-trip-caption').textContent).toContain('Melbourne getaway')
})


test('the owner opens Theme from the hero and saves a manual palette without changing trip details', async () => {
  trip.hasCoverImage = true
  trip.coverRevision = 'v2-current'
  trip.coverTheme = manualTheme('#304b43')
  mocks.put.mockImplementation(async (_path, body) => {
    trip = { ...trip, coverThemeMode: 'manual', coverRevision: 'm2-saved', coverTheme: manualTheme(body.background) }
    return { data: { ...trip } }
  })
  await render()
  await page.click(button('Theme'))
  expect(page.container.querySelector('dialog[aria-label="Choose your trip colours"]')).not.toBeNull()
  await page.click(button('Warm taupe'))
  await act(async () => page.container.querySelector('.trip-theme-form').dispatchEvent(new Event('submit', { bubbles: true, cancelable: true })))
  expect(mocks.put).toHaveBeenCalledWith('/trips/5/theme', { mode: 'manual', background: '#51443c', expectedCoverRevision: 'v2-current' })
  expect(page.container.querySelector('dialog')).toBeNull()
  expect(page.text()).toContain('Trip colours saved.')
  expect(page.container.querySelector('.hero-trip-caption').textContent).toContain('Melbourne getaway')
  expect(page.container.querySelector('.hero-meta strong').textContent).toContain('6 Nov 2026')
})
