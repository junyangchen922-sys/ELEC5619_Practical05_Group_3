import test from 'node:test'
import assert from 'node:assert/strict'
import { proposalBelongsTo } from './proposalOwnership.js'

const proposal = (tripId) => ({ tripId, itineraryVersion: 'e3b0c44298fc1c149afbf4c8', activities: [] })

test('a proposal drafted for one trip is not accepted into another', () => {
  // The case this exists for. The route reuses the itinerary component when
  // only the parameter changes, so a proposal drafted for trip 8 can still be
  // on screen under trip 9. Both itineraries being empty, they carry the same
  // version marker, so the conflict check passes and the activities would be
  // written into the wrong trip.
  assert.equal(proposalBelongsTo(proposal(8), 9), false)
  assert.equal(proposalBelongsTo(proposal(8), 8), true)
})

test('the trip id is compared across the types it arrives as', () => {
  // The route gives a string, the API gives a number.
  assert.equal(proposalBelongsTo(proposal(8), '8'), true)
  assert.equal(proposalBelongsTo(proposal('8'), 8), true)
  assert.equal(proposalBelongsTo(proposal('8'), '8'), true)
})

test('an almost-matching id is still another trip', () => {
  assert.equal(proposalBelongsTo(proposal(8), 80), false)
  assert.equal(proposalBelongsTo(proposal(1), 11), false)
})

test('nothing to accept is not an ownership match', () => {
  assert.equal(proposalBelongsTo(null, 8), false)
  assert.equal(proposalBelongsTo(undefined, 8), false)
  assert.equal(proposalBelongsTo({ activities: [] }, 8), false)
})

test('a missing current trip never matches', () => {
  // Refuse rather than guess: a proposal with no trip to check against is the
  // state this guard exists to catch, not a reason to let it through.
  assert.equal(proposalBelongsTo(proposal(8), undefined), false)
  assert.equal(proposalBelongsTo(proposal(8), null), false)
  assert.equal(proposalBelongsTo(proposal(null), null), false)
})
