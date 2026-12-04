import { useEffect, useRef, useState } from 'react'
import { ImageSquare, X } from '@phosphor-icons/react'
import { apiClient } from '../api/httpClient'
import { AlbumDialog } from './AlbumDialog'
import { MAX_BATCH, tripDays, validatePhoto } from './albumState'

export function AlbumUploadDialog({ trip, initialDay, onUploaded, onClose }) {
  const [files, setFiles] = useState([])
  const [date, setDate] = useState(initialDay === 'all' || initialDay === 'undated' ? '' : initialDay)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [progress, setProgress] = useState('')
  const [dragging, setDragging] = useState(false)
  const sequence = useRef(0)
  const inputRef = useRef(null)
  const urls = useRef(new Map())
  const running = useRef(false)
  const alive = useRef(true)
  useEffect(() => { alive.current = true; const current = urls.current; return () => { alive.current = false; current.forEach(URL.revokeObjectURL); current.clear() } }, [])
  const days = tripDays(trip)

  function select(selected) {
    if (running.current) return
    const errors = []
    const additions = []
    const keys = new Set(files.map(item => item.key))
    for (const file of Array.from(selected)) {
      const invalid = validatePhoto(file)
      if (invalid) { errors.push(`${file.name}: ${invalid}`); continue }
      const key = `${file.name}:${file.size}:${file.lastModified}`
      if (keys.has(key)) continue
      if (files.length + additions.length >= MAX_BATCH) { errors.push(`Choose up to ${MAX_BATCH} photos at a time.`); break }
      keys.add(key)
      const id = ++sequence.current
      const url = URL.createObjectURL(file)
      urls.current.set(id, url)
      additions.push({ id, key, file, url, caption: file.name.replace(/\.[^.]+$/, '').slice(0, 150) })
    }
    setFiles(current => [...current, ...additions])
    setError(errors.join(' '))
  }
  function remove(id) {
    URL.revokeObjectURL(urls.current.get(id)); urls.current.delete(id)
    setFiles(current => current.filter(item => item.id !== id))
  }
  async function upload() {
    if (running.current || !files.length) return
    running.current = true; setBusy(true); setError('')
    let uploaded = 0
    try {
      for (const item of files) {
        if (!alive.current) return
        setProgress(`Uploading ${uploaded + 1} of ${files.length}…`)
        const body = new FormData()
        body.append('file', item.file)
        body.append('caption', item.caption.trim())
        if (date) body.append('photoDate', date)
        const result = await apiClient.post(`/trips/${trip.id}/album`, body)
        if (!alive.current) return
        onUploaded(result.data)
        remove(item.id)
        uploaded++
      }
      onClose(uploaded)
    } catch (err) {
      if (alive.current) setError(`${uploaded ? `${uploaded} photo(s) saved. ` : ''}${err.message || 'Upload failed.'} Remaining photos are still selected. If the connection was lost, close this window and refresh the album before retrying to avoid duplicates.`)
    } finally {
      running.current = false
      if (alive.current) { setBusy(false); setProgress('') }
    }
  }
  return <AlbumDialog title="Upload photos" className="album-upload-dialog" busy={busy} onClose={() => onClose(0)}>
    <p className="album-dialog-subtitle">Add a few moments to {trip.name}.</p>
    <div className={`album-dropzone${dragging ? ' is-dragging' : ''}`}
      onDragOver={e => { e.preventDefault(); if (!busy) setDragging(true) }}
      onDragLeave={() => setDragging(false)} onDrop={e => { e.preventDefault(); setDragging(false); select(e.dataTransfer.files) }}>
      <ImageSquare size={48} weight="light" aria-hidden="true" />
      <p>Drop photos here or <button type="button" className="album-text-button" disabled={busy} onClick={() => inputRef.current.click()}>Browse files</button></p>
      <small>JPG or PNG · Up to 2 MB each · {MAX_BATCH} at a time</small>
      <input ref={inputRef} type="file" accept="image/jpeg,image/png" multiple hidden disabled={busy} onChange={e => { select(e.target.files); e.target.value = '' }} />
    </div>
    {error && <p className="album-error" role="alert">{error}</p>}
    {!!files.length && <section className="album-selection"><h3>{files.length} {files.length === 1 ? 'photo' : 'photos'} selected</h3>
      <div className="album-selected-grid">{files.map(item => <div key={item.id}>
        <div className="album-selected-image"><img src={item.url} alt={item.file.name} /><button type="button" className="album-icon-button" disabled={busy} aria-label={`Remove ${item.file.name}`} onClick={() => remove(item.id)}><X size={18} /></button></div>
        <small title={item.file.name}>{item.file.name}</small>
        <input className="album-caption-input" aria-label={`Title for ${item.file.name}`} maxLength={150} placeholder="Photo title (optional)" value={item.caption} disabled={busy} onChange={e => setFiles(current => current.map(f => f.id === item.id ? { ...f, caption: e.target.value } : f))} />
      </div>)}</div>
    </section>}
    <label className="album-day-field">Day
      {days.length ? <select value={date} disabled={busy} onChange={e => setDate(e.target.value)}><option value="">No day selected</option>{days.map(day => <option key={day.date} value={day.date}>{day.label} · {new Date(`${day.date}T12:00:00`).toLocaleDateString('en-AU', { day: 'numeric', month: 'short', year: 'numeric' })}</option>)}</select>
        : <input type="date" min={trip.startDate} max={trip.endDate} value={date} disabled={busy} onChange={e => setDate(e.target.value)} />}
    </label>
    <p role="status" className="album-progress">{progress}</p>
    <footer><small>Shared with everyone in this trip.</small><div><button type="button" className="album-secondary" disabled={busy} onClick={() => onClose(0)}>Cancel</button><button type="button" className="album-primary" disabled={busy || !files.length || !!date && (date < trip.startDate || date > trip.endDate)} onClick={upload}>{busy ? 'Uploading…' : `Upload${files.length ? ` ${files.length}` : ''} ${files.length === 1 ? 'photo' : 'photos'}`}</button></div></footer>
  </AlbumDialog>
}
