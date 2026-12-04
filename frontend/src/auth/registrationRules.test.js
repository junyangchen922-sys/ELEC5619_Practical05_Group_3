import test from 'node:test'
import assert from 'node:assert/strict'
import { normalizeEmail, normalizePassword, passwordError, registrationError } from './registrationRules.js'
const validate = (password, displayName = '') => registrationError({ email: 'a@example.com', password, displayName })
test('registration uses six characters after trimming, without character-class requirements', () => {
  assert.equal(validate('  abc123  '), '')
  assert.match(validate('  abc12  '), /at least 6/)
  assert.equal(validate('abcdef'), '')
  assert.equal(validate(''), 'Password is required.')
})
test('registration and login reject internal whitespace and normalize edges consistently', () => {
  for (const space of [' ', '\t', '\n', '\u00a0', '\u0085', '\u3000', '\ufeff']) {
    assert.equal(normalizePassword(`${space}abc123${space}`), 'abc123')
    assert.match(validate(`abc${space}123`), /whitespace/)
    assert.match(passwordError(`abc${space}123`), /whitespace/)
  }
  assert.equal(passwordError('abc'), '') // Existing short passwords still work at login.
})
test('password UTF-8 byte limit and Unicode character count are enforced', () => {
  assert.equal(validate('a'.repeat(72)), '')
  assert.match(validate('a'.repeat(73)), /too long/)
  assert.equal(validate('😀'.repeat(18)), '')
  assert.match(validate('😀'.repeat(19)), /too long/)
  assert.match(validate('😀'.repeat(5)), /at least 6/)
})
test('email normalization and optional display-name boundaries', () => {
  assert.equal(normalizeEmail(' Test@EXAMPLE.com '), 'test@example.com')
  assert.equal(validate('abc123', ' '), '')
  assert.equal(validate('abc123', 'a'.repeat(100)), '')
  assert.match(validate('abc123', 'a'.repeat(101)), /100/)
})
