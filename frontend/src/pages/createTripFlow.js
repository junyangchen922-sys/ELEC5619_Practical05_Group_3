// The checkpoint is published before any cover I/O. Retry only that checkpoint.
export async function createTripWithCover({ create, uploadCover, prepareCover, payload, cover, previousTrip, onCreated }) {
  const trip = previousTrip || (await create(payload)).data
  if (!trip?.id) throw new Error('The server did not return a trip ID. Check My Trips before trying again.')
  onCreated?.(trip)
  try {
    const response = cover ? await uploadCover(trip.id, cover) : prepareCover ? await prepareCover(trip.id) : null
    return { trip: response?.data || trip, coverUploadError: '' }
  } catch(error) {
    return { trip, coverUploadError: `Trip created, but the cover is not ready: ${error.message || 'Please retry.'}` }
  }
}
