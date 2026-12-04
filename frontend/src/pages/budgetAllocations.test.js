import test from 'node:test'
import assert from 'node:assert/strict'
import { amountInCents, allocationError, buildAllocations, allocationTotals, emptyAllocations } from './budgetAllocations.js'

test('budgets and allocations remain optional; explicit zero differs from omission', () => {
  assert.equal(allocationError('', emptyAllocations()), '')
  assert.deepEqual(buildAllocations({ Transport: '', Shopping: '0' }), { Shopping: 0 })
  assert.equal(allocationError('0', { Shopping: '0' }), '')
  assert.match(allocationError('', { Shopping: '0' }), /Set a group budget/)
})
test('partial allocations are valid and cannot exceed group budget', () => {
  assert.equal(allocationError('100', { Transport: '20' }), '')
  assert.match(allocationError('100', { Transport: '50', Shopping: '50.01' }), /exceed/)
  assert.deepEqual(allocationTotals('100', { Transport: '20' }), { allocated: 2000, remaining: 8000 })
})
test('decimal sums use integer cents', () => {
  assert.equal(allocationError('0.30', { Transport: '0.10', Shopping: '0.20' }), '')
  assert.deepEqual(allocationTotals('0.30', { Transport: '0.10', Shopping: '0.20' }), { allocated: 30, remaining: 0 })
})
test('negative, over-precision, nonnumeric and out-of-range amounts are rejected', () => {
  for (const value of ['-1', '0.001', 'NaN', 'Infinity', '1e3', '10000000000']) {
    assert.equal(amountInCents(value), null)
    assert.notEqual(allocationError('100', { Transport: value }), '')
    assert.notEqual(allocationError(value, {}), '')
  }
  assert.equal(amountInCents('9999999999.99'), 999999999999)
  assert.notEqual(allocationError('100', { Other: '10' }), '')
})
test('clearing or lowering the group budget keeps existing entries and reports errors', () => {
  const values = { Transport: '50' }
  assert.match(allocationError('', values), /Set a group budget/)
  assert.match(allocationError('40', values), /exceed/)
  assert.deepEqual(values, { Transport: '50' })
})
