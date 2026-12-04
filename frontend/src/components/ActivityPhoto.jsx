import { useState, useRef, useEffect } from 'react'
import { Camera, UploadSimple } from '@phosphor-icons/react'

export function ActivityPhotoPicker({ value, existingUrl, onChange, onBusyChange, disabled }) {
  const alive = useRef(true)
  const busyCallback = useRef(onBusyChange)
  useEffect(() => { const notify = busyCallback.current; alive.current = true; return () => { alive.current = false; notify(false) } }, [])
  const [error, setError] = useState('')
  const [reading, setReading] = useState(false)
  const preview = value === '' ? null : value || existingUrl
  async function select(event) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    setError('')
    if (!['image/jpeg', 'image/png'].includes(file.type) || file.size > 2 * 1024 * 1024) {
      setError('Choose a JPEG or PNG up to 2 MB.'); return
    }
    setReading(true); onBusyChange(true)
    try {
      const result = await new Promise((resolve, reject) => {
        const reader = new FileReader()
        reader.onload = () => resolve(reader.result)
        reader.onerror = reject
        reader.readAsDataURL(file)
      })
      if (alive.current) onChange(result)
    } catch { if (alive.current) setError('Unable to read this image. Please try another file.') }
    finally { if (alive.current) { setReading(false); onBusyChange(false) } }
  }
  return <div className="activity-photo-picker"><span>Activity photo <small>(optional)</small></span><div className="activity-photo-picker-body">
    {preview ? <img src={preview} alt="Activity photo preview" /> : <div className="activity-photo-empty"><Camera size={28} aria-hidden="true" /></div>}
    <div><label className="activity-upload-label"><UploadSimple size={18} />{preview ? 'Change photo' : 'Upload photo'}<input type="file" accept="image/jpeg,image/png" disabled={disabled || reading} onChange={select} /></label><p>JPEG or PNG · up to 2 MB</p>{preview && <button type="button" disabled={disabled || reading} onClick={() => onChange('')}>Remove photo</button>}{value !== null && existingUrl && <button type="button" disabled={disabled || reading} onClick={() => onChange(null)}>Keep original</button>}</div>
  </div>{reading && <p role="status">Reading image…</p>}{error && <p role="alert">{error}</p>}</div>
}
