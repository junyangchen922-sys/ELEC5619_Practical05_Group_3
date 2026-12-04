import { useEffect, useRef, useState } from 'react'
import { apiClient } from '../api/httpClient'
import { DesignDialog } from './DesignFlow'
import './DeleteTripDialog.css'

export function DeleteTripDialog({ trip, onClose, onDeleted }) {
  // Confirm the name the owner actually saw, even if a background refresh
  // brings in a newer trip. The server rejects a name changed elsewhere.
  const [original] = useState(() => ({ ...trip }))
  const [confirmationName, setConfirmationName] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [needsReload, setNeedsReload] = useState(false)
  const submitting = useRef(false)
  const mounted = useRef(true)
  useEffect(() => { mounted.current = true; return () => { mounted.current = false } }, [])

  const confirmed = !!original.name && confirmationName === original.name
  function close() {
    if (!submitting.current) onClose()
  }

  async function remove(event) {
    event.preventDefault()
    if (submitting.current || !trip.owner || !original.owner || needsReload) return
    if (!confirmed) {
      setError('Type the trip name exactly as shown to confirm deletion.')
      return
    }
    submitting.current = true
    setBusy(true)
    setError('')
    try {
      await apiClient.delete(`/trips/${original.id}`, { body: { confirmationName } })
      if (mounted.current) onDeleted(original)
    } catch (cause) {
      if (mounted.current) {
        if (cause.status === 409) {
          setNeedsReload(true)
          setError('The trip name has changed. Close this dialog and reload the trip before trying again.')
        } else if (cause.status === 403) {
          setError('Only the trip owner can delete this trip. You no longer have permission to delete it.')
        } else if (cause.status === 404) {
          setError('This trip is no longer available. It may already have been deleted. Close this dialog and return to My trips.')
        } else {
          setError(cause.message || 'The trip could not be deleted. Please try again.')
        }
      }
    } finally {
      submitting.current = false
      if (mounted.current) setBusy(false)
    }
  }

  if (!trip.owner) return null
  return <DesignDialog title="Delete trip?" onClose={close} closeDisabled={busy}>
    <form className="trip-delete-form" onSubmit={remove} aria-busy={busy}>
      <div className="trip-delete-warning" id="trip-delete-warning">
        <p>This permanently deletes <strong>“{original.name}”</strong> for everyone in the group, including all activities, members, photos, invitations, budgets, expenses and settlement records.</p>
        <p><strong>This cannot be undone.</strong></p>
      </div>
      <label htmlFor="trip-delete-name">Type the trip name to confirm
        <span className="trip-delete-name" id="trip-delete-name-help">{original.name}</span>
        <input id="trip-delete-name" name="confirmationName" value={confirmationName}
          onChange={event => { setConfirmationName(event.target.value); if (!needsReload) setError('') }}
          aria-describedby="trip-delete-warning trip-delete-name-help" autoComplete="off" spellCheck={false}
          required disabled={busy || needsReload} autoFocus />
      </label>
      {error && <p className="notice error" role="alert">{error}</p>}
      <div className="trip-delete-actions">
        <button type="button" className="btn secondary" disabled={busy} onClick={close}>Cancel</button>
        <button type="submit" className="btn trip-delete-confirm" disabled={!confirmed || busy || needsReload}>{busy ? 'Deleting…' : 'Delete trip permanently'}</button>
      </div>
    </form>
  </DesignDialog>
}
