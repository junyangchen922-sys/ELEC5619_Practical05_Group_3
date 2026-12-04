import test from 'node:test'
import assert from 'node:assert/strict'
import { destinationLabel, destinationSelection } from './location.js'
import { tripFromRecommendation } from './discovery.js'

test('labels preserve Chinese, Australian and German administrative regions', () => {
  for (const [name, region, countryCode, label] of [
    ['Suzhou', 'Jiangsu', 'CN', 'Suzhou, Jiangsu, China'],
    ['Sydney', 'New South Wales', 'AU', 'Sydney, New South Wales, Australia'],
    ['Munich', 'Bavaria', 'DE', 'Munich, Bavaria, Germany'],
  ]) assert.equal(destinationLabel({ name, region, countryCode }), label)
})
test('recommendation creation retains selected city identity without replacing entered budget', () => {
  const place = destinationSelection({ name: 'Sydney', region: 'Nova Scotia', countryCode: 'CA', latitude: 46.14, longitude: -60.19, providerId: 9 })
  const result = tripFromRecommendation({ destination: destinationLabel(place), destinationLocation: place },
    { departure: 'Melbourne', groupSize: '2', startDate: '2026-12-01', endDate: '2026-12-05', budget: '3000', personalBudget: '500', country: 'Canada' })
  assert.deepEqual(result.destinationLocation, place)
  assert.equal(result.groupBudget, 3000)
})
