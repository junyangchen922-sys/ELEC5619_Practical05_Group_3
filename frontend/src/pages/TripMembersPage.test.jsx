import { act } from 'react'
import { Route, Routes, useLocation } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { mountComponent } from '../testing/mountComponent'
import { TripMembersPage } from './TripMembersPage'

const mocks = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), delete: vi.fn(), copy: vi.fn() }))
vi.mock('../auth/useSession', () => ({ useSession: () => ({ user: { id: 1 } }) }))
vi.mock('../api/httpClient', () => ({ apiClient: mocks, apiUrl: path => `/api${path}` }))
let page
beforeEach(() => {
  mocks.get.mockReset().mockImplementation(async path => ({ data: path.endsWith('/members') ? [{ userId: 1, displayName: 'Mia', isOwner: true }] : { id: 5, name: 'Melbourne trip', owner: true } }))
  mocks.post.mockReset().mockResolvedValue({ data: { id: 7, token: 'sample-invitation' } })
  mocks.copy.mockReset().mockResolvedValue(undefined)
  vi.stubGlobal('navigator', Object.assign(Object.create(navigator), { clipboard: { writeText: mocks.copy } }))
  HTMLDialogElement.prototype.showModal = function () { this.open = true }
  HTMLDialogElement.prototype.close = function () { this.open = false }
})
afterEach(async () => { await page?.unmount(); vi.unstubAllGlobals() })
function LocationProbe() { return <output data-location>{useLocation().search}</output> }
async function render(route = '/trips/5/members?invite=1&from=overview') {
  page = mountComponent(<><Routes><Route path="/trips/:tripId/members" element={<TripMembersPage />} /></Routes><LocationProbe /></>, { route })
  await page.render()
}

test('the topbar invitation route opens one dialog and consumes only the invitation flag', async () => {
  await render()
  expect(page.container.querySelectorAll('dialog[open]')).toHaveLength(1)
  expect(page.container.querySelector('[data-location]').textContent).toBe('?from=overview')
  await page.click(page.container.querySelector('[aria-label="Close dialog"]'))
  expect(page.container.querySelector('dialog')).toBeNull()
  await act(async () => window.dispatchEvent(new Event('focus')))
  expect(page.container.querySelector('dialog')).toBeNull()
})

test('invitation creation cannot be dismissed while saving and offers one copy action with direct join wording', async () => {
  let finish
  mocks.post.mockImplementationOnce(() => new Promise(resolve => { finish = resolve }))
  await render()
  await page.click([...page.container.querySelectorAll('dialog button')].find(button => button.textContent === 'Get invitation link'))
  expect(page.container.querySelector('[aria-label="Close dialog"]').disabled).toBe(true)
  await act(async () => page.container.querySelector('dialog').dispatchEvent(new Event('cancel', { bubbles: true, cancelable: true })))
  expect(page.container.querySelector('dialog')).not.toBeNull()
  await act(async () => finish({ data: { id: 7, token: 'sample-invitation' } }))
  expect(page.container.querySelector('[aria-label="Close dialog"]').disabled).toBe(false)
  expect(page.text()).toContain('can join after signing in')
  expect(page.text()).not.toContain('request to join')
  const copyButtons = [...page.container.querySelectorAll('dialog button')].filter(button => /Copy.*link/.test(button.textContent))
  expect(copyButtons).toHaveLength(1)
  await page.click(copyButtons[0])
  expect(mocks.copy).toHaveBeenCalledWith(new URL('/invitations/sample-invitation', window.location.origin).href)
  expect(page.text()).toContain('Invitation link copied.')
})
