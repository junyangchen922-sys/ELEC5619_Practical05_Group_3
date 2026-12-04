export const initialBrief = { departure: '', groupSize: '2', startDate: '', endDate: '', budget: '', country: '', personalBudget: '', interests: '' }
const money = value => /^\d+(\.\d{1,2})?$/.test(String(value)) && Number(value) >= 0 && Number(value) <= 9999999999.99
export const personalBudgetMissing = value => value == null || String(value).trim() === ''
export function validatePersonalBudget(value) {
  return !personalBudgetMissing(value) && money(String(value).trim()) ? '' : 'Enter your personal budget in AUD (zero is allowed).'
}
export function validateBrief(brief) {
  if (!brief.departure.trim() || brief.departure.trim().length > 120) return 'Enter a departure city (up to 120 characters).'
  if (!/^\d+$/.test(String(brief.groupSize)) || Number(brief.groupSize) < 1 || Number(brief.groupSize) > 100) return 'Choose 1 to 100 travellers.'
  if (!validDate(brief.startDate) || !validDate(brief.endDate) || brief.endDate < brief.startDate) return 'Choose valid start and end dates.'
  if (daysBetween(brief.startDate, brief.endDate) > 14) return 'Recommendations support trips up to 14 days.'
  if (!money(brief.budget) || Number(brief.budget) <= 0) return 'Enter a positive total group budget in AUD.'
  if (brief.country.trim().length > 80) return 'Keep the country filter under 80 characters.'
  if ((brief.interests || '').trim().length > 1000) return 'Keep trip interests under 1,000 characters.'
  if (!personalBudgetMissing(brief.personalBudget) && validatePersonalBudget(brief.personalBudget)) return validatePersonalBudget(brief.personalBudget)
  return ''
}
function validDate(value) { return /^\d{4}-\d{2}-\d{2}$/.test(value) && !Number.isNaN(Date.parse(value)) && new Date(`${value}T00:00:00Z`).toISOString().slice(0,10) === value }
export function daysBetween(start, end) { return Math.round((Date.parse(`${end}T00:00:00Z`) - Date.parse(`${start}T00:00:00Z`)) / 86400000) + 1 }
export function recommendationRequest(brief) {
  const error = validateBrief(brief)
  if (error) throw new Error(error)
  return { departure: brief.departure.trim(), groupSize: Number(brief.groupSize), startDate: brief.startDate, endDate: brief.endDate, budget: Number(brief.budget), country: brief.country.trim() || null, currency: 'AUD' }
}
export function validateRecommendations(items, brief) {
  if (!Array.isArray(items) || items.length !== 3) throw new Error('The recommendation service must return three complete options. Please try again.')
  const names = new Set()
  for (const item of items) {
    if (!item || typeof item.destination !== 'string' || !item.destination.trim() || item.destination.length > 255 || typeof item.reason !== 'string' || !item.reason.trim() || !Array.isArray(item.route) || !item.route.length || item.route.length > 14 || item.route.some(stop => typeof stop !== 'string' || !stop.trim()) || !Number.isFinite(item.budgetMin) || !Number.isFinite(item.budgetMax) || item.budgetMin < 0 || item.budgetMax < item.budgetMin || item.currency !== 'AUD' || names.has(item.destination.trim().toLowerCase())) throw new Error('The recommendation service returned an incomplete option. Please try again.')
    validatePlan(item, brief)
    names.add(item.destination.trim().toLowerCase())
  }
  return brief ? [...items].sort((a, b) => budgetComparison(a, brief).excess - budgetComparison(b, brief).excess) : items
}
export function tripFromRecommendation(option, brief) {
  const request = recommendationRequest(brief)
  const budgetError = validatePersonalBudget(brief.personalBudget)
  if (budgetError) throw new Error(budgetError)
  if (typeof option.destination !== 'string' || !option.destination.trim() || option.destination.length > 255) throw new Error('This option has no valid destination.')
  return { name: `${option.destination.trim()} getaway`.slice(0,150), destination: option.destination.trim(), ...(option.destinationLocation ? { destinationLocation: option.destinationLocation } : {}), startDate: request.startDate, endDate: request.endDate, groupSize: request.groupSize, groupBudget: request.budget, personalBudget: Number(brief.personalBudget), interests: brief.interests?.trim() || null }
}

export const costLabels = { RETURN_TRANSPORT: 'Return transport', ACCOMMODATION: 'Accommodation', MEALS: 'Meals', LOCAL_TRANSPORT: 'Local transport', ACTIVITIES: 'Activities & tickets' }
function cents(value) { return Math.round(value * 100) }
export function validatePlan(option, brief) {
  const fail = () => { throw new Error('The recommendation has an incomplete daily plan or budget breakdown. Please try again.') }
  const count = brief ? daysBetween(brief.startDate, brief.endDate) : option.days?.length
  if (!Array.isArray(option.days) || !count || count > 14 || option.days.length !== count || option.days.some((day, i) => day.day !== i + 1 || typeof day.summary !== 'string' || !day.summary.trim() || day.summary.length > 200)) fail()
  if (!Array.isArray(option.costs) || option.costs.length !== 5 || new Set(option.costs.map(cost => cost.category)).size !== 5) fail()
  for (const cost of option.costs) {
    if (!Object.hasOwn(costLabels, cost.category) || !Number.isFinite(cost.min) || !Number.isFinite(cost.max) || cost.min < 0 || cost.max < cost.min || typeof cost.basis !== 'string' || !cost.basis.trim()) fail()
  }
  if (option.costs.reduce((sum, cost) => sum + cents(cost.min), 0) !== cents(option.budgetMin) || option.costs.reduce((sum, cost) => sum + cents(cost.max), 0) !== cents(option.budgetMax)) fail()
}
export function recommendationContext(option, brief) {
  validatePlan(option, brief)
  // Only advisory content travels to UC-D1; it obtains authoritative trip data itself.
  const interests = brief?.interests?.trim()
  const context = JSON.stringify({ days: option.days, costs: option.costs, ...(interests ? { interests } : {}) })
  if (context.length > 6000) throw new Error('This outline is too long to generate safely. Please request new recommendations.')
  return context
}


// Compare in cents so boundary values do not produce floating-point warnings.
export function budgetComparison(option, brief) {
  const limit = cents(Number(brief.budget))
  const excess = Math.max(0, cents(option.budgetMax) - limit)
  return {
    status: excess === 0 ? 'WITHIN' : cents(option.budgetMin) > limit ? 'OVER' : 'MAY_EXCEED',
    excess: excess / 100,
    percent: limit > 0 ? Math.round(excess / limit * 1000) / 10 : 0,
  }
}
