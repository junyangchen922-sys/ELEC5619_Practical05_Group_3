import { useCallback, useRef, useState } from 'react'
import { apiClient } from '../api/httpClient'
import { proposalBelongsTo } from './proposalOwnership'

const UNAVAILABLE =
  'Drafting is temporarily unavailable. You can still add activities yourself.'

const CHANGED =
  'The itinerary changed while you were reading this proposal. Refresh it and generate a new draft so the plan is built on what is there now.'

/**
 * UC-D1 on the client side.
 *
 * The proposal lives here and nowhere else until it is accepted, which is what
 * makes FR-D3 true rather than merely intended: there is no server-side draft
 * to leak into another member's view, and discarding one is dropping this
 * state. Proposed activities have no id yet, so a selection is a set of
 * indices into the list the server sent back.
 */
export function useDraftItinerary(tripId) {
  const [proposal, setProposal] = useState(null)
  const [selected, setSelected] = useState(() => new Set())
  const [generating, setGenerating] = useState(false)
  const [accepting, setAccepting] = useState(false)
  const [error, setError] = useState('')
  const [conflict, setConflict] = useState(false)

  // Regenerating (A3) replaces the proposal being read. Without this, a slow
  // first request landing after a second one would overwrite the newer answer
  // with the older one, and the member would accept a plan they never saw.
  const requestId = useRef(0)

  const generate = useCallback(async (brief, recommendationContext = null) => {
    const id = requestId.current + 1
    requestId.current = id

    setGenerating(true)
    setError('')
    setConflict(false)

    try {
      const result = await apiClient.post(`/trips/${tripId}/draft`, {
        brief: brief?.trim() ? brief.trim() : null,
        ...(recommendationContext ? { recommendationContext } : {}),
      })
      if (requestId.current !== id) return

      const activities = result.data?.activities ?? []
      setProposal({
        tripId,
        itineraryVersion: result.data?.itineraryVersion ?? '',
        activities,
      })
      // Everything starts accepted: the member discards what they do not want
      // (FR-D5), which is less work than assembling a plan from nothing.
      setSelected(new Set(activities.map((_, index) => index)))
    } catch (requestError) {
      if (requestId.current !== id) return
      // UC-D1 E1, E2 and E3 all arrive as 503 and read the same to a member:
      // no draft, itinerary untouched, manual editing still available.
      setError(requestError.status === 503 ? UNAVAILABLE : requestError.message)
      setProposal(null)
    } finally {
      if (requestId.current === id) setGenerating(false)
    }
  }, [tripId])

  const toggle = useCallback((index) => {
    setSelected((current) => {
      const next = new Set(current)
      if (next.has(index)) {
        next.delete(index)
      } else {
        next.add(index)
      }
      return next
    })
  }, [])

  const discard = useCallback(() => {
    // A4: nothing was ever written, so there is nothing to undo.
    requestId.current += 1
    setProposal(null)
    setSelected(new Set())
    setError('')
    setConflict(false)
  }, [])

  const accept = useCallback(async () => {
    // Refused while a generation is in flight. Otherwise the member can accept
    // the proposal on screen, and the request already running then replaces it
    // with a different one — leaving a preview that looks unaccepted beside an
    // itinerary that has already been written to.
    if (!proposal || selected.size === 0 || generating) return null
    // Belt and braces over the key and the reset above: neither can be
    // verified from here, and an empty itinerary carries the same version
    // marker in every trip, so the conflict check would not catch a proposal
    // that had come along from somewhere else.
    if (!proposalBelongsTo(proposal, tripId)) {
      setProposal(null)
      setSelected(new Set())
      return null
    }

    setAccepting(true)
    setError('')
    setConflict(false)

    try {
      const activities = proposal.activities.filter((_, index) => selected.has(index))
      const result = await apiClient.post(`/trips/${tripId}/draft/accept`, {
        itineraryVersion: proposal.itineraryVersion,
        activities,
      })
      // Any generation still running belongs to a proposal that has now been
      // acted on, so its answer is discarded when it arrives.
      requestId.current += 1
      setProposal(null)
      setSelected(new Set())
      return result.data ?? []
    } catch (requestError) {
      if (requestError.status === 409) {
        // FR-D10. The proposal is kept on screen: it was built against an
        // itinerary that has moved, so it is worth re-reading, not discarding
        // on the member's behalf.
        setConflict(true)
        setError(CHANGED)
      } else {
        setError(requestError.message)
      }
      return null
    } finally {
      setAccepting(false)
    }
  }, [proposal, selected, generating, tripId])

  return {
    proposal,
    selected,
    generating,
    accepting,
    error,
    conflict,
    generate,
    accept,
    discard,
    toggle,
  }
}
