import { useCallback, useEffect, useRef, useState } from 'react'
import { apiClient } from '../api/httpClient'
import { itinerarySignature, reportBelongsTo } from './reviewReport'

const UNAVAILABLE =
  'Review is temporarily unavailable. Your itinerary is unchanged and still editable.'

/**
 * UC-R1 on the client side.
 *
 * Simpler than the draft hook by design: a review writes nothing, so there is
 * no acceptance, no conflict and nothing to undo. The report lives here until
 * the member asks for another one or leaves the page.
 */
export function useItineraryReview(tripId) {
  const [report, setReport] = useState(null)
  const [reviewing, setReviewing] = useState(false)
  const [error, setError] = useState('')

  // Asking again replaces the report being read. Without this, a slow first
  // request landing after a second would put the older report back on screen.
  const requestId = useRef(0)

  useEffect(() => {
    requestId.current += 1
    setReport(null)
    setReviewing(false)
    setError('')
    return () => { requestId.current += 1 }
  }, [tripId])

  const review = useCallback(async (activities) => {
    const id = requestId.current + 1
    requestId.current = id

    // Captured before the request rather than after it: a review takes the
    // better part of twenty seconds, and an edit landing inside that window
    // belongs to the itinerary the report did not see.
    const signature = itinerarySignature(activities)

    setReviewing(true)
    setError('')

    try {
      const result = await apiClient.post(`/trips/${tripId}/review`)
      if (requestId.current !== id) return

      // The trip is recorded on the report rather than inferred later: the
      // route reuses this page when only the parameter changes, so a report
      // has to be able to say which trip it describes.
      setReport({ ...result.data, tripId, signature })
    } catch (requestError) {
      if (requestId.current !== id) return
      // E1 and E2 both arrive as 503 and leave the member in the same place.
      setError(requestError.status === 503 ? UNAVAILABLE : requestError.message)
      setReport(null)
    } finally {
      if (requestId.current === id) setReviewing(false)
    }
  }, [tripId])

  const dismiss = useCallback(() => {
    requestId.current += 1
    setReport(null)
    setReviewing(false)
    setError('')
  }, [])

  return {
    report: reportBelongsTo(report, tripId) ? report : null,
    reviewing,
    error,
    review,
    dismiss,
  }
}
