import { afterEach, expect, test } from 'vitest'
import { ExpenseHistory, MemberBalances } from './BudgetLedgerViews'
import { mountComponent } from '../testing/mountComponent'

const ALICE = 1
const BOB = 2

const members = [
  { userId: ALICE, displayName: 'Alice Chen' },
  { userId: BOB, displayName: 'Bob Ng' },
]

let page

afterEach(async () => { await page?.unmount() })

function rowFor(name) {
  return [...page.container.querySelectorAll('tbody tr')].find(
    (row) => row.textContent.includes(name),
  )
}

/**
 * The ledger figures and what is still owed are two different facts: paying
 * someone back clears the debt without rewriting the expenses that created
 * it. The status column must read the second, or a member who has settled up
 * is still shown as owing — the defect this workspace was rebuilt on top of.
 */
test('a member who has repaid is settled, however the expense ledger reads', async () => {
  const balances = [
    { userId: BOB, totalPaid: '0.00', totalShare: '30.00', netBalance: '-30.00', outstandingBalance: '0.00' },
  ]

  page = mountComponent(<MemberBalances balances={balances} members={members} expenses={[]} />)
  await page.render()

  const row = rowFor('Bob Ng')

  expect(row.textContent).toContain('Settled up')
  expect(row.textContent).not.toContain('Owes')
})

test('a member who has not repaid still owes, and the amount is what is outstanding', async () => {
  const balances = [
    { userId: BOB, totalPaid: '0.00', totalShare: '50.00', netBalance: '-50.00', outstandingBalance: '-20.00' },
  ]

  page = mountComponent(<MemberBalances balances={balances} members={members} expenses={[]} />)
  await page.render()

  // $20 is what is left, $50 is what the expenses came to. The status is
  // about the debt, so it names the former.
  expect(rowFor('Bob Ng').textContent).toContain('Owes $20.00')
})

test('the settled portion is named where the ledger and the debt disagree', async () => {
  const balances = [
    { userId: ALICE, totalPaid: '80.00', totalShare: '40.00', netBalance: '40.00', outstandingBalance: '10.00' },
    { userId: BOB, totalPaid: '0.00', totalShare: '40.00', netBalance: '-40.00', outstandingBalance: '-40.00' },
  ]

  page = mountComponent(<MemberBalances balances={balances} members={members} expenses={[]} />)
  await page.render()

  // Alice has been paid $30 of the $40 she was owed. Saying so is what stops
  // "Ledger balance $40.00" beside "Is owed $10.00" reading as a mistake.
  expect(rowFor('Alice Chen').textContent).toContain('$30.00 settled')
  // Bob has repaid nothing, so there is no settled portion to report.
  expect(rowFor('Bob Ng').textContent).not.toContain('settled')
})

test('the balance summary counts who owes and who is owed by the debt, not the ledger', async () => {
  const balances = [
    { userId: ALICE, totalPaid: '60.00', totalShare: '30.00', netBalance: '30.00', outstandingBalance: '30.00' },
    { userId: BOB, totalPaid: '0.00', totalShare: '30.00', netBalance: '-30.00', outstandingBalance: '0.00' },
  ]

  page = mountComponent(<MemberBalances balances={balances} members={members} expenses={[]} />)
  await page.render()

  const summary = page.container.querySelector('.ledger-balance-guide')
  const counts = [...summary.querySelectorAll('dd')].map((item) => item.textContent)

  // Owed 1, owes 0, settled 1 — Bob's ledger says -30 but he has repaid it.
  expect(counts).toEqual(['1', '0', '1'])
})

const expenses = [
  { id: 1, description: 'Airport taxi', category: 'Transport', payerId: ALICE, amount: '40.00', createdAt: '2026-10-02T09:00:00', activityId: null, shares: [{ userId: ALICE }, { userId: BOB }] },
  { id: 2, description: 'Ramen dinner', category: 'Food & Dining', payerId: BOB, amount: '30.00', createdAt: '2026-10-03T09:00:00', activityId: null, shares: [{ userId: ALICE }, { userId: BOB }] },
]

function history(list = expenses) {
  return mountComponent(
    <ExpenseHistory expenses={list} members={members} activityName={() => 'Activity'} />,
  )
}

test('searching narrows the table and the count reports what is shown', async () => {
  page = history()
  await page.render()

  expect(page.text()).toContain('Showing 1–2 of 2')

  await page.type(page.container.querySelector('input[aria-label="Search expenses"]'), 'ramen')

  expect(page.text()).toContain('Ramen dinner')
  expect(page.text()).not.toContain('Airport taxi')
  expect(page.text()).toContain('Showing 1–1 of 1')
})

test('an empty result says whether there is nothing yet or nothing matching', async () => {
  page = history()
  await page.render()
  await page.type(page.container.querySelector('input[aria-label="Search expenses"]'), 'helicopter')

  // Two different facts for the reader: a filter that is too narrow is their
  // own doing and can be undone; an empty trip cannot.
  expect(page.text()).toContain('No expenses match these filters.')

  await page.unmount()

  page = history([])
  await page.render()

  expect(page.text()).toContain('No expenses yet.')
})
