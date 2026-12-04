import { formatCurrency, memberLabel } from './expenseForm.js'

export { formatCurrency }

/**
 * A disputed transfer is one the recipient sent back to `proposed` while the
 * payer's claim to have sent it stays on the record (UC-E3 A4, AC-E13).
 * There is no fourth status for it; the encoding is in API-CONTRACT.md.
 */
export function isDisputed(transfer) {
  return transfer.status === 'PROPOSED' && Boolean(transfer.sentAt)
}

export function describeTransfer(transfer) {
  if (transfer.status === 'SETTLED') {
    return { tone: 'settled', label: 'Settled' }
  }

  if (transfer.status === 'PENDING') {
    return { tone: 'pending', label: 'Awaiting confirmation' }
  }

  if (isDisputed(transfer)) {
    return { tone: 'disputed', label: 'Not received' }
  }

  // Everyone on the trip sees every transfer, so the label states the
  // transfer's state rather than telling the reader what to do: "To send"
  // reads as an instruction to whoever is looking, including the recipient.
  return { tone: 'proposed', label: 'Not sent yet' }
}

/**
 * Only the payer can say a transfer was sent, and only the recipient can
 * confirm or reject it (AC-E12). Everyone else sees the same rows read-only.
 */
export function availableActions(transfer, viewerId) {
  if (transfer.status === 'SETTLED') {
    return []
  }

  const isPayer = transfer.payerId === viewerId
  const isRecipient = transfer.recipientId === viewerId

  // A claim the payer has made can be taken back by them, whether or not the
  // recipient has answered it yet (AC-E16), so withdrawing is offered
  // wherever sentAt is set rather than only after a dispute.
  if (transfer.status === 'PENDING') {
    if (isRecipient) {
      return ['confirm', 'dispute']
    }

    return isPayer ? ['withdraw'] : []
  }

  if (isDisputed(transfer)) {
    // The recipient can close a dispute themselves once the money turns up
    // (AC-E15); they do not have to wait to be claimed at a second time.
    return isRecipient ? ['confirm'] : isPayer ? ['sent', 'withdraw'] : []
  }

  return isPayer ? ['sent'] : []
}

/**
 * After a dispute the payer is offered the same action again, because the
 * transfer has returned to proposed — but it is a second claim about the
 * same money, not a first one, and the button should not pretend otherwise.
 */
export function actionLabel(action, transfer) {
  if (action === 'confirm') {
    return 'Confirm received'
  }

  if (action === 'dispute') {
    return 'Not received'
  }

  // Named for what the payer is saying, not for the field it clears: the
  // money did not move. It does not cancel the debt, which is why it does
  // not read as anything like "cancel".
  if (action === 'withdraw') {
    return 'It did not go through'
  }

  return isDisputed(transfer) ? 'I have sent this again' : 'I have sent this'
}

/** "You pay Alice", "Bob pays you", "Bob pays Alice". */
export function describeParties(transfer, viewerId, members) {
  const payer = transfer.payerId === viewerId
    ? 'You'
    : memberLabel(members, transfer.payerId)

  const recipient = transfer.recipientId === viewerId
    ? 'you'
    : memberLabel(members, transfer.recipientId)

  return `${payer} ${payer === 'You' ? 'pay' : 'pays'} ${recipient}`
}

/**
 * netBalance is the expense ledger and outstandingBalance is what is left
 * after settlement, so the two disagree once anything has been settled.
 * Where they do, say so: "Paid $120.00 · Share $80.00" beside "Settled up"
 * otherwise reads as a contradiction rather than two different facts.
 */
export function describeSettledPortion(balance) {
  const ledger = Number(balance.netBalance ?? 0)
  const outstanding = Number(balance.outstandingBalance ?? 0)

  if (ledger === outstanding) {
    return null
  }

  return `${formatCurrency(Math.abs(ledger - outstanding))} settled`
}

/**
 * A transfer the payer marked as sent counts against the balances until the
 * recipient confirms it, so the figure beside it is deliberately unmoved
 * (AC-E8). This says so rather than leaving it looking like a mistake.
 */
export function describeTransferNote(transfer) {
  if (isDisputed(transfer)) {
    return 'Marked as sent, but the recipient says it has not arrived. Still counted in the balances.'
  }

  if (transfer.status === 'PENDING') {
    return 'Still counted in the balances until the recipient confirms it.'
  }

  return null
}
