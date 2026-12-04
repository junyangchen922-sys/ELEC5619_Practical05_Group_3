// Fixed spending categories (FR-E16). Must match the backend's ExpenseCategory labels.
export const EXPENSE_CATEGORIES = [
  'Transport',
  'Accommodation',
  'Food & Dining',
  'Activities',
  'Shopping',
]

export const initialExpenseForm = {
  amount: '',
  description: '',
  category: '',
  payerId: '',
  participantIds: [],
  activityId: '',
}

const AMOUNT_PATTERN = /^\d+(\.\d{1,2})?$/

export function validateExpenseForm(form) {
  const errors = {}
  const amount = String(form.amount ?? '').trim()

  if (!amount) {
    errors.amount = 'Enter an amount.'
  } else if (!AMOUNT_PATTERN.test(amount)) {
    errors.amount = 'Enter a number with up to two decimal places.'
  } else if (Number(amount) <= 0) {
    errors.amount = 'Amount must be greater than zero.'
  }

  const description = String(form.description ?? '').trim()

  if (!description) {
    errors.description = 'Describe what the expense was for.'
  } else if (description.length > 255) {
    errors.description = 'Keep the description under 255 characters.'
  }

  if (!EXPENSE_CATEGORIES.includes(form.category)) {
    errors.category = 'Choose a category.'
  }

  if (form.payerId === '' || form.payerId === null || form.payerId === undefined) {
    errors.payerId = 'Choose who paid.'
  }

  if (!Array.isArray(form.participantIds) || form.participantIds.length === 0) {
    errors.participantIds = 'Select at least one participant.'
  }

  return errors
}

export function buildRecordExpensePayload(form) {
  return {
    amount: Number(String(form.amount).trim()),
    description: String(form.description).trim(),
    category: form.category,
    payerId: Number(form.payerId),
    participantIds: form.participantIds.map(Number),
    activityId: form.activityId === '' ? null : Number(form.activityId),
  }
}

export function toggleParticipant(participantIds, userId) {
  return participantIds.includes(userId)
    ? participantIds.filter((id) => id !== userId)
    : [...participantIds, userId]
}

export function formatCurrency(value) {
  const number = Number(value ?? 0)
  const formatted = Math.abs(number).toLocaleString('en-AU', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  })

  return number < 0 ? `-$${formatted}` : `$${formatted}`
}

export function describeBalance(netBalance) {
  const number = Number(netBalance ?? 0)

  if (number > 0) {
    return { tone: 'owed', label: `Is owed ${formatCurrency(number)}` }
  }

  if (number < 0) {
    return { tone: 'owes', label: `Owes ${formatCurrency(-number)}` }
  }

  return { tone: 'settled', label: 'Settled up' }
}

// Balances and expense history can mention people who have since left the
// trip; they are not in the current member list.
export function memberLabel(members, userId) {
  const member = members.find((candidate) => candidate.userId === userId)

  if (!member) {
    return `Former member #${userId}`
  }

  return member.displayName || `Member #${userId}`
}

export function recordSuccessMessage(expense) {
  return expense?.budgetExceeded
    ? 'Expense recorded. Total spending is now over the group budget.'
    : 'Expense recorded.'
}

// Mirrors the backend's cent allocation; never display shares whose sum differs.
export function previewEqualShares(amount, participantIds) {
  const value = String(amount ?? '').trim()
  if (!AMOUNT_PATTERN.test(value) || Number(value) <= 0 || !participantIds.length) return null
  const cents = Math.round(Number(value) * 100)
  if (!Number.isSafeInteger(cents)) return null
  const ids = [...participantIds].sort((a, b) => a - b)
  const base = Math.floor(cents / ids.length)
  const remainder = cents % ids.length
  return new Map(ids.map((id, index) => [id, (base + (index < remainder ? 1 : 0)) / 100]))
}
