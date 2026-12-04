import { useEffect, useState } from 'react'
import { useSession } from '../auth/useSession'
import { ensureTripCover } from '../api/tripCover'

const jobs = new Map()
let queue = Promise.resolve()
export const COVER_READY = 'trip-cover-ready'
export const COVER_THEME_VERSION = 2
const colors = ['bg', 'deep', 'soft', 'accent']
export function coverIdentityKey(trip) {
  const place = trip?.destinationLocation
  return JSON.stringify([trip?.id, trip?.destination, place?.providerId, place?.latitude, place?.longitude, trip?.coverRevision])
}
export function coverEventMatches(trip, event) {
  return event?.coverOrigin === coverIdentityKey(trip)
}
export function coverIsReady(trip) {
  return !!trip?.hasCoverImage && trip.coverThemeVersion >= COVER_THEME_VERSION && colors.every(key => /^#[0-9a-f]{6}$/i.test(trip.coverTheme?.[key] || ''))
}
export function coverFields(trip) {
  return Object.fromEntries(['hasCoverImage', 'coverTheme', 'coverThemeMode', 'coverThemeVersion', 'coverRevision', 'coverCredit', 'coverCreditUrl'].map(key => [key, trip[key]]))
}
export function coverThemeStyle(trip) {
  const theme = trip?.coverTheme || {}
  const result = Object.fromEntries(colors.filter(key => /^#[0-9a-f]{6}$/i.test(theme[key] || '')).map(key => ['--' + key, theme[key]]))
  if (result['--bg']) result['--bg-rgb'] = [1, 3, 5].map(offset => parseInt(result['--bg'].slice(offset, offset + 2), 16)).join(',')
  return result
}
// Share work across the layout, list and image, including StrictMode remounts.
// Serial requests avoid hitting the provider once per card at the same instant.
function prepareOnce(key, trip, retry) {
  const existing = jobs.get(key)
  if (existing && !(retry && existing.failed)) return existing.promise
  const job = { failed: false }
  job.promise = queue.catch(() => {}).then(async () => {
    const response = await ensureTripCover(trip.id)
    if (!coverIsReady(response.data)) throw new Error('The photograph or theme is not ready. Please retry.')
    window.dispatchEvent(new CustomEvent(COVER_READY, { detail: { ...response.data, coverOrigin: coverIdentityKey(trip) } }))
    return response.data
  }).catch(error => { job.failed = true; throw error })
  queue = job.promise.catch(() => {})
  jobs.set(key, job)
  return job.promise
}
export function useAutomaticTripCover(trip) {
  const session = useSession()
  const userId = session.user?.id
  const key = `${userId || 'anonymous'}:${coverIdentityKey(trip)}`
  const [state, setState] = useState(null)
  const [retryCount, setRetryCount] = useState(0)
  const canPrepare = session.status === 'authenticated' && !!trip?.id
  const ready = coverIsReady(trip)
  useEffect(() => {
    let active = true
    const receive = event => {
      if (coverEventMatches(trip, event.detail)) {
        setState({ key, status: 'ready', trip: event.detail, error: '' })
      }
    }
    window.addEventListener(COVER_READY, receive)
    if (canPrepare && !ready) {
      setState({ key, status: 'loading', error: '' })
      prepareOnce(key, trip, retryCount > 0).then(result => {
        if (active) setState({ key, status: 'ready', trip: result, error: '' })
      }).catch(error => {
        if (active) setState({ key, status: 'error', error: error.message || 'The destination photograph could not be prepared.' })
      })
    }
    return () => { active = false; window.removeEventListener(COVER_READY, receive) }
  }, [key, canPrepare, ready, retryCount]) // key represents the identity/revision, not each render's DTO object
  const current = state?.key === key ? state : null
  const updated = !ready && current?.trip ? { ...trip, ...coverFields(current.trip) } : trip
  return { trip: updated, status: ready ? 'ready' : current?.status || (canPrepare ? 'loading' : 'idle'), error: current?.error || '', retry: () => setRetryCount(value => value + 1) }
}
