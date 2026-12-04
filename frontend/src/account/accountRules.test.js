import test from 'node:test'
import assert from 'node:assert/strict'
import { accountError, changePasswordError } from './accountRules.js'
const valid = { currentPassword: 'Password123', newPassword: 'NewPassword456', confirmPassword: 'NewPassword456' }
test('password change rejects mismatch and reuse', () => {
  assert.match(changePasswordError({ ...valid, confirmPassword: 'other' }), /match/)
  assert.match(changePasswordError({ ...valid, newPassword: 'Password123', confirmPassword: 'Password123' }), /different/)
})
test('password change follows Unicode and UTF-8 registration rules', () => {
  assert.match(changePasswordError({ ...valid, newPassword: 'has space' }), /whitespace/)
  assert.match(changePasswordError({ ...valid, newPassword: '好'.repeat(25) }), /72/)
  assert.equal(changePasswordError({ ...valid, newPassword: '  NewPassword456 ', confirmPassword: 'NewPassword456' }), '')
})
test('existing short password is accepted as current but not as new', () => {
  assert.equal(changePasswordError({ ...valid, currentPassword: 'old' }), '')
  assert.match(changePasswordError({ ...valid, newPassword: 'abc' }), /6/)
})
test('profile validates empty names and supported interests', () => {
  assert.match(accountError({ displayName: ' ', departureCity: '', interests: [] }), /required/)
  assert.match(accountError({ displayName: 'Jialin', departureCity: '', interests: ['unknown'] }), /interest/)
  assert.equal(accountError({ displayName: 'Jialin', departureCity: 'Sydney', interests: ['Food'] }), '')
})
