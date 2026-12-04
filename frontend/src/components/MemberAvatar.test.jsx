import { act } from 'react'
import { createRoot } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { MemberAvatar } from './MemberAvatar'

vi.mock('../api/httpClient', () => ({ apiUrl: path => `/api${path}` }))
let container, root
beforeEach(() => {
  globalThis.IS_REACT_ACT_ENVIRONMENT = true
  container = document.createElement('div')
  document.body.append(container)
  root = createRoot(container)
})
afterEach(async () => { await act(async () => root.unmount()); container.remove() })
const member = { userId: 2, displayName: 'Alex Chen', hasAvatar: true, avatarRevision: 'rev-1' }
const render = props => act(async () => root.render(<MemberAvatar tripId={5} member={member} {...props} />))

test('member images use the protected trip endpoint and remain decorative beside the name', async () => {
  await render({ className: 'ledger-avatar' })
  expect(container.querySelector('img').getAttribute('src')).toBe('/api/trips/5/members/2/avatar?v=rev-1')
  expect(container.querySelector('img').alt).toBe('')
  expect(container.querySelector('.ledger-avatar').getAttribute('aria-hidden')).toBe('true')
})

test('missing, inaccessible and replaced avatars use initials or retry the new revision', async () => {
  await render()
  await act(async () => container.querySelector('img').dispatchEvent(new Event('error')))
  expect(container.querySelector('img')).toBeNull()
  expect(container.textContent).toBe('AC')
  await render({ member: { ...member, avatarRevision: 'rev-2' } })
  expect(container.querySelector('img').getAttribute('src')).toContain('v=rev-2')
  await render({ member: { ...member, hasAvatar: false, avatarRevision: null } })
  expect(container.querySelector('img')).toBeNull()
  expect(container.textContent).toBe('AC')
  await render({ member: null, name: 'Former member #6' })
  expect(container.querySelector('img')).toBeNull()
  expect(container.textContent).toBe('FM')
})
