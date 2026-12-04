import { useState } from 'react'
import { UserCircle } from '@phosphor-icons/react'
import { apiUrl } from '../api/httpClient'
export function AccountAvatar({ user, className = '' }) {
  const [failedUrl, setFailedUrl] = useState(null)
  const url = `${apiUrl('/account/avatar')}?v=${encodeURIComponent(`${user?.id}-${user?.avatarRevision || 0}`)}`
  return user?.hasAvatar && failedUrl !== url
    ? <img className={`account-avatar ${className}`} src={url} crossOrigin="use-credentials" alt="Your profile" onError={() => setFailedUrl(url)} />
    : <UserCircle className={`account-avatar ${className}`} weight="light" aria-label="No profile photo" />
}
