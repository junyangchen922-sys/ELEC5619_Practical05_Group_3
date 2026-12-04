import assert from 'node:assert/strict'
import test from 'node:test'

import {
  describeCategory,
  describeGroupBudget,
  describeMember,
  formatCurrency,
} from './budgetFormat.js'

test('describeGroupBudget reports no budget set (UC-B1 E1)', () => {
  assert.deepEqual(
    describeGroupBudget({ groupBudget: null, remainingBudget: null }),
    { tone: 'unset', label: 'No group budget set' },
  )
})

test('describeGroupBudget reports an overrun as a negative remaining amount (AC-B3)', () => {
  assert.deepEqual(
    describeGroupBudget({ groupBudget: 150, remainingBudget: -30 }),
    { tone: 'over', label: 'Over by $30.00' },
  )
})

test('describeGroupBudget reports remaining budget when within range', () => {
  assert.deepEqual(
    describeGroupBudget({ groupBudget: 150, remainingBudget: 50 }),
    { tone: 'ok', label: '$50.00 remaining' },
  )
})

test('describeCategory reports an unallocated category distinctly from zero (A5)', () => {
  assert.deepEqual(
    describeCategory({ allocatedAmount: null, remaining: null, overAllocation: false }),
    { tone: 'unset', label: 'Not allocated' },
  )
})

test('describeCategory marks a category over its allocation even within the group budget (AC-B4)', () => {
  assert.deepEqual(
    describeCategory({ allocatedAmount: 50, remaining: -10, overAllocation: true }),
    { tone: 'over', label: 'Over by $10.00' },
  )
})

test('describeCategory reports remaining allocation when under it', () => {
  assert.deepEqual(
    describeCategory({ allocatedAmount: 50, remaining: 20, overAllocation: false }),
    { tone: 'ok', label: '$20.00 remaining' },
  )
})

test('describeMember marks a member whose share exceeds their personal budget (AC-B5)', () => {
  assert.deepEqual(
    describeMember({ remaining: -15, exceeded: true }),
    { tone: 'over', label: 'Over by $15.00' },
  )
})

test('describeMember reports remaining personal budget otherwise', () => {
  assert.deepEqual(
    describeMember({ remaining: 285, exceeded: false }),
    { tone: 'ok', label: '$285.00 remaining' },
  )
})

test('formatCurrency is re-exported for the page to use directly', () => {
  assert.equal(formatCurrency(1234.5), '$1,234.50')
})
