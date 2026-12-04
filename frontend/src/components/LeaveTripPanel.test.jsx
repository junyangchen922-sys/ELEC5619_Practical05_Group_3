import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { mountComponent } from '../testing/mountComponent'

/**
 * The panel had no tests, and a leftover call to a piece of state that had
 * been deleted meant the very first click threw. Every assertion here goes
 * through the real buttons for that reason, and each one also asserts that
 * nothing was thrown: the throw happened after the state update that the
 * visible outcome depends on, so the DOM alone looks correct either way.
 */
const navigate = vi.fn()
vi.mock('react-router-dom', async () => ({
  ...await vi.importActual('react-router-dom'),
  useNavigate: () => navigate,
}))
vi.mock('../api/httpClient', () => ({ apiClient: { get: vi.fn(), delete: vi.fn() } }))

const { apiClient } = await import('../api/httpClient')
const { LeaveTripPanel } = await import('./LeaveTripPanel')

let page
let thrown
const record = event => thrown.push(event.error ?? event.reason)

beforeEach(() => {
  thrown = []
  window.addEventListener('error', record)
  apiClient.get.mockReset(); apiClient.delete.mockReset(); navigate.mockReset()
})
afterEach(async () => {
  window.removeEventListener('error', record)
  await page?.unmount()
})

const button = label => [...page.container.querySelectorAll('button')].find(item => item.textContent === label)

async function show() {
  page = mountComponent(<LeaveTripPanel tripId={5} />)
  await page.render()
}

test('a settled member is taken through the confirmation and out of the trip', async () => {
  apiClient.get.mockResolvedValue({ data: { outstandingBalance: '0.00' } })
  apiClient.delete.mockResolvedValue({ data: null })
  await show()

  await page.click(button('Leave trip'))
  expect(page.text()).toContain('Are you sure you want to leave?')
  expect(page.text()).toContain('You have no outstanding net balance.')
  expect(button('Confirm leave').disabled).toBe(false)

  await page.click(button('Confirm leave'))
  expect(apiClient.delete).toHaveBeenCalledWith('/trips/5/membership')
  expect(navigate).toHaveBeenCalledWith('/trips', expect.objectContaining({ replace: true }))
  expect(thrown).toEqual([])
})

test('an outstanding balance stops the departure at the confirmation step', async () => {
  apiClient.get.mockResolvedValue({ data: { outstandingBalance: '-30.00' } })
  await show()

  await page.click(button('Leave trip'))
  expect(page.text()).toContain('Settle up before you leave')
  expect(page.text()).toContain('$30.00')
  expect(button('Confirm leave').disabled).toBe(true)

  await page.click(button('Confirm leave'))
  expect(apiClient.delete).not.toHaveBeenCalled()
  expect(thrown).toEqual([])
})

test('a failed preview says so and leaves the member where they were', async () => {
  apiClient.get.mockRejectedValue(new Error('Network unavailable'))
  await show()

  await page.click(button('Leave trip'))
  expect(page.container.querySelector('[role="alert"]').textContent).toContain('Network unavailable')
  // Still the starting state: no confirmation was reached.
  expect(button('Leave trip')).toBeTruthy()
  expect(apiClient.delete).not.toHaveBeenCalled()
  expect(thrown).toEqual([])
})

test('a 409 from the server reports it and does not pretend the member left', async () => {
  // The preview said zero, but an expense landed in between and the server
  // recomputed. The client cannot know this before it asks.
  apiClient.get.mockResolvedValue({ data: { outstandingBalance: '0.00' } })
  apiClient.delete.mockRejectedValue({ status: 409, message: 'You still owe 30.00. Settle up before ending their membership.' })
  await show()

  await page.click(button('Leave trip'))
  await page.click(button('Confirm leave'))

  expect(page.container.querySelector('[role="alert"]').textContent).toContain('You still owe 30.00')
  expect(navigate).not.toHaveBeenCalled()
  expect(button('Leave trip')).toBeTruthy()
  expect(thrown).toEqual([])
})
