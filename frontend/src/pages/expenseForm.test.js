import assert from 'node:assert/strict'
import test from 'node:test'

import {
  buildRecordExpensePayload,
  describeBalance,
  formatCurrency,
  memberLabel,
  recordSuccessMessage,
  toggleParticipant,
  validateExpenseForm,
} from './expenseForm.js'

const validForm = {
  amount: '100.50',
  description: '  Dinner  ',
  category: 'Food & Dining',
  payerId: '1',
  participantIds: [1, 2],
  activityId: '',
}

test('validateExpenseForm accepts a complete form', () => {
  assert.deepEqual(validateExpenseForm(validForm), {})
})

test('validateExpenseForm reports every missing required field', () => {
  const errors = validateExpenseForm({
    amount: '',
    description: '   ',
    category: '',
    payerId: '',
    participantIds: [],
    activityId: '',
  })

  assert.deepEqual(Object.keys(errors).sort(), [
    'amount',
    'category',
    'description',
    'participantIds',
    'payerId',
  ])
})

test('validateExpenseForm rejects non-numeric, zero and three-decimal amounts', () => {
  for (const amount of ['abc', '0', '0.00', '10.005', '-5']) {
    assert.ok(
      validateExpenseForm({ ...validForm, amount }).amount,
      `expected "${amount}" to be rejected`,
    )
  }
})

test('validateExpenseForm rejects a category outside the fixed set', () => {
  assert.ok(validateExpenseForm({ ...validForm, category: 'Food' }).category)
})

test('buildRecordExpensePayload converts form values to the API contract', () => {
  assert.deepEqual(buildRecordExpensePayload(validForm), {
    amount: 100.5,
    description: 'Dinner',
    category: 'Food & Dining',
    payerId: 1,
    participantIds: [1, 2],
    activityId: null,
  })

  assert.equal(
    buildRecordExpensePayload({ ...validForm, activityId: '7' }).activityId,
    7,
  )
})

test('toggleParticipant adds and removes a participant', () => {
  assert.deepEqual(toggleParticipant([1], 2), [1, 2])
  assert.deepEqual(toggleParticipant([1, 2], 1), [2])
})

test('formatCurrency always shows two decimals and a leading minus for negatives', () => {
  assert.equal(formatCurrency(30), '$30.00')
  assert.equal(formatCurrency('1234.5'), '$1,234.50')
  assert.equal(formatCurrency(-41.66), '-$41.66')
})

test('describeBalance distinguishes owed, owes and settled', () => {
  assert.deepEqual(describeBalance(43.32), { tone: 'owed', label: 'Is owed $43.32' })
  assert.deepEqual(describeBalance(-1.66), { tone: 'owes', label: 'Owes $1.66' })
  assert.deepEqual(describeBalance(0), { tone: 'settled', label: 'Settled up' })
})

test('memberLabel uses the display name, then the user ID, and marks former members', () => {
  const members = [
    { userId: 1, displayName: 'Alice', isOwner: true },
    { userId: 2, displayName: null, isOwner: false },
  ]

  assert.equal(memberLabel(members, 1), 'Alice')
  assert.equal(memberLabel(members, 2), 'Member #2')
  assert.equal(memberLabel(members, 3), 'Former member #3')
})

test('recordSuccessMessage warns when the group budget is exceeded', () => {
  assert.match(recordSuccessMessage({ budgetExceeded: true }), /over the group budget/)
  assert.equal(recordSuccessMessage({ budgetExceeded: false }), 'Expense recorded.')
})
