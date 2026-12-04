import { useEffect, useRef, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'

// Keep confirmation in the destination route, then consume only our state so
// refreshing or returning to the same history entry cannot replay old success.
export function DraftAcceptanceNotice({ tripId }) {
  const location = useLocation()
  const navigate = useNavigate()
  const consumedKey = useRef(null)
  const [notice, setNotice] = useState(null)
  useEffect(() => {
    if (!location.state || !Object.hasOwn(location.state, 'draftAcceptance') || consumedKey.current === location.key) return
    consumedKey.current = location.key
    const { draftAcceptance, ...remaining } = location.state
    if (String(draftAcceptance?.tripId) === String(tripId) && Number.isSafeInteger(draftAcceptance?.count) && draftAcceptance.count >= 0) {
      setNotice({ tripId: String(tripId), count: draftAcceptance.count })
    }
    navigate({ pathname: location.pathname, search: location.search, hash: location.hash }, {
      replace: true,
      state: Object.keys(remaining).length ? remaining : null,
    })
  }, [location, navigate, tripId])
  if (!notice || notice.tripId !== String(tripId)) return null
  return <div className="notice success draft-acceptance-notice" role="status">
    <span>{notice.count} {notice.count === 1 ? 'activity' : 'activities'} added from the draft.</span>{' '}
    <button type="button" className="text-link" onClick={() => setNotice(null)} aria-label="Dismiss draft confirmation">Dismiss</button>
  </div>
}
