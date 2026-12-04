import { useCallback, useEffect, useRef, useState } from 'react'
import { apiClient } from '../api/httpClient'

const EMPTY = { status: null, byDate: {}, destination: null }

/**
 * UC-W1: the forecast for a trip's destination, keyed by itinerary date.
 *
 * Weather is supplementary to the itinerary (FR-W5, AC-W5), so every outcome the
 * backend distinguishes arrives as 200 with a WeatherStatus in the payload. The
 * caller renders the itinerary regardless and only decides what the weather area
 * shows.
 *
 * forDate lets a day of the itinerary look up its own forecast without knowing
 * the shape of the response, which is what UC-W1 main flow step 5 asks for:
 * map the weather onto the corresponding days.
 */
export function useTripWeather(tripId, tripRevision = '') {
  const [state, setState] = useState(EMPTY)
  const [loading, setLoading] = useState(true)
  const [failed, setFailed] = useState(false)

  // Only the most recent request may write to state, so a retry that overtakes
  // an in-flight request cannot be overwritten by the slower one.
  const requestId = useRef(0)

  const fetchWeather = useCallback(() => {
    if (!tripId || tripRevision === null) return
    const id = requestId.current + 1
    requestId.current = id

    return apiClient.get(`/trips/${tripId}/weather`)
      .then((result) => {
        if (requestId.current !== id) return
        const data = result.data ?? {}
        const byDate = {}
        for (const day of data.days ?? []) {
          byDate[day.date] = day
        }
        setState({ status: data.status ?? null, byDate, destination: data.destination ?? null })
      })
      .catch(() => {
        // The request itself did not complete, so there is no status to report.
        // Treated like a reported failure: the itinerary is unaffected.
        if (requestId.current === id) setFailed(true)
      })
      .finally(() => {
        if (requestId.current === id) setLoading(false)
      })
  }, [tripId, tripRevision])

  // Date/destination edits invalidate forecasts even when the route's trip ID
  // stays the same. Ignore any response started for the previous date range.
  useEffect(() => {
    setState(EMPTY)
    setFailed(false)
    setLoading(true)
    void fetchWeather()
    return () => { requestId.current += 1 }
  }, [fetchWeather])

  const retry = useCallback(() => {
    setLoading(true)
    setFailed(false)
    setState(EMPTY)
    fetchWeather()
  }, [fetchWeather])

  return {
    loading,
    // E1/E2 and the three non-OK statuses collapse to one question for the
    // caller: is there a forecast to show, and if not, why.
    unavailable: failed || (state.status !== null && state.status !== 'OK'),
    status: failed ? 'REQUEST_FAILED' : state.status,
    destination: state.destination,
    forDate: (date) => state.byDate[date] ?? null,
    retry,
  }
}
