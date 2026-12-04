import { apiClient, apiUrl } from './httpClient'

export async function uploadTripCover(tripId, dataUrl) {
  const blob = await (await fetch(dataUrl)).blob()
  const form = new FormData()
  form.append('file', blob, blob.type === 'image/png' ? 'cover.png' : 'cover.jpg')
  return apiClient.post(`/trips/${tripId}/cover`, form)
}

// An idempotent repair: members may fill missing cover/theme data, never replace it.
export async function ensureTripCover(tripId) {
  return apiClient.post(`/trips/${tripId}/cover/ensure`)
}

export async function prepareTripCover(tripId) {
  return apiClient.post(`/trips/${tripId}/cover/generate`)
}

export async function waitForTripCover(trip) {
  if (!trip.hasCoverImage || !trip.coverTheme?.bg) throw new Error('The cover and theme are not ready. Please retry.')
  await new Promise((resolve, reject) => {
    const image = new Image()
    const timer = setTimeout(() => { image.onload = image.onerror = null; reject(new Error('The cover is taking too long to load. Please retry.')) }, 15000)
    image.crossOrigin = 'use-credentials'
    image.onload = () => { clearTimeout(timer); resolve() }
    image.onerror = () => { clearTimeout(timer); reject(new Error('The cover was saved but could not be loaded. Please retry.')) }
    image.src = `${apiUrl(`/trips/${trip.id}/cover`)}?v=${encodeURIComponent(trip.coverRevision || '')}`
  })
}
