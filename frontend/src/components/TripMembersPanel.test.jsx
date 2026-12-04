import { act } from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { mountComponent } from '../testing/mountComponent'
import { TRIP_UPDATED } from '../trips/tripRefresh'

vi.mock('../auth/useSession', () => ({ useSession: () => ({ user: { id: 1 } }) }))
vi.mock('../api/httpClient', () => ({ apiClient: { get: vi.fn(), delete: vi.fn() }, apiUrl: path => `/api${path}` }))
const { apiClient } = await import('../api/httpClient')
const { TripMembersPanel } = await import('./TripMembersPanel')

const members = [
  { userId: 1, displayName: 'Mia', isOwner: true },
  { userId: 2, displayName: 'Bob', isOwner: false },
  { userId: 3, displayName: 'Alice', isOwner: false },
]
let page
beforeEach(() => {
  apiClient.get.mockReset(); apiClient.delete.mockReset()
  HTMLDialogElement.prototype.showModal = function () { this.open = true }
  HTMLDialogElement.prototype.close = function () { this.open = false }
  vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible')
})
afterEach(async () => { await page?.unmount(); vi.restoreAllMocks() })

test('remote joins appear on focus and successful removal updates membership counts elsewhere', async () => {
  let serverMembers = [...members]
  apiClient.get.mockImplementation(async path => ({ data: path.endsWith('/removal-preview') ? { outstandingBalance: 0 } : serverMembers }))
  apiClient.delete.mockImplementation(async () => { serverMembers = serverMembers.filter(member => member.userId !== 2); return { data: null } })
  const onCountChange = vi.fn()
  page = mountComponent(<TripMembersPanel tripId={5} owner onCountChange={onCountChange} />)
  await page.render()
  expect(page.text()).toContain('3 travellers')
  serverMembers = [...members, { userId: 4, displayName: 'Carol', isOwner: false }]
  await act(async () => window.dispatchEvent(new Event('focus')))
  expect(page.text()).toContain('4 travellers')
  expect(onCountChange).toHaveBeenLastCalledWith(4)
  const updates = []
  const receive = event => updates.push(event.detail)
  window.addEventListener(TRIP_UPDATED, receive)
  try {
    await page.click(page.container.querySelector('[aria-label="Remove Bob"]'))
    await page.click(page.container.querySelector('.member-remove-confirm'))
    expect(page.text()).toContain('3 travellers')
    expect(page.container.querySelector('[aria-label="Remove Bob"]')).toBeNull()
    expect(updates).toEqual([{ tripId: 5 }])
    expect(onCountChange).toHaveBeenLastCalledWith(3)
  } finally { window.removeEventListener(TRIP_UPDATED, receive) }
})

test('a failed initial membership load does not claim the trip has zero members', async () => {
  apiClient.get.mockRejectedValue(new Error('Unable to load members.'))
  page = mountComponent(<TripMembersPanel tripId={5} owner />)
  await page.render()
  expect(page.text()).toContain('Unable to load members.')
  expect(page.text()).not.toContain('0 travellers')
})

test('an outstanding balance blocks removal outright, with nothing to click past it', async () => {
  apiClient.get.mockImplementation(async path => ({ data: path.endsWith('/removal-preview') ? { outstandingBalance: -30 } : members }))
  page = mountComponent(<TripMembersPanel tripId={5} owner />)
  await page.render()
  await page.click(page.container.querySelector('[aria-label="Remove Bob"]'))

  expect(page.text()).toContain('$30.00')
  expect(page.container.querySelector('.member-remove-confirm').disabled).toBe(true)
  // There is no acknowledgement to tick any more. The balance is the gate,
  // so the dialog says what to do about it rather than offering a way round.
  expect(page.container.querySelector('.removal-acknowledgement')).toBeNull()
  expect(page.text()).toContain('Settle this balance in Settle up')

  await page.click(page.container.querySelector('.member-remove-confirm'))
  expect(apiClient.delete).not.toHaveBeenCalled()
})

test('closing the removal dialog throws nothing', async () => {
  // The close handler used to reset a second piece of state that no longer
  // exists. The dialog still shut, because the surviving call ran first and
  // the throw came after — so asserting on the DOM proves nothing here. What
  // has to be asserted is that closing raised no error at all.
  const thrown = []
  const record = event => thrown.push(event.error ?? event.reason)
  window.addEventListener('error', record)
  try {
    apiClient.get.mockImplementation(async path => ({ data: path.endsWith('/removal-preview') ? { outstandingBalance: -30 } : members }))
    page = mountComponent(<TripMembersPanel tripId={5} owner />)
    await page.render()

    await page.click(page.container.querySelector('[aria-label="Remove Bob"]'))
    await page.click(page.container.querySelector('[aria-label="Close dialog"]'))
    expect(page.container.querySelector('dialog')).toBeNull()

    // Cancel is the other way out of the same dialog.
    await page.click(page.container.querySelector('[aria-label="Remove Bob"]'))
    await page.click([...page.container.querySelectorAll('dialog button')].find(button => button.textContent === 'Cancel'))
    expect(page.container.querySelector('dialog')).toBeNull()

    expect(thrown.map(error => String(error))).toEqual([])
    expect(apiClient.delete).not.toHaveBeenCalled()
  } finally { window.removeEventListener('error', record) }
})

test('removal cannot be closed while it is saving', async () => {
  apiClient.get.mockImplementation(async path => ({ data: path.endsWith('/removal-preview') ? { outstandingBalance: 0 } : members }))
  let finishRemoval
  apiClient.delete.mockImplementation(() => new Promise(resolve => { finishRemoval = resolve }))
  page = mountComponent(<TripMembersPanel tripId={5} owner />)
  await page.render()
  await page.click(page.container.querySelector('[aria-label="Remove Bob"]'))
  await page.click(page.container.querySelector('.member-remove-confirm'))
  expect(apiClient.delete).toHaveBeenCalledWith('/trips/5/members/2')
  expect(page.container.querySelector('[aria-label="Close dialog"]').disabled).toBe(true)
  await act(async () => page.container.querySelector('dialog').dispatchEvent(new Event('cancel', { bubbles: true, cancelable: true })))
  expect(page.container.querySelector('dialog')).not.toBeNull()
  await act(async () => finishRemoval({ data: null }))
  expect(page.container.querySelector('dialog')).toBeNull()
})

test('a forbidden membership refresh clears stale member identities', async () => {
  apiClient.get.mockResolvedValue({ data: members })
  page = mountComponent(<TripMembersPanel tripId={5} owner />)
  await page.render()
  apiClient.get.mockRejectedValueOnce({ status: 403, message: 'Trip access removed.' })
  await act(async () => window.dispatchEvent(new Event('focus')))
  expect(page.text()).toContain('Trip access removed.')
  expect(page.text()).not.toContain('Bob')
  expect(page.text()).not.toContain('3 travellers')
})

test('a forbidden removal mutation keeps membership visible and shows the save error', async () => {
  apiClient.get.mockImplementation(async path => ({ data: path.endsWith('/removal-preview') ? { outstandingBalance: 0 } : members }))
  apiClient.delete.mockRejectedValue({ status: 403, message: 'Secure request expired. Please try again.' })
  page = mountComponent(<TripMembersPanel tripId={5} owner />)
  await page.render()
  await page.click(page.container.querySelector('[aria-label="Remove Bob"]'))
  await page.click(page.container.querySelector('.member-remove-confirm'))
  expect(page.container.querySelector('dialog [role="alert"]').textContent).toContain('Secure request expired')
  expect(page.text()).toContain('3 travellers')
  expect(page.container.querySelector('[aria-label="Remove Bob"]')).not.toBeNull()
})

test('an older in-flight membership response cannot restore a just-removed member', async () => {
  apiClient.get.mockResolvedValue({ data: members })
  apiClient.delete.mockResolvedValue({ data: null })
  page = mountComponent(<TripMembersPanel tripId={5} owner />)
  await page.render()
  let finishOld, finishNew
  let membershipRequests = 0
  apiClient.get.mockImplementation(path => {
    if (path.endsWith('/removal-preview')) return Promise.resolve({ data: { outstandingBalance: 0 } })
    membershipRequests++
    return new Promise(resolve => { if (membershipRequests === 1) finishOld = resolve; else finishNew = resolve })
  })
  await act(async () => window.dispatchEvent(new Event('focus')))
  await page.click(page.container.querySelector('[aria-label="Remove Bob"]'))
  await page.click(page.container.querySelector('.member-remove-confirm'))
  expect(page.text()).toContain('2 travellers')
  await act(async () => finishOld({ data: members }))
  expect(page.text()).toContain('2 travellers')
  expect(page.container.querySelector('[aria-label="Remove Bob"]')).toBeNull()
  await act(async () => finishNew({ data: members.filter(member => member.userId !== 2) }))
  expect(page.text()).toContain('2 travellers')
})
