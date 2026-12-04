export const MAX_PHOTO_BYTES = 2 * 1024 * 1024
export const MAX_BATCH = 10

export function validatePhoto(file) {
  if (!['image/jpeg', 'image/png'].includes(file.type)) return 'Choose a JPG or PNG image.'
  if (!file.size || file.size > MAX_PHOTO_BYTES) return 'Each photo must be nonempty and no larger than 2 MB.'
  return ''
}

export function tripDays(trip) {
  const start = Date.parse(`${trip?.startDate}T00:00:00Z`)
  const end = Date.parse(`${trip?.endDate}T00:00:00Z`)
  const count = Math.round((end - start) / 86400000) + 1
  if (!Number.isFinite(count) || count < 1 || count > 366) return []
  return Array.from({ length: count }, (_, i) => ({
    date: new Date(start + i * 86400000).toISOString().slice(0, 10), label: `Day ${i + 1}`,
  }))
}

export function dayLabel(trip, date) {
  if (!date) return 'No day selected'
  const index = Math.round((Date.parse(`${date}T00:00:00Z`) - Date.parse(`${trip?.startDate}T00:00:00Z`)) / 86400000)
  return Number.isFinite(index) && date >= trip.startDate && date <= trip.endDate ? `Day ${index + 1}` : date
}

export function filterPhotos(photos, day, author) {
  return photos.filter(photo => (day === 'all' || (day === 'undated' ? !photo.photoDate : photo.photoDate === day)) &&
    (author === 'all' || String(photo.uploadedBy) === author))
}

// A successful mutation invalidates any older list response. A failed refresh
// retains the last good list and exposes an error rather than pretending it is empty.
export function createAlbumStore(client, tripId) {
  let revision = 0
  let state = { photos: [], loading: true, error: '', loaded: false }
  const listeners = new Set()
  const publish = next => { state = { ...state, ...next }; listeners.forEach(fn => fn()) }
  return {
    getSnapshot: () => state,
    subscribe: fn => { listeners.add(fn); return () => listeners.delete(fn) },
    invalidate: () => { revision++ },
    async load() {
      const request = ++revision
      publish({ loading: true, error: '' })
      try {
        const result = await client.get(`/trips/${tripId}/album`, { cache: 'no-store' })
        if (!Array.isArray(result?.data)) throw new Error('The album response could not be read.')
        if (request === revision) publish({ photos: result.data, loading: false, loaded: true })
      } catch (error) {
        if (request === revision) publish({ loading: false, error: error.message || 'Unable to load this album.' })
      }
    },
    add(photo) {
      revision++
      publish({ photos: [photo, ...state.photos.filter(p => p.id !== photo.id)], loading: false, loaded: true, error: '' })
    },
    remove(id) {
      revision++
      publish({ photos: state.photos.filter(p => p.id !== id), loading: false, error: '' })
    },
  }
}
