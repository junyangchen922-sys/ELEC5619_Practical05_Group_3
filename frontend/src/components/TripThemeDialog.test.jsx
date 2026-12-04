import { act } from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { TripThemeDialog, TRIP_THEME_PREVIEW } from './TripThemeDialog'
import { manualTheme } from '../covers/manualTheme'
import { mountComponent } from '../testing/mountComponent'

const mocks = vi.hoisted(() => ({ put: vi.fn() }))
vi.mock('../api/httpClient', () => ({ apiClient: { put: mocks.put } }))
let page, events, trip, onClose, onSaved, receive
beforeEach(() => {
  mocks.put.mockReset()
  events = []
  receive = event => events.push(event.detail)
  window.addEventListener(TRIP_THEME_PREVIEW, receive)
  trip = { id: 5, owner: true, name: 'Melbourne getaway', hasCoverImage: true, coverThemeMode: 'automatic', coverRevision: 'v2-current', coverTheme: manualTheme('#304b43') }
  onClose = vi.fn()
  onSaved = vi.fn()
  HTMLDialogElement.prototype.showModal = function () { this.open = true }
  HTMLDialogElement.prototype.close = function () { this.open = false }
})
afterEach(async () => {
  await page?.unmount()
  page = null
  window.removeEventListener(TRIP_THEME_PREVIEW, receive)
  vi.restoreAllMocks()
})
async function render() {
  page = mountComponent(<TripThemeDialog trip={trip} onClose={onClose} onSaved={onSaved} />)
  await page.render()
}
function button(text) { return [...page.container.querySelectorAll('button')].find(node => node.textContent === text) }
async function submit() { await act(async () => page.container.querySelector('form').dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))) }

test('choosing a swatch previews it without saving; cancel clears the page preview', async () => {
  await render()
  expect(page.container.querySelectorAll('.trip-theme-swatch')).toHaveLength(8)
  await page.click(button('Plum'))
  expect(events.at(-1)).toEqual({ tripId: 5, theme: manualTheme('#57445c') })
  expect(page.container.querySelector('.trip-theme-sample').style.getPropertyValue('--bg')).toBe('#57445c')
  expect(mocks.put).not.toHaveBeenCalled()
  await page.click(button('Cancel'))
  expect(onClose).toHaveBeenCalledTimes(1)
  expect(events.at(-1)).toEqual({ tripId: 5, theme: null })
})

test('saving a custom colour sends the revision guard and hands the saved theme to the page', async () => {
  const saved = { ...trip, coverThemeMode: 'manual', coverRevision: 'm2-new', coverTheme: manualTheme('#51443c') }
  mocks.put.mockResolvedValue({ data: saved })
  await render()
  await page.type(page.container.querySelector('#trip-theme-hex'), '#51443C')
  await submit()
  expect(mocks.put).toHaveBeenCalledWith('/trips/5/theme', { mode: 'manual', background: '#51443c', expectedCoverRevision: 'v2-current' })
  expect(onSaved).toHaveBeenCalledWith(saved)
  expect(events.at(-1)).toEqual({ tripId: 5, theme: null, savedTrip: saved })
})

test('light or invalid colours show a useful error and cannot be saved', async () => {
  await render()
  await page.type(page.container.querySelector('#trip-theme-hex'), '#FFFFFF')
  expect(page.container.querySelector('[role="alert"]').textContent).toContain('darker background')
  expect(button('Save theme').disabled).toBe(true)
  expect(events.at(-1).theme).toBeNull()
  await submit()
  expect(mocks.put).not.toHaveBeenCalled()
  await page.type(page.container.querySelector('#trip-theme-hex'), '#foo')
  expect(page.container.querySelector('[role="alert"]').textContent).toContain('six-digit')
})

test('a stale revision error preserves the chosen colour for review and retry', async () => {
  mocks.put.mockRejectedValue(Object.assign(new Error('The trip theme has changed. Reopen the colour picker and try again.'), { status: 409 }))
  await render()
  await page.click(button('Warm taupe'))
  await submit()
  expect(onSaved).not.toHaveBeenCalled()
  expect(page.container.querySelector('#trip-theme-hex').value).toBe('#51443c')
  expect(page.container.querySelector('[role="alert"]').textContent).toContain('Reopen the colour picker')
  expect(button('Save theme').disabled).toBe(false)
})

test('automatic reset is explicit and recalculates only after Save theme', async () => {
  trip.coverThemeMode = 'manual'
  trip.coverRevision = 'm2-current'
  mocks.put.mockResolvedValue({ data: { ...trip, coverThemeMode: 'automatic', coverRevision: 'v2-reset' } })
  await render()
  await page.click(button('Use colours from the cover'))
  expect(page.text()).toContain('Cover colours will be recalculated when you save.')
  expect(mocks.put).not.toHaveBeenCalled()
  await submit()
  expect(mocks.put).toHaveBeenCalledWith('/trips/5/theme', { mode: 'automatic', expectedCoverRevision: 'm2-current' })
})

test('unmount clears a pending preview and a non-owner has no theme editor', async () => {
  await render()
  await page.click(button('Clay'))
  await page.unmount()
  page = null
  expect(events.at(-1)).toEqual({ tripId: 5, theme: null })
  trip.owner = false
  await render()
  expect(page.container.querySelector('dialog')).toBeNull()
  expect(mocks.put).not.toHaveBeenCalled()
})
