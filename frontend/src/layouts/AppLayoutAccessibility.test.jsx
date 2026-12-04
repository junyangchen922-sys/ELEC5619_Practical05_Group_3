import { act } from 'react'
import { Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { mountComponent } from '../testing/mountComponent'
import { AppLayout } from './AppLayout'

vi.mock('../auth/useSession', () => ({ useSession: () => ({ status: 'authenticated', user: { id: 1, displayName: 'Mia' } }) }))
vi.mock('../api/httpClient', () => ({ apiClient: { get: vi.fn(async () => ({ data: { id: 5, name: 'Melbourne', owner: true } })) }, apiUrl: path => path }))
vi.mock('../covers/useAutomaticTripCover', async original => ({ ...await original(), useAutomaticTripCover: trip => ({ trip, status: 'ready' }) }))
let page
beforeEach(() => {
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {})
  vi.stubGlobal('matchMedia', () => ({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() }))
})
afterEach(async () => { await page?.unmount(); vi.restoreAllMocks(); vi.unstubAllGlobals() })
async function render() {
  page = mountComponent(<Routes><Route element={<AppLayout />}><Route path="/trips/:tripId" element={<button>Trip action</button>} /></Route></Routes>, { route: '/trips/5' })
  await page.render()
}

test('mobile navigation traps focus, makes the page inert and restores focus on Escape', async () => {
  await render()
  const trigger = page.container.querySelector('.mobile-menu')
  const sidebar = page.container.querySelector('#app-navigation')
  expect(trigger.getAttribute('aria-controls')).toBe(sidebar.id)
  expect(trigger.getAttribute('aria-expanded')).toBe('false')
  expect(sidebar.hasAttribute('inert')).toBe(true)
  trigger.focus()
  await page.click(trigger)
  expect(trigger.getAttribute('aria-expanded')).toBe('true')
  expect(sidebar.getAttribute('aria-modal')).toBe('true')
  expect(page.container.querySelector('.main-area').hasAttribute('inert')).toBe(true)
  expect(document.activeElement).toBe(page.container.querySelector('.nav-close'))
  const first = sidebar.querySelector('a')
  const last = sidebar.querySelector('.logout-link')
  last.focus()
  await act(async () => document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Tab', bubbles: true, cancelable: true })))
  expect(document.activeElement).toBe(first)
  await act(async () => document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Tab', shiftKey: true, bubbles: true, cancelable: true })))
  expect(document.activeElement).toBe(last)
  await act(async () => page.container.querySelector('.main-content button').focus())
  expect(sidebar.contains(document.activeElement)).toBe(true)
  await act(async () => document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true, cancelable: true })))
  expect(trigger.getAttribute('aria-expanded')).toBe('false')
  expect(page.container.querySelector('.main-area').hasAttribute('inert')).toBe(false)
  expect(document.activeElement).toBe(trigger)
})

test('the icon-only topbar invite has an accessible name and opens the invitation route directly', async () => {
  await render()
  const link = page.container.querySelector('.invite-link')
  expect(link.getAttribute('aria-label')).toBe('Invite a friend')
  expect(link.getAttribute('href')).toBe('/trips/5/members?invite=1')
})
