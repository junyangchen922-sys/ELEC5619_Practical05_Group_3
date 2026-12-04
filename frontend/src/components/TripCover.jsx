import { useAutomaticTripCover } from '../covers/useAutomaticTripCover'
import { useState } from 'react'
import { apiUrl } from '../api/httpClient'
import { ImageSquare } from '@phosphor-icons/react'

function coverUrl(trip) {
  return `${apiUrl(`/trips/${trip.id}/cover`)}?v=${encodeURIComponent(trip.coverRevision || '')}`
}

export function TripCover({ trip: originalTrip, className = '' }) {
  const { trip, status } = useAutomaticTripCover(originalTrip)
  const [failedUrl, setFailedUrl] = useState(null)
  const url = coverUrl(trip)
  return trip.hasCoverImage && failedUrl !== url
    ? <img className={className} src={url} alt="" crossOrigin="use-credentials" onError={() => setFailedUrl(url)} />
    : <div className={`${className} trip-cover-placeholder`}><ImageSquare size={40} aria-hidden="true" /><span role="status">{failedUrl === url ? 'Cover photo could not be loaded' : status === 'loading' ? 'Finding a destination photograph…' : status === 'error' ? 'Cover preparation failed — open the trip to retry' : 'No cover photo'}</span></div>
}

export function CoverPicker({ value, onChange, disabled, onBusyChange }) {
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  async function select(event) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    setError('')
    if (!['image/jpeg', 'image/png'].includes(file.type) || file.size > 2 * 1024 * 1024) {
      setError('Choose a JPEG or PNG image up to 2 MB.'); return
    }
    setBusy(true)
    onBusyChange?.(true)
    try {
      const result = await new Promise((resolve, reject) => {
        const reader = new FileReader()
        reader.onload = () => resolve(reader.result)
        reader.onerror = reject
        reader.readAsDataURL(file)
      })
      onChange(result)
    } catch { setError('Unable to read this image. Please choose it again.') }
    finally { setBusy(false); onBusyChange?.(false) }
  }
  return <div className="cover-picker">
    <label>Cover photo <span>(optional)</span><input type="file" accept="image/jpeg,image/png" disabled={disabled || busy} onChange={select} /></label>
    <p>JPEG or PNG, up to 2 MB. Landscape photos work best.</p>
    {busy && <p role="status">Reading image…</p>}
    {error && <p role="alert">{error}</p>}
    {value && <><img src={value} alt="Selected cover preview" /><button type="button" disabled={disabled} onClick={() => onChange(null)}>Remove selected photo</button></>}
  </div>
}
