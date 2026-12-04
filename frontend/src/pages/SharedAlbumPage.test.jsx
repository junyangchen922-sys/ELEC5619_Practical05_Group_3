import { act, StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, expect, test, vi } from 'vitest'
import { SharedAlbumPage } from './SharedAlbumPage'

vi.mock('../api/httpClient', () => ({
  apiUrl: value => '/api' + value,
  apiClient: { get: vi.fn(async path => ({ data: path.endsWith('/album')
    ? [{ id: 7, caption: 'Mountain morning', uploadedBy: 1, canDelete: false }]
    : path.endsWith('/members') ? [{ userId: 1, displayName: 'Alex', hasAvatar: true, avatarRevision: 'avatar-2' }]
    : { id: 1, name: 'A journey', startDate: '2026-11-01', endDate: '2026-11-03' } })) },
}))
let root, container
async function mount() {
  globalThis.IS_REACT_ACT_ENVIRONMENT = true
  HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', '') }
  HTMLDialogElement.prototype.close = function () { this.removeAttribute('open') }
  container = document.createElement('div'); document.body.append(container)
  await act(async () => {
    root = createRoot(container)
    root.render(<StrictMode><MemoryRouter initialEntries={['/trips/1/album']}><Routes><Route path="/trips/:tripId/album" element={<SharedAlbumPage />} /></Routes></MemoryRouter></StrictMode>)
  })
}
afterEach(async () => { await act(async () => root?.unmount()); container?.remove() })
test('photo control opens the real photo in a dialog and restores focus without offering unauthorised deletion', async () => {
  await mount()
  const open = container.querySelector('.album-open-photo')
  expect(open.getAttribute('aria-label')).toContain('Mountain morning')
  open.focus()
  await act(async () => open.click())
  expect(container.querySelector('dialog[open] .album-full-image img').getAttribute('src')).toBe('/api/trips/1/album/7')
  expect(container.querySelector('.album-delete-action')).toBeNull()
  await act(async () => container.querySelector('[aria-label="Close dialog"]').click())
  expect(container.querySelector('dialog')).toBeNull()
  expect(document.activeElement).toBe(open)
})
test('a failed thumbnail can be retried without opening the full photo dialog', async () => {
  await mount()
  await act(async () => container.querySelector('.album-thumbnail img').dispatchEvent(new Event('error')))
  const retry = container.querySelector('.album-image-error button')
  expect(retry.textContent).toBe('Retry image')
  await act(async () => retry.click())
  expect(container.querySelector('.album-thumbnail img').getAttribute('src')).toBe('/api/trips/1/album/7?retry=1')
  expect(container.querySelector('dialog')).toBeNull()
})

test('the album member stack displays the shared member avatar', async () => {
  await mount()
  expect(container.querySelector('.album-avatar-stack img').getAttribute('src')).toBe('/api/trips/1/members/1/avatar?v=avatar-2')
})
