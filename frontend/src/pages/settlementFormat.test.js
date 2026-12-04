import test from 'node:test'
import assert from 'node:assert/strict'
import {
  actionLabel,
  availableActions,
  describeParties,
  describeSettledPortion,
  describeTransfer,
  describeTransferNote,
  isDisputed,
} from './settlementFormat.js'

const ALICE = 1
const BOB = 2
const CAROL = 3

const members = [
  { userId: ALICE, displayName: 'Alice' },
  { userId: BOB, displayName: 'Bob' },
  { userId: CAROL, displayName: 'Carol' },
]

function transfer(overrides = {}) {
  return {
    id: 10,
    payerId: BOB,
    recipientId: ALICE,
    amount: '30.00',
    status: 'PROPOSED',
    sentAt: null,
    receivedAt: null,
    ...overrides,
  }
}

test('a proposal nobody has acted on is not a dispute', () => {
  assert.equal(isDisputed(transfer()), false)
  assert.deepEqual(describeTransfer(transfer()), { tone: 'proposed', label: 'Not sent yet' })
})

test('proposed plus a sent time is the disputed encoding (AC-E13)', () => {
  const disputed = transfer({ sentAt: '2026-10-14T09:00:00' })

  assert.equal(isDisputed(disputed), true)
  assert.deepEqual(describeTransfer(disputed), { tone: 'disputed', label: 'Not received' })
})

test('a settled transfer is never read as disputed, whatever the timestamps', () => {
  const settled = transfer({
    status: 'SETTLED',
    sentAt: '2026-10-14T09:00:00',
    receivedAt: '2026-10-14T10:00:00',
  })

  assert.equal(isDisputed(settled), false)
  assert.deepEqual(describeTransfer(settled), { tone: 'settled', label: 'Settled' })
})

test('only the payer may mark a proposal as sent (AC-E12)', () => {
  assert.deepEqual(availableActions(transfer(), BOB), ['sent'])
  assert.deepEqual(availableActions(transfer(), ALICE), [])
  assert.deepEqual(availableActions(transfer(), CAROL), [])
})

test('only the recipient may confirm or reject a pending transfer (AC-E12)', () => {
  const pending = transfer({ status: 'PENDING', sentAt: '2026-10-14T09:00:00' })

  assert.deepEqual(availableActions(pending, ALICE), ['confirm', 'dispute'])
  // The payer has a move of his own here, but neither of hers: answering
  // whether the money arrived is the recipient's alone.
  assert.ok(!availableActions(pending, BOB).includes('confirm'))
  assert.ok(!availableActions(pending, BOB).includes('dispute'))
  assert.deepEqual(availableActions(pending, CAROL), [])
})

test('a settled transfer offers nobody anything to do', () => {
  const settled = transfer({ status: 'SETTLED' })

  assert.deepEqual(availableActions(settled, ALICE), [])
  assert.deepEqual(availableActions(settled, BOB), [])
})

test('a disputed transfer offers the payer both ways out (AC-E16)', () => {
  const disputed = transfer({ sentAt: '2026-10-14T09:00:00' })

  assert.deepEqual(availableActions(disputed, BOB), ['sent', 'withdraw'])
  assert.deepEqual(availableActions(disputed, CAROL), [])
})

test('the recipient can close a dispute themselves once the money arrives (AC-E15)', () => {
  const disputed = transfer({ sentAt: '2026-10-14T09:00:00' })

  // Not 'dispute' again — they have already said that, and saying it twice
  // is not a move. Confirming is, and it does not need the payer first.
  assert.deepEqual(availableActions(disputed, ALICE), ['confirm'])
})

test('the payer can withdraw a claim the recipient has not answered (AC-E16)', () => {
  const pending = transfer({ status: 'PENDING', sentAt: '2026-10-14T09:00:00' })

  assert.deepEqual(availableActions(pending, BOB), ['withdraw'])
})

test('a proposal nobody has claimed has nothing to withdraw', () => {
  assert.deepEqual(availableActions(transfer(), BOB), ['sent'])
})

test('withdrawing is labelled for what the payer is saying, not what it clears', () => {
  assert.equal(
    actionLabel('withdraw', transfer({ sentAt: '2026-10-14T09:00:00' })),
    'It did not go through',
  )
})

test('the payer is asked to send again once a transfer has been disputed', () => {
  assert.equal(actionLabel('sent', transfer()), 'I have sent this')
  assert.equal(
    actionLabel('sent', transfer({ sentAt: '2026-10-14T09:00:00' })),
    'I have sent this again',
  )
  // The recipient's side reads the same whichever round it is.
  const pending = transfer({ status: 'PENDING', sentAt: '2026-10-14T09:00:00' })
  assert.equal(actionLabel('confirm', pending), 'Confirm received')
  assert.equal(actionLabel('dispute', pending), 'Not received')
})

test('the parties read from the viewer’s side', () => {
  assert.equal(describeParties(transfer(), BOB, members), 'You pay Alice')
  assert.equal(describeParties(transfer(), ALICE, members), 'Bob pays you')
  assert.equal(describeParties(transfer(), CAROL, members), 'Bob pays Alice')
})

test('someone who has left the trip is still named', () => {
  assert.equal(describeParties(transfer(), CAROL, []), 'Former member #2 pays Former member #1')
})

test('the settled portion is named only when the ledger and what is owed differ', () => {
  assert.equal(
    describeSettledPortion({ netBalance: '-30.00', outstandingBalance: '-30.00' }),
    null,
  )
  assert.equal(
    describeSettledPortion({ netBalance: '-30.00', outstandingBalance: '0.00' }),
    '$30.00 settled',
  )
  // Being owed and having been paid back reads the same way round.
  assert.equal(
    describeSettledPortion({ netBalance: '30.00', outstandingBalance: '0.00' }),
    '$30.00 settled',
  )
})

test('pending and disputed rows explain why the balance has not moved (AC-E8)', () => {
  const pending = transfer({ status: 'PENDING', sentAt: '2026-10-14T09:00:00' })

  assert.match(describeTransferNote(pending), /until the recipient confirms/)
  assert.match(describeTransferNote(transfer({ sentAt: '2026-10-14T09:00:00' })), /has not arrived/)
  assert.equal(describeTransferNote(transfer()), null)
})
