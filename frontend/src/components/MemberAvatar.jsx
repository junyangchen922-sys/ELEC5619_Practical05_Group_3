import { useState } from 'react'
import { apiUrl } from '../api/httpClient'
import './MemberAvatar.css'

// Member images are served by the trip-scoped endpoint, using the same session
// as the adjacent member name. Historical/non-member identities use initials.
export function MemberAvatar({ tripId, member, name, className = '' }) {
  const displayName = name || member?.displayName || (member?.userId != null ? `User ${member.userId}` : 'Traveller')
  const initials = displayName.trim().split(/\s+/).slice(0, 2).map(part => part[0]).join('').toUpperCase() || '?'
  const [failedUrl, setFailedUrl] = useState(null)
  const url = member?.hasAvatar && member.userId != null && tripId != null
    ? `${apiUrl(`/trips/${encodeURIComponent(tripId)}/members/${encodeURIComponent(member.userId)}/avatar`)}${member.avatarRevision ? `?v=${encodeURIComponent(member.avatarRevision)}` : ''}`
    : null

  return <span className={`avatar member-avatar ${className}`} aria-hidden="true" title={displayName}>
    {url && url !== failedUrl
      ? <img src={url} alt="" loading="lazy" onError={() => setFailedUrl(url)} />
      : initials}
  </span>
}
