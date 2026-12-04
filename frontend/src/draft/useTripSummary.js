import { useEffect, useState } from 'react'
import { apiClient } from '../api/httpClient'
import { subscribeTripRefresh } from '../trips/tripRefresh'

/**
 * The trip itself, for the panel to say what it is drafting for (AC-D15).
 *
 * Fetched here rather than passed in because the itinerary page that mounts
 * the panel does not otherwise need the trip, and a prop it only forwards
 * would make every caller of the panel load one.
 *
 * A failure is silent on purpose. Not being able to say which trip this is
 * does not stop a member drafting for it, and a second error message beside
 * the itinerary for something the member did not ask for would cost more than
 * the line it replaces.
 */
export function useTripSummary(tripId) {
  const [trip, setTrip] = useState(null)

  useEffect(() => {
    let current = true

    const refresh = async () => {
      try {
        const result = await apiClient.get(`/trips/${tripId}`)
        if (current) setTrip(result.data ?? null)
      } catch {
        // Keep the last known context during a transient background failure.
      }
    }
    const stop = subscribeTripRefresh(refresh, { tripId, immediate: true })

    // A trip change gives this hook a new effect, and the one in flight must
    // not write the previous trip's details underneath the new one.
    return () => { current = false; stop() }
  }, [tripId])

  return trip
}
