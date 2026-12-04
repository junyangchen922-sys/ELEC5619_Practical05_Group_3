import { useEffect, useRef, useState } from 'react'
import { apiClient } from '../api/httpClient'
import { DestinationInput } from './DestinationInput'

export function TripDestinationPicker({ trip, onSaved, onBusyChange }) {
  const [open, setOpen] = useState(false)
  const [value, setValue] = useState(trip.destination)
  const [selected, setSelected] = useState(null)
  const [busy, setBusy] = useState(false)
  const [saved, setSaved] = useState(false)
  const [error, setError] = useState('')
  const pending = useRef(false)
  const mounted = useRef(false)
  useEffect(() => {
    mounted.current = true
    return () => { mounted.current = false; onBusyChange?.(false) }
  }, [onBusyChange])

  async function save(refreshOnly = false) {
    if ((!refreshOnly && !selected) || pending.current) return
    pending.current = true
    setBusy(true)
    onBusyChange?.(true)
    setError('')
    let destinationSaved = saved || refreshOnly
    try {
      if (!destinationSaved) {
        await apiClient.put(`/trips/${trip.id}/destination`, selected)
        destinationSaved = true
        if (!mounted.current) return
        setSaved(true)
      }
      // Refresh cover metadata too: a destination change may clear an automatic cover.
      const response = await apiClient.get(`/trips/${trip.id}`)
      if (!mounted.current) return
      onSaved(response.data)
      setOpen(false)
    } catch (cause) {
      if (mounted.current) setError(destinationSaved
        ? 'Destination saved, but the updated trip could not load. Retry loading the trip.'
        : cause.message || 'Could not save the destination.')
    } finally {
      pending.current = false
      if (mounted.current) { setBusy(false); onBusyChange?.(false) }
    }
  }
  return <div className="trip-destination-picker">
    {!trip.destinationLocation && <p>This trip has no confirmed city location. Choose its state/province and country before generating a draft.</p>}
    <button type="button" className="detail-secondary" disabled={busy || saved} onClick={() => setOpen(!open)} aria-expanded={open}>
      {trip.destinationLocation ? 'Change destination' : 'Confirm destination'}
    </button>
    {open && <div>
      <fieldset disabled={busy || saved} style={{ border: 0, padding: 0, margin: 0 }}>
        <DestinationInput value={value} onChange={text => { setValue(text); setSelected(null) }} onSelect={setSelected} />
      </fieldset>
      <p>Existing activities stay unchanged. Generate a fresh preview after changing the destination.</p>
      {error && <p role="alert">{error}</p>}
      {saved ? <button type="button" className="trips-primary" disabled={busy} onClick={() => save(true)}>{busy ? 'Loading…' : 'Reload saved trip'}</button>
        : <button type="button" className="trips-primary" disabled={busy || !selected} onClick={() => save()}>{busy ? 'Saving…' : 'Save destination'}</button>}
    </div>}
  </div>
}
