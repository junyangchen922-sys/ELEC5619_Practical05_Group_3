import { EXPENSE_CATEGORIES } from './expenseForm.js'

export { EXPENSE_CATEGORIES }
export const emptyAllocations = () => Object.fromEntries(EXPENSE_CATEGORIES.map((category) => [category, '']))

export function amountInCents(value) {
  const text = String(value ?? '').trim()
  if (!/^\d{1,10}(\.\d{1,2})?$/.test(text)) return null
  const [whole, fraction = ''] = text.split('.')
  return Number(whole) * 100 + Number(fraction.padEnd(2, '0'))
}

export function personalBudgetError(value) {
  if (String(value ?? '').trim() === '') return 'Personal budget is required.'
  return amountInCents(value) === null
    ? 'Personal budget must be non-negative, at most 9,999,999,999.99, and use at most 2 decimal places.'
    : ''
}

export function allocationError(groupBudget, allocations) {
  const entries = Object.entries(allocations).filter(([, amount]) => String(amount ?? '').trim() !== '')
  if (groupBudget !== '' && amountInCents(groupBudget) === null) {
    return 'Group budget must be non-negative, at most 9,999,999,999.99, and use at most 2 decimal places.'
  }
  if (!entries.length) return ''
  if (groupBudget === '') return 'Set a group budget before allocating categories.'
  let total = 0
  for (const [category, amount] of entries) {
    if (!EXPENSE_CATEGORIES.includes(category)) return 'Choose a valid spending category.'
    const cents = amountInCents(amount)
    if (cents === null) return `${category}: enter a non-negative amount with at most 2 decimal places (maximum 9,999,999,999.99).`
    total += cents
  }
  return total > amountInCents(groupBudget) ? 'Category allocations must not exceed the group budget.' : ''
}

export function buildAllocations(allocations) {
  return Object.fromEntries(Object.entries(allocations)
    .filter(([, amount]) => String(amount ?? '').trim() !== '')
    .map(([category, amount]) => [category, Number(amount)]))
}

export function allocationTotals(groupBudget, allocations) {
  const allocated = Object.values(allocations).reduce((sum, value) => sum + (amountInCents(value) ?? 0), 0)
  const budget = amountInCents(groupBudget)
  return { allocated, remaining: budget === null ? null : budget - allocated }
}
