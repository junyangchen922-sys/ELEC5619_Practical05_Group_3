import { Copy } from '@phosphor-icons/react'
import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { apiClient } from '../api/httpClient'
import './MemberUi.css'

export function TripInvitationPanel({ tripId, owner, onBusyChange }) {
  const navigate = useNavigate()
  const [invitation, setInvitation] = useState(null)
  const [busy, setBusy] = useState('')
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const [confirmRevoke, setConfirmRevoke] = useState(false)
  const active = useRef(false)
  const pending = useRef(false)
  useEffect(() => {
    active.current = true
    return () => { active.current = false }
  }, [])

  useEffect(() => { onBusyChange?.(Boolean(busy)) }, [busy, onBusyChange])

  const link = invitation
    ? new URL(`/invitations/${encodeURIComponent(invitation.token)}`, window.location.origin).href
    : ''

  async function perform(action, operation) {
    if (pending.current) return
    pending.current = true
    setBusy(action)
    setError('')
    setMessage('')
    try {
      await operation()
    } catch (err) {
      if (!active.current) return
      if (err.status === 401) {
        navigate('/login', { replace: true, state: { redirectTo: `/trips/${tripId}` } })
      } else {
        setError(err.message || 'Unable to update invitation. Please try again.')
      }
    } finally {
      pending.current = false
      if (active.current) setBusy('')
    }
  }

  function getInvitation() {
    perform('invite', async () => {
      const response = await apiClient.post(`/trips/${tripId}/invitations`)
      if (!response?.data?.token || !response.data.id) throw new Error('Invalid invitation response. Please try again.')
      if (!active.current) return
      setInvitation(response.data)
      setConfirmRevoke(false)
      setMessage('Invitation link ready. Anyone with this link can join after signing in.')
    })
  }

  function copyLink() {
    perform('copy', async () => {
      try {
        await navigator.clipboard.writeText(link)
      } catch {
        throw new Error('Unable to copy automatically. Select the invitation link and copy it manually.')
      }
      if (active.current) setMessage('Invitation link copied.')
    })
  }

  function revokeInvitation() {
    perform('revoke', async () => {
      await apiClient.delete(`/trips/${tripId}/invitations/${invitation.id}`)
      if (!active.current) return
      setInvitation(null)
      setConfirmRevoke(false)
      setMessage('Invitation revoked. The old link can no longer be used to join. Existing members are unaffected.')
    })
  }

  return (
    <section className="trip-invitation-panel" aria-labelledby="invite-heading" aria-busy={Boolean(busy)}>
      <h2 id="invite-heading">Invite your people</h2>
      <p>Share a link to let friends preview and join this trip.</p>
      {!invitation ? (
        <button type="button" className="btn primary" disabled={Boolean(busy)} onClick={getInvitation}>
          {busy === 'invite' ? 'Getting invitation…' : 'Get invitation link'}
        </button>
      ) : (
        <>
          <label htmlFor="trip-invitation-link">Invitation link</label>
          <div className="invitation-link-field"><input id="trip-invitation-link" value={link} readOnly onFocus={event => event.target.select()} /></div>
          <div className="trip-invitation-actions">
            <button type="button" className="btn primary" disabled={Boolean(busy)} onClick={copyLink}>
              <Copy size={20} />{busy === 'copy' ? 'Copying…' : 'Copy invite link'}
            </button>
            {owner && !confirmRevoke && (
              <button type="button" className="btn member-danger invitation-danger" disabled={Boolean(busy)} onClick={() => setConfirmRevoke(true)}>Revoke link</button>
            )}
          </div>
          {owner && confirmRevoke && (
            <div className="invitation-confirm">
              <p>Revoke this shared link for everyone? Existing members will stay in the trip.</p>
              <div className="trip-invitation-actions">
                <button type="button" className="btn member-danger invitation-danger" disabled={Boolean(busy)} onClick={revokeInvitation}>
                  {busy === 'revoke' ? 'Revoking…' : 'Confirm revoke'}
                </button>
                <button type="button" className="btn secondary" disabled={Boolean(busy)} onClick={() => setConfirmRevoke(false)}>Cancel</button>
              </div>
            </div>
          )}
          {!owner && <p>Only the trip owner can revoke this link.</p>}
        </>
      )}
      <p className="invitation-sharing-note">Only share with the people you want to join.</p>
      {error && <p role="alert" className="invitation-error">{error}</p>}
      {message && <p role="status">{message}</p>}
    </section>
  )
}
