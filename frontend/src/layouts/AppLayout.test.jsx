import { act, StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, expect, test, vi } from 'vitest'
import { AppLayout } from './AppLayout'
vi.mock('../auth/useSession', () => ({ useSession: () => ({ status: 'authenticated', user: { id: 1, displayName: 'Alice' } }) }))
vi.mock('../api/httpClient', () => ({ apiClient: { get: vi.fn(async () => ({ data: { id: 1, name: 'Test trip' } })) }, apiUrl: p => p }))
let root, container
afterEach(async () => { await act(async () => root?.unmount()); container?.remove() })
test('settlement retains the trip navigation with Budget selected and no duplicate Expenses entry', async () => {
  globalThis.IS_REACT_ACT_ENVIRONMENT = true
  container = document.createElement('div'); document.body.append(container)
  await act(async () => {
    root = createRoot(container)
    root.render(<StrictMode><MemoryRouter initialEntries={['/trips/1/expenses/settlement']}><Routes>
      <Route element={<AppLayout />}><Route path="/trips/:tripId/expenses/settlement" element={<p>Settlement content</p>} /></Route>
    </Routes></MemoryRouter></StrictMode>)
  })
  const nav = container.querySelector('nav[aria-label="Current trip"]')
  const links = [...nav.querySelectorAll('a.session-nav-button')]
  expect(links.filter(a => a.classList.contains('active')).map(a => a.textContent.trim())).toEqual(['Budget'])
  expect(links.map(a => a.textContent.trim())).not.toContain('Expenses')
  expect(container.textContent).toContain('Settlement content')
})
