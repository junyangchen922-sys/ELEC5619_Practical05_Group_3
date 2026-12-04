import { act } from 'react'
import { Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { mountComponent, stubCanvas } from '../testing/mountComponent'

const VIEWER = 1
const BOB = 2

vi.mock('../auth/useSession', () => ({
  useSession: () => ({ status: 'authenticated', user: { id: VIEWER } }),
}))

// BudgetOverview fetches on its own, through the raw client rather than the
// expenses API, so the overview section needs it served too.
vi.mock('../api/httpClient', () => ({
  apiClient: {
    get: vi.fn(async (path) => path.endsWith('/budget')
      ? ({ data: {
          groupBudget: '500.00', totalSpent: '40.00', remainingBudget: '460.00',
          categories: [{ category: 'Transport', spent: '40.00', overAllocation: false }],
          members: [{ userId: 1, displayName: 'Alice', totalPaid: '40.00', share: '20.00', personalBudget: '100.00', remaining: '80.00' }],
        } })
      : ({ data: [] })),
  },
}))

vi.mock('../api/expensesApi', () => ({
  getTrip: vi.fn(async () => ({ data: { id: 7, name: 'Kyoto' } })),
  getMembers: vi.fn(async () => ({ data: [
    { userId: VIEWER, displayName: 'Alice' },
    { userId: BOB, displayName: 'Bob' },
  ] })),
  getExpenses: vi.fn(async () => ({ data: [
    { id: 1, description: 'Airport taxi', category: 'Transport', payerId: VIEWER, amount: '40.00', createdAt: '2026-10-02T09:00:00', activityId: null, shares: [{ userId: VIEWER }, { userId: BOB }] },
  ] })),
  getBalances: vi.fn(async () => ({ data: [
    { userId: VIEWER, totalPaid: '40.00', totalShare: '20.00', netBalance: '20.00', outstandingBalance: '20.00' },
    { userId: BOB, totalPaid: '0.00', totalShare: '20.00', netBalance: '-20.00', outstandingBalance: '-20.00' },
  ] })),
  getActivities: vi.fn(async () => ({ data: [] })),
  recordExpense: vi.fn(),
}))

const { ExpensesPage } = await import('./ExpensesPage')
const { getExpenses, getBalances, recordExpense } = await import('../api/expensesApi')
const defaultExpenses = getExpenses.getMockImplementation()
const defaultBalances = getBalances.getMockImplementation()

let page

beforeEach(() => { stubCanvas(); getExpenses.mockImplementation(defaultExpenses); getBalances.mockImplementation(defaultBalances); recordExpense.mockReset() })
afterEach(async () => { await page?.unmount(); vi.clearAllMocks() })

async function openAt(hash) {
  page = mountComponent(<Routes><Route path="/trips/:tripId/expenses" element={<ExpensesPage />} /></Routes>, { route: `/trips/7/expenses${hash}` })
  await page.render()
}

/**
 * The workspace is one route with four sections behind the fragment, so the
 * fragment is the only thing deciding what a member sees. These pin each
 * branch of that decision, including the one taken when it says nothing.
 */
test('the expense history is what a bare /expenses opens on', async () => {
  await openAt('')

  expect(page.text()).toContain('Airport taxi')
  expect(page.text()).not.toContain('Group balances')
})

test('a fragment nobody recognises falls back to the history, not a blank page', async () => {
  await openAt('#nonsense')

  expect(page.text()).toContain('Airport taxi')
})

test('#balances opens the group balances', async () => {
  await openAt('#balances')

  expect(page.text()).toContain('Group balances')
  expect(page.text()).toContain('Owes $20.00')
})

test('#add opens the form and stands down the section tabs', async () => {
  await openAt('#add')

  expect(page.text()).toContain('Add expense')
  // The tabs belong to the workspace, not to the form, which is a page of
  // its own with its own way back.
  expect(page.container.querySelector('nav[aria-label="Budget sections"]')).toBe(null)
  expect(page.text()).toContain('Back to Budget')
})

test('the tabs are present on every section that is part of the workspace', async () => {
  for (const hash of ['#overview', '#expenses', '#balances']) {
    await openAt(hash)
    expect(page.container.querySelector('nav[aria-label="Budget sections"]')).not.toBe(null)
    await page.unmount()
    page = null
  }
})

async function select(name, value) {
  await act(async () => {
    const input = page.container.querySelector(`select[name="${name}"]`)
    input.value = value
    input.dispatchEvent(new Event('change', { bubbles: true }))
  })
}

async function completeExpense() {
  await page.type(page.container.querySelector('input[name="description"]'), 'Shared lunch')
  await page.type(page.container.querySelector('input[name="amount"]'), '24.00')
  await select('category', 'Food & Dining')
  await select('payerId', '1')
  await page.click(page.container.querySelector('input[type="checkbox"]'))
}

test('a saved expense stays confirmed after a read failure and Retry refresh never repeats the POST', async () => {
  await openAt('#add')
  await completeExpense()
  recordExpense.mockResolvedValue({ data: { id: 2, budgetExceeded: false } })
  getExpenses.mockRejectedValue(new Error('Read failed'))
  await page.click(page.container.querySelector('button[type="submit"]'))
  expect(page.text()).toContain('Expense recorded.')
  expect(page.text()).toContain('Your expense was saved')
  expect(page.container.querySelector('input[name="description"]').value).toBe('')
  expect(recordExpense).toHaveBeenCalledTimes(1)
  getExpenses.mockImplementation(defaultExpenses)
  await page.click([...page.container.querySelectorAll('button')].find(button => button.textContent === 'Retry refresh'))
  expect(recordExpense).toHaveBeenCalledTimes(1)
  expect(page.text()).toContain('Expense recorded.')
  expect(page.text()).not.toContain('could not be loaded')
})

test('focus refresh updates expenses without replacing an unfinished form', async () => {
  await openAt('#add')
  await completeExpense()
  const calls = getExpenses.mock.calls.length
  getExpenses.mockResolvedValue({ data: [{ id: 9, description: 'New train tickets', category: 'Transport', payerId: 1, amount: '55.00', shares: [], createdAt: '2026-10-03' }] })
  await act(async () => window.dispatchEvent(new Event('focus')))
  expect(getExpenses.mock.calls.length).toBeGreaterThan(calls)
  expect(page.container.querySelector('input[name="description"]').value).toBe('Shared lunch')
  expect(page.container.querySelector('input[name="amount"]').value).toBe('24.00')
  expect(page.container.querySelector('input[type="checkbox"]').checked).toBe(true)
  await page.click([...page.container.querySelectorAll('a')].find(link => link.textContent === 'Back to Budget'))
  expect(page.text()).toContain('New train tickets')
})

test('balances refresh when the page becomes visible', async () => {
  await openAt('#balances')
  getBalances.mockResolvedValue({ data: [{ userId: 1, totalPaid: '40.00', totalShare: '20.00', netBalance: '20.00', outstandingBalance: '0.00' }] })
  await act(async () => document.dispatchEvent(new Event('visibilitychange')))
  expect(page.container.querySelector('.balance-settled').textContent).toBe('Settled up')
  expect(page.text()).not.toContain('Is owed $20.00')
})

test('a refresh started before saving cannot replace the confirmed expense list', async () => {
  await openAt('#add')
  await completeExpense()
  let finishOldRead
  getExpenses.mockImplementationOnce(() => new Promise(resolve => { finishOldRead = resolve }))
  await act(async () => window.dispatchEvent(new Event('focus')))
  getExpenses.mockResolvedValue({ data: [{ id: 2, description: 'Shared lunch', category: 'Food & Dining', payerId: 1, amount: '24.00', shares: [], createdAt: '2026-10-30' }] })
  recordExpense.mockResolvedValue({ data: { id: 2 } })
  await page.click(page.container.querySelector('button[type="submit"]'))
  await act(async () => finishOldRead({ data: [{ id: 8, description: 'Stale train tickets', category: 'Transport', payerId: 1, amount: '55.00', shares: [], createdAt: '2026-10-01' }] }))
  await page.click([...page.container.querySelectorAll('a')].find(link => link.textContent === 'Back to Budget'))
  expect(page.text()).toContain('Shared lunch')
  expect(page.text()).not.toContain('Stale train tickets')
  expect(recordExpense).toHaveBeenCalledTimes(1)
})
