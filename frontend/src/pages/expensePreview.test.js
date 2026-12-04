import test from 'node:test'
import assert from 'node:assert/strict'
import { previewEqualShares } from './expenseForm.js'

test('preview reconciles odd cents and assigns remainder by ascending user ID', () => {
  const shares = previewEqualShares('10.00', [9, 2, 4])
  assert.deepEqual([...shares], [[2, 3.34], [4, 3.33], [9, 3.33]])
  assert.equal([...shares.values()].reduce((sum, share) => sum + Math.round(share * 100), 0), 1000)
  assert.deepEqual([...previewEqualShares('0.01', [4, 2])], [[2, 0.01], [4, 0]])
})
test('preview does not present invalid or unallocated amounts as a split', () => {
  for (const amount of ['', '-1', '0', 'abc', '1.001']) assert.equal(previewEqualShares(amount, [1]), null)
  assert.equal(previewEqualShares('10', []), null)
})
