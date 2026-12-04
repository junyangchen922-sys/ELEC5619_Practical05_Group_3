import './MemberUi.css'
import { notifyTripUpdated } from '../trips/tripRefresh'
import { useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { apiClient } from '../api/httpClient'
import { formatCurrency } from '../pages/expenseForm'

export function LeaveTripPanel({ tripId }) {
  const navigate = useNavigate()
  const pending = useRef(false)
  const [busy, setBusy] = useState(false)
  const [balance, setBalance] = useState(null)
  const [error, setError] = useState('')
  const hasBalance = balance !== null && Number(balance) !== 0

  async function run(operation) {
    if (pending.current) return
    pending.current = true
    setBusy(true)
    setError('')
    try {
      await operation()
    } catch (err) {
      if (err.status === 401) {
        navigate('/login', { replace: true, state: { redirectTo: `/trips/${tripId}` } })
        return
      }
      setBalance(null)
      if (err.status === 404) {
        navigate('/trips', { replace: true, state: {
          membershipMessage: err.message || 'This trip is no longer available to you.',
        } })
        return
      }
      setError(err.message || 'Unable to leave this trip. Please try again.')
    } finally {
      pending.current = false
      setBusy(false)
    }
  }

  function preview() {
    run(async () => {
      const result = await apiClient.get(`/trips/${tripId}/membership/leave-preview`)
      const nextBalance = result.data?.outstandingBalance
      if (nextBalance == null || !Number.isFinite(Number(nextBalance))) {
        throw new Error('Unable to load your balance. Please try again.')
      }
      setBalance(nextBalance)
    })
  }

  function confirm() {
    // The balance came from the preview and may be stale; the server
    // recomputes it and refuses a departure that is no longer settled.
    if (hasBalance) {
      return
    }
    run(async () => {
      await apiClient.delete(`/trips/${tripId}/membership`)
      notifyTripUpdated(tripId)
      navigate('/trips', { replace: true, state: { membershipMessage: 'You have left the trip. Your historical records stay with the group.' } })
    })
  }

  return (
    <section className="leave-trip-panel" aria-labelledby="leave-trip-heading" aria-busy={busy}>
      <div>
        <h2 id="leave-trip-heading">Leave this trip</h2>
        <p>You will lose access to this trip. Your activities and expense records will stay with the group.</p>
      </div>
      {balance === null && (
        <button type="button" className="btn member-danger" onClick={preview} disabled={busy}>{busy ? 'Checking balance...' : 'Leave trip'}</button>
      )}
      {balance !== null && (
        <div className="leave-trip-confirmation" role="group" aria-labelledby="leave-confirm-title">
          <h3 id="leave-confirm-title">{hasBalance ? 'Settle up before you leave' : 'Are you sure you want to leave?'}</h3>
          {hasBalance ? (
            <p>You {Number(balance) > 0 ? 'are owed' : 'owe'} <strong>{formatCurrency(Math.abs(Number(balance)))}</strong>.
              {' '}You can leave once this is settled — clear it in Settle up, then come back here.</p>
          ) : <p>You have no outstanding net balance.</p>}
          <p>You can rejoin later using a valid invitation link.</p>
          <div className="leave-trip-actions">
            <button type="button" className="btn secondary" disabled={busy} onClick={() => { setBalance(null); setError('') }}>Cancel</button>
            <button type="button" className="btn member-danger leave-trip-confirm" disabled={busy || hasBalance} onClick={confirm}>
              {busy ? 'Leaving...' : 'Confirm leave'}
            </button>
          </div>
        </div>
      )}
      {error && <p className="leave-trip-error" role="alert">{error}</p>}
    </section>
  )
}
