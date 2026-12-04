import test from 'node:test'
import assert from 'node:assert/strict'
import { validateBrief, validateRecommendations, tripFromRecommendation, daysBetween, recommendationRequest, personalBudgetMissing, recommendationContext, budgetComparison } from './discovery.js'
const brief = { departure: ' Sydney ', groupSize: '3', startDate: '2026-11-01', endDate: '2026-11-04', budget: '3000', personalBudget: '800', country: '' }
const option = { destination: 'Kyoto, Japan', reason: 'Gardens and culture.', route: ['Kyoto', 'Arashiyama'], budgetMin: 1800, budgetMax: 2400, currency: 'AUD', days: [1,2,3,4].map(day => ({ day, summary: 'Explore the city' })), costs: ['RETURN_TRANSPORT', 'ACCOMMODATION', 'MEALS', 'LOCAL_TRANSPORT', 'ACTIVITIES'].map((category, i) => ({ category, min: i ? 0 : 1800, max: i ? 0 : 2400, basis: 'Group estimate' })) }
test('trip creation uses entered group and personal budgets, not model estimates', () => {
  assert.equal(validateBrief(brief), '')
  const payload = tripFromRecommendation(option, brief)
  assert.equal(payload.groupBudget, 3000)
  assert.equal(payload.personalBudget, 800)
  assert.equal(payload.groupSize, 3)
  assert.equal(payload.startDate, brief.startDate)
  assert.equal(payload.destination, option.destination)
  assert.equal('activities' in payload, false)
  assert.equal(daysBetween(brief.startDate, brief.endDate), 4)
})
test('interests are saved to the chosen trip and draft context without adding unsupported recommendation fields', () => {
  const input = { ...brief, interests: ' Food, Culture ' }
  assert.equal(tripFromRecommendation(option, input).interests, 'Food, Culture')
  assert.equal(JSON.parse(recommendationContext(option, input)).interests, 'Food, Culture')
  assert.equal('interests' in recommendationRequest(input), false)
  assert.equal(tripFromRecommendation(option, { ...brief, interests: ' ' }).interests, null)
  assert.notEqual(validateBrief({ ...brief, interests: 'a'.repeat(1001) }), '')
})
test('rejects invalid dates, invalid supplied personal budget and fractional cents', () => {
  for (const changes of [{ startDate: '2026-02-30' }, { endDate: '2026-10-01' }, { personalBudget: '-1' }, { personalBudget: '2.001' }, { budget: '0' }, { budget: '1.001' }, { groupSize: '2.5' }]) assert.notEqual(validateBrief({ ...brief, ...changes }), '')
  assert.equal(validateBrief({ ...brief, personalBudget: '0' }), '')
})
test('personal budget is optional for recommendations but must be explicit before creation', () => {
  for (const personalBudget of ['', '   ', undefined, null]) {
    const input = { ...brief, personalBudget }
    assert.equal(personalBudgetMissing(personalBudget), true)
    assert.equal(validateBrief(input), '')
    assert.equal('personalBudget' in recommendationRequest(input), false)
    assert.throws(() => tripFromRecommendation(option, input), /personal budget/)
  }
  assert.equal(personalBudgetMissing('0'), false)
  const created = tripFromRecommendation(option, { ...brief, personalBudget: '0' })
  assert.equal(created.personalBudget, 0)
  assert.equal(created.groupBudget, 3000)
  assert.equal(tripFromRecommendation(option, { ...brief, personalBudget: ' 750.50 ' }).personalBudget, 750.5)
})
test('only accepts three distinct complete options with ordered AUD estimates', () => {
  const three = [option, { ...option, destination: 'Lisbon' }, { ...option, destination: 'Paris' }]
  assert.equal(validateRecommendations(three).length, 3)
  for (const invalid of [[option], [option, option, option], [option, three[1], { ...three[2], budgetMin: 5000 }], [option, three[1], { ...three[2], route: [] }], [option, three[1], { ...three[2], currency: 'JPY' }]]) assert.throws(() => validateRecommendations(invalid))
})

test('daily plan covers the requested dates and all five costs reconcile', () => {
  const options = [option, { ...option, destination: 'Lisbon' }, { ...option, destination: 'Paris' }]
  assert.equal(validateRecommendations(options, brief).length, 3)
  for (const changed of [
    { days: option.days.slice(1) },
    { days: option.days.map(day => ({ ...day, day: 1 })) },
    { costs: option.costs.map(cost => ({ ...cost, category: 'MEALS' })) },
    { budgetMax: 2401 },
  ]) assert.throws(() => validateRecommendations([{ ...option, ...changed }, ...options.slice(1)], brief))
  assert.equal(validateRecommendations(options, { ...brief, budget: 2000 }).length, 3)
  const context = JSON.parse(recommendationContext(option, brief))
  assert.deepEqual(context, { days: option.days, costs: option.costs })
  assert.equal(validateBrief({ ...brief, endDate: '2026-11-14' }), '')
  assert.notEqual(validateBrief({ ...brief, endDate: '2026-11-15' }), '')
})

test('budget warnings distinguish crossing, wholly over and exact boundary estimates', () => {
  assert.deepEqual(budgetComparison({ budgetMin: 2800, budgetMax: 3350 }, brief), { status: 'MAY_EXCEED', excess: 350, percent: 11.7 })
  assert.equal(budgetComparison({ budgetMin: 3100, budgetMax: 3350 }, brief).status, 'OVER')
  assert.equal(budgetComparison({ budgetMin: 2800, budgetMax: 3000 }, brief).status, 'WITHIN')
  assert.equal(budgetComparison({ budgetMin: 2800, budgetMax: 3000.01 }, brief).excess, 0.01)
})
test('mixed results keep valid options first and sort over-budget alternatives without changing trip budget', () => {
  const make = (name, max) => ({ ...option, destination: name, budgetMax: max,
    costs: option.costs.map((cost, i) => i ? cost : { ...cost, max }) })
  const input = [make('Far', 3400), make('Within', 2400), make('Near', 3100)]
  const sorted = validateRecommendations(input, brief)
  assert.deepEqual(sorted.map(item => item.destination), ['Within', 'Near', 'Far'])
  assert.equal(input[0].destination, 'Far')
  assert.equal(tripFromRecommendation(sorted[2], brief).groupBudget, 3000)
  assert.ok(recommendationContext(sorted[2], brief))
})
test('all over-budget options remain visible in ascending excess order', () => {
  const items = [3400, 3200, 3100].map((max, i) => ({ ...option, destination: 'City ' + i,
    budgetMax: max, costs: option.costs.map((cost, j) => j ? cost : { ...cost, max }) }))
  assert.deepEqual(validateRecommendations(items, brief).map(item => item.budgetMax), [3100, 3200, 3400])
})
