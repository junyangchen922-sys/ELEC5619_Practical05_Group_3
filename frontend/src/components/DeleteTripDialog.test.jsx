import { act } from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { DeleteTripDialog } from './DeleteTripDialog'
import { mountComponent } from '../testing/mountComponent'

const mocks = vi.hoisted(() => ({ remove: vi.fn() }))
vi.mock('../api/httpClient', () => ({ apiClient: { delete: mocks.remove } }))
let page, trip, onClose, onDeleted
beforeEach(() => {
  mocks.remove.mockReset()
  trip = { id: 5, owner: true, name: 'Melbourne getaway' }
  onClose = vi.fn()
  onDeleted = vi.fn()
  HTMLDialogElement.prototype.showModal = function () { this.open = true }
  HTMLDialogElement.prototype.close = function () { this.open = false }
})
afterEach(async () => { await page?.unmount(); page = null; vi.restoreAllMocks() })
async function render() {
  page = mountComponent(<DeleteTripDialog trip={trip} onClose={onClose} onDeleted={onDeleted} />)
  await page.render()
}
function button(text) { return [...page.container.querySelectorAll('button')].find(node => node.textContent === text) }
function dispatchSubmit() { page.container.querySelector('form').dispatchEvent(new Event('submit', { bubbles: true, cancelable: true })) }
async function submit() { await act(async () => dispatchSubmit()) }

test('deletion explains the whole-group loss and requires an exact trip name, including case and spacing', async () => {
  await render()
  expect(page.text()).toContain('for everyone in the group')
  for (const data of ['activities', 'members', 'photos', 'invitations', 'budgets', 'expenses', 'settlement records']) expect(page.text()).toContain(data)
  expect(page.text()).toContain('This cannot be undone.')
  expect(button('Delete trip permanently').disabled).toBe(true)
  for (const name of ['', 'melbourne getaway', ' Melbourne getaway ', 'Melbourne']) {
    await page.type(page.container.querySelector('input'), name)
    expect(button('Delete trip permanently').disabled).toBe(true)
    await submit()
  }
  expect(mocks.remove).not.toHaveBeenCalled()
  await page.type(page.container.querySelector('input'), trip.name)
  expect(button('Delete trip permanently').disabled).toBe(false)
})

test('a confirmed owner sends the exact name in the DELETE body and accepts a 204 without response data', async () => {
  mocks.remove.mockResolvedValue(null)
  await render()
  await page.type(page.container.querySelector('input'), trip.name)
  await submit()
  expect(mocks.remove).toHaveBeenCalledExactlyOnceWith('/trips/5', { body: { confirmationName: 'Melbourne getaway' } })
  expect(onDeleted).toHaveBeenCalledExactlyOnceWith(trip)
  expect(onClose).not.toHaveBeenCalled()
})

test('cancel closes the dialog without deleting anything', async () => {
  await render()
  await page.type(page.container.querySelector('input'), trip.name)
  await page.click(button('Cancel'))
  expect(onClose).toHaveBeenCalledTimes(1)
  expect(mocks.remove).not.toHaveBeenCalled()
})

test('a pending delete cannot be duplicated or dismissed through Cancel, the close button or Escape', async () => {
  let finish
  mocks.remove.mockReturnValue(new Promise(resolve => { finish = resolve }))
  await render()
  await page.type(page.container.querySelector('input'), trip.name)
  await act(async () => { dispatchSubmit(); dispatchSubmit() })
  expect(page.container.querySelector('form').getAttribute('aria-busy')).toBe('true')
  expect(button('Cancel').disabled).toBe(true)
  expect(button('Deleting…').disabled).toBe(true)
  expect(page.container.querySelector('[aria-label="Close dialog"]').disabled).toBe(true)
  await page.click(button('Cancel'))
  await page.click(page.container.querySelector('[aria-label="Close dialog"]'))
  const escape = new Event('cancel', { bubbles: true, cancelable: true })
  await act(async () => page.container.querySelector('dialog').dispatchEvent(escape))
  expect(escape.defaultPrevented).toBe(true)
  expect(onClose).not.toHaveBeenCalled()
  expect(mocks.remove).toHaveBeenCalledTimes(1)
  await act(async () => finish(null))
  expect(onDeleted).toHaveBeenCalledTimes(1)
})

test.each([
  [403, 'Only the trip owner can delete this trip.'],
  [404, 'This trip is no longer available.'],
  [500, 'Deletion failed. Please try again.'],
  [0, 'Deletion failed. Please try again.'],
])('a %i failure stays inside the dialog and preserves the confirmation', async (status, message) => {
  mocks.remove.mockRejectedValue(Object.assign(new Error('Deletion failed. Please try again.'), { status }))
  await render()
  await page.type(page.container.querySelector('input'), trip.name)
  await submit()
  expect(page.container.querySelector('dialog [role="alert"]').textContent).toContain(message)
  expect(page.container.querySelector('input').value).toBe(trip.name)
  expect(page.container.querySelector('form').getAttribute('aria-busy')).toBe('false')
  expect(button('Cancel').disabled).toBe(false)
  expect(onDeleted).not.toHaveBeenCalled()
  expect(onClose).not.toHaveBeenCalled()
})

test('a changed trip name requires reloading before another deletion attempt', async () => {
  mocks.remove.mockRejectedValue(Object.assign(new Error('The trip name has changed.'), { status: 409 }))
  await render()
  const originalName = trip.name
  trip.name = 'Changed elsewhere'
  await page.type(page.container.querySelector('input'), originalName)
  await submit()
  expect(mocks.remove).toHaveBeenCalledWith('/trips/5', { body: { confirmationName: originalName } })
  expect(page.container.querySelector('[role="alert"]').textContent).toContain('reload the trip')
  expect(button('Delete trip permanently').disabled).toBe(true)
  await submit()
  expect(mocks.remove).toHaveBeenCalledTimes(1)
  expect(onDeleted).not.toHaveBeenCalled()
  await page.click(button('Cancel'))
  expect(onClose).toHaveBeenCalledTimes(1)
})

test('a member never receives a deletion dialog or a destructive action', async () => {
  trip.owner = false
  await render()
  expect(page.container.querySelector('dialog')).toBeNull()
  expect(mocks.remove).not.toHaveBeenCalled()
})
