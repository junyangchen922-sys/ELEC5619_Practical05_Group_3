import { StrictMode, act } from 'react'
import { createRoot } from 'react-dom/client'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, assert, beforeEach, expect, test, vi } from 'vitest'

/**
 * The helper tests beside this file cover what can be read off a transfer
 * without rendering anything. These two cover what only a mount can show:
 * that the page survives StrictMode's second setup, and that an action
 * failing does not take the page down with it.
 */

const VIEWER = 1
const OTHER = 2

vi.mock('../auth/useSession', () => ({
  useSession: () => ({ status: 'authenticated', user: { id: VIEWER } }),
}))

vi.mock('../api/expensesApi', () => ({
  getTrip: vi.fn(async () => ({ data: { id: 1, name: 'Kyoto' } })),
  getMembers: vi.fn(async () => ({
    data: [
      { userId: VIEWER, displayName: 'Alice' },
      { userId: OTHER, displayName: 'Bob' },
    ],
  })),
}))

vi.mock('../api/settlementApi', () => ({
  getSettlement: vi.fn(),
  markTransferSent: vi.fn(),
  confirmTransferReceived: vi.fn(),
  disputeTransfer: vi.fn(),
  withdrawTransfer: vi.fn(),
}))

const { getSettlement, markTransferSent } = await import('../api/settlementApi')
const { SettlementPage } = await import('./SettlementPage')

function settlementWith(transfers) {
  return {
    data: {
      nothingToSettle: false,
      members: [
        { userId: VIEWER, displayName: 'Alice', outstandingBalance: '30.00' },
        { userId: OTHER, displayName: 'Bob', outstandingBalance: '-30.00' },
      ],
      transfers,
    },
  }
}

const PROPOSED = {
  id: 7,
  payerId: VIEWER,
  recipientId: OTHER,
  amount: '30.00',
  status: 'PROPOSED',
  sentAt: null,
  receivedAt: null,
}

let container
let root

beforeEach(() => {
  globalThis.IS_REACT_ACT_ENVIRONMENT = true
  container = document.createElement('div')
  document.body.append(container)
})

afterEach(async () => {
  await act(async () => root?.unmount())
  container.remove()
  vi.clearAllMocks()
})

async function mountPage() {
  await act(async () => {
    root = createRoot(container)
    root.render(
      <StrictMode>
        <MemoryRouter initialEntries={['/trips/1/expenses/settlement']}>
          <Routes>
            <Route
              path="/trips/:tripId/expenses/settlement"
              element={<SettlementPage />}
            />
          </Routes>
        </MemoryRouter>
      </StrictMode>,
    )
  })
}

function buttonLabelled(label) {
  const button = [...container.querySelectorAll('button')].find(
    (candidate) => candidate.textContent.trim() === label,
  )

  assert(button, `no button labelled "${label}" — page reads: ${container.textContent}`)
  return button
}

test('a settlement loaded under StrictMode is on screen, not a blank page', async () => {
  getSettlement.mockResolvedValue(settlementWith([PROPOSED]))

  await mountPage()

  // StrictMode runs setup, cleanup, setup in development. A mount flag that
  // is cleared by the first cleanup and never set again makes the loaded
  // response unusable, and the empty-render guard then shows nothing at all.
  expect(container.textContent).toContain('Who owes what')
  expect(container.textContent).toContain('You pay Bob')
  expect(container.textContent).toContain('$30.00')
})

test('an action on a transfer the recomputation has replaced keeps the page', async () => {
  getSettlement.mockResolvedValue(settlementWith([PROPOSED]))
  await mountPage()

  // Every settlement view recomputes, so by the time the payer clicks, their
  // proposal may already have been replaced by one for a different amount.
  markTransferSent.mockRejectedValue(
    Object.assign(new Error('Transfer not found'), { status: 404 }),
  )
  getSettlement.mockResolvedValue(
    settlementWith([{ ...PROPOSED, id: 9, amount: '50.00' }]),
  )

  await act(async () => {
    buttonLabelled('I have sent this').dispatchEvent(
      new MouseEvent('click', { bubbles: true }),
    )
  })

  // Not "Trip not found": the trip is there, and so is the refreshed list.
  expect(container.textContent).not.toContain('Trip not found')
  expect(container.textContent).toContain('no longer proposed')
  expect(container.textContent).toContain('$50.00')
})

test('Budget navigation keeps the settlement route and links back to expense sections', async () => {
  getSettlement.mockResolvedValue(settlementWith([PROPOSED]))
  await mountPage()
  const nav = container.querySelector('nav[aria-label="Budget sections"]')
  expect(nav.querySelector('[aria-current="page"]').textContent.trim()).toBe('Settle up')
  expect(nav.querySelector('[aria-current="page"]').getAttribute('href')).toBe('/trips/1/expenses/settlement')
  expect([...nav.querySelectorAll('a')].map(a => a.getAttribute('href'))).toEqual([
    '/trips/1/expenses#overview', '/trips/1/expenses#expenses', '/trips/1/expenses#balances', '/trips/1/expenses/settlement',
  ])
  expect(container.querySelector('.design-breadcrumb').textContent).toContain('Settle up')
})

test('a failed recovery refresh does not describe stale balances as current', async () => {
  getSettlement.mockResolvedValue(settlementWith([PROPOSED]))
  await mountPage()
  markTransferSent.mockRejectedValue(Object.assign(new Error('Transfer not found'), { status: 404 }))
  getSettlement.mockRejectedValue(new Error('Network unavailable'))
  await act(async () => {
    buttonLabelled('I have sent this').dispatchEvent(new MouseEvent('click', { bubbles: true }))
  })
  expect(container.textContent).toContain('Refresh this page before trying again')
  expect(container.textContent).not.toContain('The current ones are below')
  expect(container.textContent).toContain('Who owes what')
})


test('a successful transfer is not submitted twice when the follow-up read fails', async () => {
  getSettlement.mockResolvedValue(settlementWith([PROPOSED]))
  await mountPage()
  markTransferSent.mockResolvedValue({ data: {} })
  getSettlement.mockRejectedValue(new Error('Read failed'))
  await act(async () => buttonLabelled('I have sent this').click())
  expect(container.textContent).toContain('Marked as sent.')
  expect(container.textContent).toContain('Your transfer update was saved')
  expect(buttonLabelled('I have sent this').disabled).toBe(true)
  expect(markTransferSent).toHaveBeenCalledTimes(1)
  getSettlement.mockResolvedValue(settlementWith([{ ...PROPOSED, status: 'SENT', sentAt: '2026-10-30' }]))
  await act(async () => buttonLabelled('Retry refresh').click())
  expect(markTransferSent).toHaveBeenCalledTimes(1)
  expect(container.textContent).toContain('Marked as sent.')
  expect(container.textContent).not.toContain('latest balances could not be loaded')
})

test('focus refresh replaces transfers with the latest shared figures', async () => {
  getSettlement.mockResolvedValue(settlementWith([PROPOSED]))
  await mountPage()
  getSettlement.mockResolvedValue(settlementWith([{ ...PROPOSED, id: 9, amount: '75.00' }]))
  await act(async () => window.dispatchEvent(new Event('focus')))
  expect(container.querySelector('.settlement-amount').textContent).toBe('$75.00')
})
