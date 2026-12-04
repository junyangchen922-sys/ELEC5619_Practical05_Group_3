import { act } from 'react'
import { createRoot } from 'react-dom/client'
import { MemoryRouter, Route, Routes, Link } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { AppLayout } from './AppLayout'
const mocks = vi.hoisted(() => ({ get: vi.fn() }))
vi.mock('../auth/useSession', () => ({ useSession: () => ({ status: 'authenticated', user: { id: 1, displayName: 'Mia' } }) }))
vi.mock('../api/httpClient', () => ({ apiClient: { get: mocks.get }, apiUrl: p => p }))
vi.mock('../covers/useAutomaticTripCover', async importOriginal => ({ ...await importOriginal(), useAutomaticTripCover: trip => ({ trip, status: 'ready' }) }))
const theme = { bg: '#555118', deep: '#373411', soft: '#ddd8aa', accent: '#ede8bb' }
const manual = { bg: '#51443c', deep: '#3a322d', soft: '#cbc6c3', accent: '#e2dad5' }
const trip = { id: 5, name: 'Latest trip name', destination: 'Melbourne', memberCount: 3, hasCoverImage: true, coverTheme: theme, coverThemeVersion: 2, coverRevision: 'v2-original' }
let root, container
beforeEach(() => {
 globalThis.IS_REACT_ACT_ENVIRONMENT = true
 vi.spyOn(window, 'scrollTo').mockImplementation(() => {})
 mocks.get.mockReset().mockResolvedValue({ data: trip })
 container = document.createElement('div'); document.body.append(container); root = createRoot(container)
})
afterEach(async () => { await act(async () => root.unmount()); container.remove(); vi.restoreAllMocks() })
async function render() {
 await act(async () => root.render(<MemoryRouter initialEntries={['/trips/5']}><Routes><Route element={<AppLayout />}><Route path="/trips/:id" element={<Link to="/trips/6">Next trip</Link>} /></Route></Routes></MemoryRouter>))
}
async function preview(detail) { await act(async () => window.dispatchEvent(new CustomEvent('trip-theme-preview', { detail }))) }
function background() { return container.querySelector('.app').style.getPropertyValue('--bg') }
test('unsaved palette previews across the page and cancellation restores saved colours', async () => {
 await render()
 expect(background()).toBe(theme.bg)
 await preview({ tripId: 99, theme: manual })
 expect(background()).toBe(theme.bg)
 await preview({ tripId: 5, theme: manual })
 expect(background()).toBe(manual.bg)
 expect(container.querySelector('.app').style.getPropertyValue('--bg-rgb')).toBe('81,68,60')
 await preview({ tripId: 5, theme: null })
 expect(background()).toBe(theme.bg)
})
test('saved palette survives a late earlier metadata request and preserves the latest trip name', async () => {
 await render()
 let resolveOld
 mocks.get.mockImplementationOnce(() => new Promise(resolve => { resolveOld = resolve }))
 await act(async () => window.dispatchEvent(new Event('focus')))
 await preview({ tripId: 5, theme: manual })
 await preview({ tripId: 5, theme: null, savedTrip: { ...trip, name: 'Stale name', coverTheme: manual, coverThemeMode: 'manual', coverRevision: 'm2-new' } })
 await act(async () => resolveOld({ data: trip }))
 expect(background()).toBe(manual.bg)
 expect(container.textContent).toContain('Latest trip name')
 expect(container.textContent).not.toContain('Stale name')
 await preview({ tripId: 5, theme: null })
 expect(background()).toBe(manual.bg)
})
test('switching trips discards the previous trip preview', async () => {
 await render()
 await preview({ tripId: 5, theme: manual })
 mocks.get.mockResolvedValue({ data: { ...trip, id: 6, coverTheme: { ...theme, bg: '#284d52' } } })
 await act(async () => [...container.querySelectorAll('a')].find(a => a.textContent === 'Next trip').click())
 expect(background()).toBe('#284d52')
 await preview({ tripId: 5, theme: manual })
 expect(background()).toBe('#284d52')
})
