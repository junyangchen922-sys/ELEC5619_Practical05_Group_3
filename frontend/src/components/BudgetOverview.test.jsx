import { act } from 'react'
import { notifyTripUpdated } from '../trips/tripRefresh'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { mountComponent, stubCanvas } from '../testing/mountComponent'

const VIEWER = 1

vi.mock('../auth/useSession', () => ({
  useSession: () => ({ status: 'authenticated', user: { id: VIEWER } }),
}))

vi.mock('../api/httpClient', () => ({ apiClient: { get: vi.fn(), put: vi.fn() } }))

const { apiClient } = await import('../api/httpClient')
const { BudgetOverview } = await import('./BudgetOverview')

function budget(overrides = {}) {
  return {
    groupBudget: '500.00',
    totalSpent: '200.00',
    remainingBudget: '300.00',
    categories: [{ category: 'Food & Dining', spent: '200.00', overAllocation: false }],
    members: [
      { userId: VIEWER, displayName: 'Alice', totalPaid: '0.00', share: '30.00', personalBudget: '100.00', remaining: '70.00' },
    ],
    ...overrides,
  }
}

function serve(budgetBody, balancesBody) {
  apiClient.get.mockImplementation((path) =>
    path.endsWith('/budget')
      ? Promise.resolve({ data: budgetBody })
      : Promise.resolve({ data: balancesBody }),
  )
}

let page

beforeEach(() => { stubCanvas() })
afterEach(async () => { await page?.unmount(); vi.clearAllMocks() })

async function show() {
  page = mountComponent(<BudgetOverview tripId="7" />)
  await page.render()
}

test('a member who has repaid their share is settled, not still owing', async () => {
  // The ledger says Alice paid nothing against a $30 share. She has since
  // repaid it, so there is nothing outstanding and nothing to chase.
  serve(budget(), [{ userId: VIEWER, totalPaid: '0.00', totalShare: '30.00', netBalance: '-30.00', outstandingBalance: '0.00' }])
  await show()

  expect(page.text()).toContain('Settled')
  expect(page.text()).not.toContain('You owe')
})

test('what is still owed is the figure shown, not what the expenses came to', async () => {
  serve(budget(), [{ userId: VIEWER, totalPaid: '0.00', totalShare: '50.00', netBalance: '-50.00', outstandingBalance: '-20.00' }])
  await show()

  expect(page.text()).toContain('You owe')
  expect(page.text()).toContain('You owe $20.00')
})

test('an unknown balance says so instead of reading as settled', async () => {
  // No row for this member: the balance is unknown, which is a different
  // thing from zero. Rendering it as "Settled" would be inventing an answer.
  serve(budget(), [])
  await show()

  expect(page.text()).toContain('Outstanding balance unavailable')
  expect(page.text()).not.toContain('Settled')
})

test('a trip with no group budget shows no progress against one', async () => {
  serve(budget({ groupBudget: null, remainingBudget: null }), [])
  await show()

  expect(page.text()).toContain('No group budget set')
  expect(page.container.querySelector('[role="progressbar"]')).toBe(null)
})

test('spending past the group budget fills the bar rather than overflowing it', async () => {
  serve(budget({ groupBudget: '100.00', totalSpent: '250.00', remainingBudget: '-150.00' }), [])
  await show()

  const bar = page.container.querySelector('[role="progressbar"]')

  expect(Number(bar.getAttribute('aria-valuenow'))).toBe(100)
  expect(page.text()).toContain('Over budget by $150.00')
})

test('overview amounts use the same dollar format for budgets, negative remaining and categories', async () => {
  serve(budget({
    groupBudget: '1400.00',
    totalSpent: '1550.00',
    remainingBudget: '-150.00',
    members: [{ userId: VIEWER, personalBudget: null, share: '1550.00', remaining: null }],
    categories: [{ category: 'Transport', allocatedAmount: '1400.00', spent: '1550.00', overAllocation: true }],
  }), [])
  await show()

  const heading = [...page.container.querySelectorAll('h2')].find(item => item.textContent.includes('AUD'))
  expect(heading.textContent).toContain('$1,400.00')
  expect(page.text()).toContain('$1,550.00 spent')
  expect(page.text()).toContain('Over budget by $150.00')
  expect(page.text()).toContain('of $1,400.00 planned')
  const personalBudget = [...page.container.querySelectorAll('dt')].find(item => item.textContent === 'Your personal budget')
  // The cell also carries the Edit control, so this is about the amount's
  // wording rather than the whole cell.
  expect(personalBudget.nextElementSibling.textContent).toContain('Not set')
})

function edit() { return [...page.container.querySelectorAll('button')].find((b) => b.textContent === 'Edit') }
function save() { return [...page.container.querySelectorAll('button')].find((b) => b.textContent === 'Save') }

test('editing your own budget redraws what is left of it', async () => {
  serve(budget(), [{ userId: VIEWER, totalPaid: '0.00', totalShare: '30.00', netBalance: '-30.00', outstandingBalance: '0.00' }])
  await show()
  expect(page.text()).toContain('$100.00')

  // The server answers with the whole summary, so the page takes its new
  // state from the response rather than recomputing "remaining" itself.
  apiClient.put.mockResolvedValue({ data: budget({
    members: [{ userId: VIEWER, displayName: 'Alice', totalPaid: '0.00', share: '30.00', personalBudget: '250.00', remaining: '220.00' }],
  }) })

  await page.click(edit())
  await page.type(page.container.querySelector('#personal-budget-input'), '250')
  await page.click(save())

  expect(apiClient.put).toHaveBeenCalledWith('/trips/7/budget/personal', { personalBudget: 250 })
  expect(page.text()).toContain('$220.00')
  expect(edit()).toBeTruthy()
})

test('a budget the server would reject is not sent at all', async () => {
  serve(budget(), [])
  await show()

  // Eleven digits. The input's own min and step do not catch this one, so it
  // reaches the check that shares its bounds with the server.
  await page.click(edit())
  await page.type(page.container.querySelector('#personal-budget-input'), '10000000000')
  await page.click(save())

  expect(apiClient.put).not.toHaveBeenCalled()
  expect(page.text()).toContain('Personal budget must be non-negative')
  // Still open, with what was typed, so it can be corrected rather than retyped.
  expect(page.container.querySelector('#personal-budget-input').value).toBe('10000000000')
})

test('a refresh already in flight cannot undo a save that lands first', async () => {
  // The page refreshes itself on focus. If one of those reads is still out
  // when the budget is saved, its reply carries the figure from before the
  // save, and arriving late it would paint the old number back — which
  // reads exactly like the save having failed.
  serve(budget(), [])
  await show()

  // The refresh reads the budget and the balances together, so both halves
  // have to be held open for the read to still be in flight.
  const staleReads = []
  apiClient.get.mockImplementation(path => new Promise(resolve => staleReads.push({ path, resolve })))
  await act(async () => window.dispatchEvent(new Event('focus')))
  expect(staleReads).toHaveLength(2)

  apiClient.put.mockResolvedValue({ data: budget({
    members: [{ userId: VIEWER, displayName: 'Alice', totalPaid: '0.00', share: '30.00', personalBudget: '250.00', remaining: '220.00' }],
  }) })
  await page.click(edit())
  await page.type(page.container.querySelector('#personal-budget-input'), '250')
  await page.click(save())
  expect(page.text()).toContain('$250.00')

  // The read that was already out now returns, still carrying $100.00.
  await act(async () => {
    for (const read of staleReads) read.resolve({ data: read.path.endsWith('/budget') ? budget() : [] })
  })

  expect(page.text()).toContain('$250.00')
  expect(page.text()).not.toContain('$100.00')
})

test('a rejected save keeps the old figure rather than showing the new one', async () => {
  serve(budget(), [])
  await show()
  apiClient.put.mockRejectedValue(new Error('Network unavailable'))

  await page.click(edit())
  await page.type(page.container.querySelector('#personal-budget-input'), '250')
  await page.click(save())

  expect(page.text()).toContain('Network unavailable')
  expect(page.text()).not.toContain('$250.00')
})

test('a failed load offers a retry rather than an empty panel', async () => {
  apiClient.get.mockRejectedValue(new Error('Network unavailable'))
  await show()

  expect(page.text()).toContain('Network unavailable')

  serve(budget(), [{ userId: VIEWER, totalPaid: '0.00', totalShare: '30.00', netBalance: '-30.00', outstandingBalance: '0.00' }])
  await page.click([...page.container.querySelectorAll('button')].find((b) => b.textContent.includes('Retry')))

  expect(page.text()).toContain('GROUP BUDGET')
})

test('budget counts joined members rather than the planned party size and refreshes on membership changes', async () => {
  const current = budget({ members: [...budget().members, { userId: 2 }, { userId: 3 }] })
  serve(current, [])
  page = mountComponent(<BudgetOverview tripId="7" trip={{ groupSize: 2 }} />)
  await page.render()
  expect(page.text()).toContain('For 3 travellers')
  expect(page.text()).not.toContain('For 2 travellers')
  serve(budget(), [])
  await act(async () => notifyTripUpdated(7))
  expect(page.text()).toContain('For 1 traveller ·')
})


test('all members have separate personal budgets, shares and backend-provided over-budget status', async () => {
  serve(budget({ members: [
    { userId: 1, displayName: 'Alice', personalBudget: '100.00', share: '130.00', remaining: '-30.00', exceeded: true },
    { userId: 2, displayName: 'Bob', personalBudget: '200.00', share: '40.00', remaining: '160.00', exceeded: false },
    { userId: 3, displayName: 'Carol', personalBudget: null, share: '30.00', remaining: null, exceeded: false },
  ] }), [])
  await show()
  const rows = [...page.container.querySelectorAll('.member-budgets tbody tr')].map(row => row.textContent)
  expect(rows).toHaveLength(3)
  expect(rows[0]).toContain('Alice$100.00$130.00Over by $30.00Over budget')
  expect(rows[1]).toContain('Bob$200.00$40.00$160.00 remainingWithin budget')
  expect(rows[2]).toContain('CarolNot set$30.00Not setNo personal budget set')
  expect(page.container.querySelector('.personal-budget').textContent).toContain('Over budget by$30.00')
})

test('a background read failure keeps the last budget and offers a read-only retry', async () => {
  serve(budget(), [])
  await show()
  apiClient.get.mockRejectedValue(new Error('Offline'))
  await act(async () => window.dispatchEvent(new Event('focus')))
  expect(page.text()).toContain('last successful refresh')
  expect(page.text()).toContain('$300.00 remaining')
  serve(budget({ remainingBudget: '250.00' }), [])
  await page.click([...page.container.querySelectorAll('button')].find(button => button.textContent === 'Retry'))
  expect(page.text()).toContain('$250.00 remaining')
  expect(page.text()).not.toContain('last successful refresh')
})
