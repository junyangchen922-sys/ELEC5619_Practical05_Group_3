import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { useSession } from '../auth/useSession'
import { getMembers, getTrip } from '../api/expensesApi'
import {
  confirmTransferReceived,
  disputeTransfer,
  getSettlement,
  markTransferSent,
  withdrawTransfer,
} from '../api/settlementApi'
import { describeBalance, memberLabel } from './expenseForm'
import {
  actionLabel,
  availableActions,
  describeParties,
  describeTransfer,
  describeTransferNote,
  formatCurrency,
} from './settlementFormat'
import { BudgetNavigation } from '../components/BudgetNavigation'
import { Breadcrumb } from '../components/DesignFlow'
import { MemberIdentity } from '../components/BudgetLedgerViews'
import { subscribeTripRefresh } from '../trips/tripRefresh'

export function SettlementPage() {
  const { tripId } = useParams()
  const navigate = useNavigate()
  const session = useSession()
  const viewerId = session.user?.id

  const [trip, setTrip] = useState(null)
  const [members, setMembers] = useState([])
  const [settlement, setSettlement] = useState(null)

  const [loading, setLoading] = useState(true)
  const [pageError, setPageError] = useState(null)
  const [busyTransferId, setBusyTransferId] = useState(null)
  const [feedback, setFeedback] = useState(null)
  const [refreshError, setRefreshError] = useState('')
  const [refreshing, setRefreshing] = useState(false)
  const scope = useRef(null)
  const request = useRef(0)
  const mutationPending = useRef(false)

  const handleRequestError = useCallback(
    (error) => {
      if (error.status === 401) {
        navigate('/login', { replace: true })
        return true
      }

      if (error.status === 403) {
        setPageError({
          title: 'Access denied',
          message: 'You do not have access to this trip.',
        })
        return true
      }

      if (error.status === 404) {
        setPageError({
          title: 'Trip not found',
          message: 'This trip does not exist or may have been removed.',
        })
        return true
      }

      return false
    },
    [navigate],
  )

  const loadSettlement = useCallback(async (force = false) => {
    const owner = scope.current
    if (!owner?.active || (mutationPending.current && !force)) return false
    const version = ++request.current
    const current = () => owner.active && scope.current === owner && version === request.current
    setRefreshing(true)
    try {
      const [tripResponse, memberList, response] = await Promise.all([
        getTrip(tripId), getMembers(tripId), getSettlement(tripId),
      ])
      if (!current()) return false
      setTrip(tripResponse.data)
      setMembers(memberList.data ?? [])
      setSettlement(response.data)
      owner.loaded = true
      setPageError(null)
      setRefreshError('')
      setLoading(false)
      return true
    } catch (error) {
      if (current()) throw error
      return false
    } finally {
      if (current()) setRefreshing(false)
    }
  }, [tripId])

  const refreshSettlement = useCallback(async () => {
    const owner = scope.current
    try { await loadSettlement() }
    catch (error) {
      if (!owner?.active || scope.current !== owner) return
      setLoading(false)
      if (handleRequestError(error)) return
      if (owner.loaded) setRefreshError('The latest balances could not be loaded. Refresh the figures before recording another transfer action.')
      else setPageError({ title: 'Unable to load the settlement', message: error.message || 'Please try again later.' })
    }
  }, [handleRequestError, loadSettlement])

  useEffect(() => {
    const owner = { active: true, loaded: false }
    scope.current = owner
    mutationPending.current = false
    setLoading(true)
    setPageError(null)
    setRefreshError('')
    setFeedback(null)
    setBusyTransferId(null)
    const stop = subscribeTripRefresh(refreshSettlement, { tripId, immediate: true })
    return () => { owner.active = false; stop() }
  }, [refreshSettlement, tripId])

  async function runAction(transfer, action) {
    if (mutationPending.current || refreshError) return
    const owner = scope.current
    const current = () => owner?.active && scope.current === owner
    mutationPending.current = true
    ++request.current
    setRefreshing(false)
    setFeedback(null)
    setBusyTransferId(transfer.id)
    const call = { sent: markTransferSent, confirm: confirmTransferReceived, dispute: disputeTransfer, withdraw: withdrawTransfer }[action]
    const done = {
      sent: 'Marked as sent. It stays in the balances until the recipient confirms it.',
      confirm: 'Confirmed. The amount has left the outstanding balances.',
      dispute: 'Recorded as not received. The amount stays outstanding.',
      withdraw: 'Claim withdrawn. The amount is still owed and can be settled another way.',
    }[action]

    try {
      try { await call(tripId, transfer.id) }
      catch (error) {
        if (!current()) return
        if (error.status === 401) { navigate('/login', { replace: true }); return }
        // These statuses concern a transfer, not whether the trip exists.
        if ([403, 404, 409].includes(error.status)) {
          try { await loadSettlement(true) }
          catch (reloadError) {
            if (!current()) return
            if (reloadError.status === 401) { navigate('/login', { replace: true }); return }
            setFeedback({ tone: 'error', message: 'The transfer could not be updated and the latest balances could not be loaded. Refresh this page before trying again.' })
            setRefreshError('The transfer list may be out of date. Retry refresh before recording another transfer action.')
            return
          }
        }
        if (!current()) return
        setFeedback({ tone: 'error', message: error.status === 404
          ? 'That transfer is no longer proposed — the balances have changed since this page loaded. The current ones are below.'
          : error.message || 'That could not be recorded.' })
        return
      }
      if (!current()) return
      // A successful write stays successful even if its follow-up GET fails.
      setFeedback({ tone: 'success', message: done })
      try { await loadSettlement(true) }
      catch (error) {
        if (!current()) return
        if (error.status === 401) { navigate('/login', { replace: true }); return }
        setRefreshError('Your transfer update was saved, but the latest balances could not be loaded. Retry refresh before recording another transfer action.')
      }
    } finally {
      if (current()) { mutationPending.current = false; setBusyTransferId(null) }
    }
  }

  if (loading) {
    return (
      <div className="settlement-page">
        <p className="status-message">Loading settlement...</p>
      </div>
    )
  }

  if (pageError) {
    return (
      <section className="trip-workspace money-page-error">
        <div className="trip-detail-error">
          <span className="trip-detail-error-icon" aria-hidden="true">
            !
          </span>
          <h1>{pageError.title}</h1>
          <p>{pageError.message}</p>
          <Link className="trip-back-button" to="/trips">
            Back to My Trips
          </Link>
        </div>
      </section>
    )
  }

  // A 401 navigates away without setting pageError, and the finally still
  // clears loading, so this renders once with no settlement behind it. The
  // route change unmounts first in practice; this does not depend on that.
  if (!settlement) {
    return null
  }

  const openTransfers = settlement.transfers.filter(
    (transfer) => transfer.status !== 'SETTLED',
  )
  const settledTransfers = settlement.transfers.filter(
    (transfer) => transfer.status === 'SETTLED',
  )

  return (
    <div className="settlement-page">
      <Breadcrumb trip={trip} label="Settle up" />

      <section className="settlement-header">
        <p className="eyebrow">Budget</p>
        <h1>Settle up</h1>
        <p>
          The fewest transfers that clear what everyone owes. The money moves
          outside this app, so both sides record what happened: the payer marks
          a transfer as sent, and the recipient confirms it arrived.
        </p>
      </section>

      <BudgetNavigation tripId={tripId} section="settlement" />

      {feedback && (
        <div className={`page-feedback page-feedback-${feedback.tone}`} role="status">
          {feedback.message}
        </div>
      )}

      <div className="money-refresh-row">
        {refreshError && <p role="alert">{refreshError}</p>}
        <button type="button" className="design-outline-action" onClick={refreshSettlement} disabled={refreshing || busyTransferId !== null}>
          {refreshing ? 'Refreshing…' : refreshError ? 'Retry refresh' : 'Refresh figures'}
        </button>
      </div>

      {settlement.nothingToSettle && (
        <div className="page-feedback settlement-empty-note" role="status">
          Nothing to settle — every member&apos;s balance is zero.
        </div>
      )}

      <section className="settlement-grid">
        <div className="settlement-panel">
          <div className="section-heading">
            <div>
              <h2>Who owes what</h2>
              <p>Each member&apos;s position once settled transfers are taken off.</p>
            </div>
          </div>

          <ul className="settlement-list">
            {settlement.members.map((member) => {
              const status = describeBalance(member.outstandingBalance)

              return (
                <li className="settlement-row" key={member.userId}>
                  <span className="settlement-row-name">
                    <MemberIdentity tripId={tripId} member={members.find(item => item.userId === member.userId)} name={member.displayName || memberLabel(members, member.userId)} />
                  </span>
                  <span className={`settlement-status settlement-tone-${status.tone}`}>
                    {status.label}
                  </span>
                </li>
              )
            })}
          </ul>
        </div>

        <div className="settlement-panel">
          <div className="section-heading">
            <div>
              <h2>Transfers to make</h2>
              <p>
                {openTransfers.length === 0
                  ? 'Nothing outstanding.'
                  : 'Pay outside the app, then record it here.'}
              </p>
            </div>
          </div>

          {openTransfers.length === 0 ? (
            <p className="status-message">No transfers are outstanding.</p>
          ) : (
            <ul className="settlement-list">
              {openTransfers.map((transfer) => {
                const status = describeTransfer(transfer)
                const actions = availableActions(transfer, viewerId)
                const note = describeTransferNote(transfer)

                return (
                  <li className="settlement-transfer" key={transfer.id}>
                    <div className="settlement-transfer-line">
                      <span className="settlement-row-name">
                        {describeParties(transfer, viewerId, members)}
                      </span>
                      <span className="settlement-amount">
                        {formatCurrency(transfer.amount)}
                      </span>
                      <span className={`settlement-status settlement-tone-${status.tone}`}>
                        {status.label}
                      </span>
                    </div>

                    {note && <p className="settlement-note">{note}</p>}

                    {actions.length > 0 && (
                      <div className="settlement-actions">
                        {actions.map((action) => (
                          <button
                            key={action}
                            type="button"
                            className={`settlement-action settlement-action-${action}`}
                            disabled={busyTransferId !== null || Boolean(refreshError)}
                            onClick={() => runAction(transfer, action)}
                          >
                            {actionLabel(action, transfer)}
                          </button>
                        ))}
                      </div>
                    )}
                  </li>
                )
              })}
            </ul>
          )}
        </div>

        {settledTransfers.length > 0 && (
          <div className="settlement-panel settlement-settled-panel">
            <div className="section-heading">
              <div>
                <h2>Already settled</h2>
                <p>Both sides have confirmed these.</p>
              </div>
            </div>

            <ul className="settlement-list">
              {settledTransfers.map((transfer) => (
                <li className="settlement-row" key={transfer.id}>
                  <span className="settlement-row-name">
                    {describeParties(transfer, viewerId, members)}
                  </span>
                  <span className="settlement-amount">
                    {formatCurrency(transfer.amount)}
                  </span>
                  <span className="settlement-status settlement-tone-settled">
                    Settled
                  </span>
                </li>
              ))}
            </ul>
          </div>
        )}
      </section>
    </div>
  )
}
