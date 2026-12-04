import { formatCurrency } from './expenseForm.js'

export { formatCurrency }

// Shared shape for the three "remaining" figures on the page: the group
// total, each category against its allocation, and each member against
// their personal budget. `isUnset` covers a group with no budget (UC-B1 E1)
// or a category with no allocation (A5); `isOver` covers an overrun (FR-B3,
// FR-B7, FR-B9) where `remaining` is already negative.
export function describeRemaining(remaining, { isUnset = false, isOver = false, unsetLabel } = {}) {
  if (isUnset) {
    return { tone: 'unset', label: unsetLabel }
  }

  if (isOver) {
    return { tone: 'over', label: `Over by ${formatCurrency(-remaining)}` }
  }

  return { tone: 'ok', label: `${formatCurrency(remaining)} remaining` }
}

export function describeGroupBudget(budget) {
  if (budget.groupBudget === null) {
    return describeRemaining(null, { isUnset: true, unsetLabel: 'No group budget set' })
  }

  return describeRemaining(budget.remainingBudget, { isOver: budget.remainingBudget < 0 })
}

export function describeCategory(category) {
  if (category.allocatedAmount === null) {
    return describeRemaining(null, { isUnset: true, unsetLabel: 'Not allocated' })
  }

  return describeRemaining(category.remaining, { isOver: category.overAllocation })
}

export function describeMember(member) {
  return describeRemaining(member.remaining, { isOver: member.exceeded })
}
