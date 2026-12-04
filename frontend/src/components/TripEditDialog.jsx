import { useEffect, useRef, useState } from 'react'
import { apiClient } from '../api/httpClient'
import { DesignDialog } from './DesignFlow'
import './TripEditDialog.css'

export function TripEditDialog({ trip, onClose, onSaved }) {
  // Keep the snapshot that the owner started editing. A background refresh must
  // not silently replace either the draft or its optimistic-concurrency values.
  const [original] = useState(() => ({ ...trip }))
  const [form, setForm] = useState(() => ({ name: trip.name, startDate: trip.startDate, endDate: trip.endDate }))
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const mounted = useRef(true)
  const submitting = useRef(false)
  useEffect(() => { mounted.current = true; return () => { mounted.current = false } }, [])

  const changed = form.name.trim() !== original.name || form.startDate !== original.startDate || form.endDate !== original.endDate
  const shift = Math.round((Date.parse(`${form.startDate}T00:00:00Z`) - Date.parse(`${original.startDate}T00:00:00Z`)) / 86400000)
  const change = event => setForm(current => ({ ...current, [event.target.name]: event.target.value }))

  async function save(event) {
    event.preventDefault()
    if (submitting.current) return
    const name = form.name.trim()
    if (!name || name.length > 150) { setError('Enter a trip name between 1 and 150 characters.'); return }
    if (!form.startDate || !form.endDate || form.endDate < form.startDate) { setError('Choose an end date on or after the start date.'); return }
    if (!changed) return
    submitting.current = true
    setBusy(true)
    setError('')
    try {
      const result = await apiClient.put(`/trips/${original.id}`, {
        name,
        startDate: form.startDate,
        endDate: form.endDate,
        expectedName: original.name,
        expectedStartDate: original.startDate,
        expectedEndDate: original.endDate,
      })
      if (mounted.current) onSaved(result.data)
    } catch (cause) {
      if (mounted.current) setError(cause.message || 'Trip details could not be saved. Please try again.')
    } finally {
      submitting.current = false
      if (mounted.current) setBusy(false)
    }
  }

  return <DesignDialog title="Edit trip details" closeDisabled={busy} onClose={() => { if (!submitting.current) onClose() }}>
    <form className="trip-edit-form" onSubmit={save} aria-busy={busy}>
      <label htmlFor="trip-edit-name">Trip name
        <input id="trip-edit-name" name="name" value={form.name} onChange={change} maxLength={150} required disabled={busy} autoFocus />
      </label>
      <div className="trip-edit-dates">
        <label htmlFor="trip-edit-start">Start date
          <input id="trip-edit-start" name="startDate" type="date" aria-describedby="trip-edit-date-help" value={form.startDate} onChange={change} required disabled={busy} />
        </label>
        <label htmlFor="trip-edit-end">End date
          <input id="trip-edit-end" name="endDate" type="date" aria-describedby="trip-edit-date-help" value={form.endDate} onChange={change} min={form.startDate} required disabled={busy} />
        </label>
      </div>
      <div className="trip-edit-guidance quiet" id="trip-edit-date-help">
        <p>Changing the start date moves every activity by the same number of days. Activity times stay unchanged.</p>
        {Number.isFinite(shift) && shift !== 0 && <p role="status">Activities will move {Math.abs(shift)} {Math.abs(shift) === 1 ? 'day' : 'days'} {shift > 0 ? 'later' : 'earlier'}.</p>}
        <p>If any activity would fall after the new end date, adjust it in the itinerary before shortening your trip.</p>
        <p>Album photo dates stay unchanged and must remain within the trip dates.</p>
      </div>
      {error && <p className="notice error" role="alert">{error}</p>}
      <div className="trip-edit-actions">
        <button type="button" className="btn secondary" disabled={busy} onClick={onClose}>Cancel</button>
        <button type="submit" className="btn primary" disabled={busy || !changed}>{busy ? 'Saving…' : 'Save changes'}</button>
      </div>
    </form>
  </DesignDialog>
}
