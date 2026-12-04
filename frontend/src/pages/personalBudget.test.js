import test from 'node:test'
import assert from 'node:assert/strict'
import { personalBudgetError } from './budgetAllocations.js'

test('personal budgets accept zero, cents and the database maximum', () => {
  for (const value of ['0', '0.01', '123.45', '9999999999.99']) {
    assert.equal(personalBudgetError(value), '')
  }
})

test('personal budgets reject missing, negative, nonfinite, excessive and fractional-cent amounts', () => {
  for (const value of ['', ' ', null, undefined, '-1', 'NaN', 'Infinity', '1e20', '10000000000', '0.001']) {
    assert.notEqual(personalBudgetError(value), '')
  }
})
