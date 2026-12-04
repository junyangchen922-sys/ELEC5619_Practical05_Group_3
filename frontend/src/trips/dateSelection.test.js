import test from 'node:test'
import assert from 'node:assert/strict'
import { shiftedTripDay } from './dateSelection.js'

test('selected journey day follows a shifted start across a daylight-saving boundary', () => {
  assert.equal(shiftedTripDay('2026-10-04', { startDate: '2026-10-03' }, { startDate: '2026-11-01', endDate: '2026-11-06' }), '2026-11-02')
})

test('shortened trips clamp the selected day to the remaining range', () => {
  assert.equal(shiftedTripDay('2026-11-06', { startDate: '2026-11-01' }, { startDate: '2026-12-01', endDate: '2026-12-03' }), '2026-12-03')
  assert.equal(shiftedTripDay('', null, { startDate: '2026-12-01', endDate: '2026-12-03' }), '2026-12-01')
})
