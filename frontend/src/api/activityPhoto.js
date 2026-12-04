export function activityPhotoUrl(tripId, activity) {
  const base = (import.meta.env.VITE_API_BASE_URL || '/api').replace(/\/$/, '')
  return `${base}/trips/${tripId}/activities/${activity.id}/photo?v=${activity.version}`
}
