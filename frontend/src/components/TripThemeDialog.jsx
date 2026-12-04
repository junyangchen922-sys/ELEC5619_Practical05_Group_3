import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { apiClient } from '../api/httpClient'
import { coverThemeStyle } from '../covers/useAutomaticTripCover'
import { manualTheme, THEME_PRESETS } from '../covers/manualTheme'
import { DesignDialog } from './DesignFlow'
import './TripThemeDialog.css'

export const TRIP_THEME_PREVIEW = 'trip-theme-preview'

export function TripThemeDialog({ trip, onClose, onSaved }) {
  const [original] = useState(() => ({ ...trip }))
  const [mode, setMode] = useState(trip.coverThemeMode === 'manual' ? 'manual' : 'automatic')
  const [background, setBackground] = useState(trip.coverTheme?.bg || THEME_PRESETS[0].background)
  const [touched, setTouched] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const submitting = useRef(false)
  const mounted = useRef(true)
  const selection = useMemo(() => {
    try { return { theme: manualTheme(background), error: '' } }
    catch (cause) { return { theme: null, error: cause.message } }
  }, [background])

  const preview = useCallback((theme, savedTrip) => window.dispatchEvent(new CustomEvent(TRIP_THEME_PREVIEW, {
    detail: { tripId: original.id, theme, ...(savedTrip ? { savedTrip } : {}) },
  })), [original.id])

  useEffect(() => {
    mounted.current = true
    return () => {
      mounted.current = false
      window.dispatchEvent(new CustomEvent(TRIP_THEME_PREVIEW, { detail: { tripId: original.id, theme: null } }))
    }
  }, [original.id])

  useEffect(() => {
    if (trip.owner) preview(touched && mode === 'manual' ? selection.theme : null)
  }, [mode, touched, selection.theme, trip.owner, preview])

  function selectBackground(value) {
    setMode('manual')
    setBackground(value)
    setTouched(true)
    setError('')
  }

  function close() {
    if (submitting.current) return
    preview(null)
    onClose()
  }

  async function save(event) {
    event.preventDefault()
    if (submitting.current || !trip.owner || !touched || (mode === 'manual' && !selection.theme)) return
    submitting.current = true
    setBusy(true)
    setError('')
    try {
      const result = await apiClient.put(`/trips/${original.id}/theme`, {
        mode,
        ...(mode === 'manual' ? { background: selection.theme.bg } : {}),
        expectedCoverRevision: original.coverRevision ?? null,
      })
      if (mounted.current) {
        preview(null, result.data)
        onSaved(result.data)
      }
    } catch (cause) {
      if (mounted.current) setError(cause.message || 'The theme could not be saved. Please try again.')
    } finally {
      submitting.current = false
      if (mounted.current) setBusy(false)
    }
  }

  if (!trip.owner) return null
  const sample = mode === 'manual' && selection.theme ? selection.theme : original.coverTheme
  return <DesignDialog title="Choose your trip colours" closeDisabled={busy} onClose={close}>
    <form className="trip-theme-form" onSubmit={save} aria-busy={busy}>
      <p className="quiet">Choose a palette or your own colour. Preview your changes, then save them for everyone on this trip.</p>
      <fieldset className="trip-theme-options" disabled={busy}>
        <legend>Colour palettes</legend>
        <div className="trip-theme-swatches">
          {THEME_PRESETS.map(preset => <button type="button" key={preset.background}
            className="trip-theme-swatch" aria-pressed={mode === 'manual' && selection.theme?.bg === preset.background}
            onClick={() => selectBackground(preset.background)}>
            <span className="trip-theme-chip" style={{ backgroundColor: preset.background }} aria-hidden="true" />
            <span>{preset.name}</span>
          </button>)}
        </div>
      </fieldset>
      <div className="trip-theme-custom">
        <label className="trip-theme-colour-input">Custom colour
          <input type="color" value={/^#[0-9a-f]{6}$/i.test(background) ? background : '#51443c'} disabled={busy} onChange={event => selectBackground(event.target.value)} aria-label="Choose a custom background colour" />
        </label>
        <label htmlFor="trip-theme-hex">Hex colour
          <input id="trip-theme-hex" type="text" value={background} maxLength={7} spellCheck={false} autoComplete="off" disabled={busy}
            aria-invalid={mode === 'manual' && !!selection.error} aria-describedby={mode === 'manual' && selection.error ? 'trip-theme-colour-error' : undefined}
            onChange={event => selectBackground(event.target.value)} placeholder="#51443c" />
        </label>
      </div>
      {mode === 'manual' && selection.error && <p id="trip-theme-colour-error" role="alert">{selection.error}</p>}
      <div className="trip-theme-sample" style={coverThemeStyle({ coverTheme: sample })} aria-label="Theme preview">
        <div className="trip-theme-sample-rail" aria-hidden="true">Trip<br />Planner.</div>
        <div className="trip-theme-sample-content"><small>Your next adventure</small><strong>{trip.name}</strong><span className="trip-theme-sample-button">Explore your trip ↗</span></div>
      </div>
      <div className="trip-theme-automatic">
        <button type="button" className="text-link" disabled={busy || !trip.hasCoverImage} aria-pressed={mode === 'automatic'}
          onClick={() => { setMode('automatic'); setTouched(true); setError('') }}>Use colours from the cover</button>
        <p className="quiet">{!trip.hasCoverImage ? 'Add a cover photo to use automatic colours.' : mode === 'automatic' && touched ? 'Cover colours will be recalculated when you save.' : 'A custom palette stays in place when you change the cover photo.'}</p>
      </div>
      {error && <p className="notice error" role="alert">{error}</p>}
      <div className="trip-theme-actions">
        <button type="button" className="btn secondary" disabled={busy} onClick={close}>Cancel</button>
        <button type="submit" className="btn primary" disabled={busy || !touched || (mode === 'manual' && !selection.theme)}>{busy ? 'Saving…' : 'Save theme'}</button>
      </div>
    </form>
  </DesignDialog>
}
