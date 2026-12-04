import assert from 'node:assert/strict'
import test from 'node:test'
import { formatTripDestination } from './formatTripDestination.js'

test('same-name destinations retain their provider location context', () => {
  assert.equal(formatTripDestination({ name: 'Sydney', description: 'Australia' }), 'Sydney, Australia')
  assert.equal(formatTripDestination({ name: 'Sydney', description: 'Canada' }), 'Sydney, Canada')
})

test('places without description retain their name for manual-friendly searches', () => {
  assert.equal(formatTripDestination({ name: 'Kyoto', description: '' }), 'Kyoto')
})
