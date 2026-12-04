import { act, StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { HomePage } from './HomePage'
import photos from '../destinations/destinationPhotos.json'
import { apiClient } from '../api/httpClient'
import { notifyTripUpdated } from '../trips/tripRefresh'

const state = vi.hoisted(() => ({ data: null }))
vi.mock('../destinations/usePopularDestinations', () => ({ usePopularDestinations: () => ({ data: state.data, error: '', retry: vi.fn() }) }))
vi.mock('../api/httpClient', () => ({ apiClient: { get: vi.fn(async () => ({ data: [] })) } }))
vi.mock('./ExplorePage', () => ({ ExplorePage: () => <section id="home-explore" /> }))
vi.mock('../components/TripCover', () => ({ TripCover: () => null }))
vi.mock('../covers/useAutomaticTripCover', () => ({ useAutomaticTripCover: trip => ({ trip, status: 'ready' }), coverThemeStyle: () => ({}) }))
let root, container, play, pause, visibility
beforeEach(() => {
  globalThis.IS_REACT_ACT_ENVIRONMENT = true
  window.matchMedia = vi.fn(() => ({ matches: false }))
  window.IntersectionObserver = class {
    constructor(callback) { visibility = callback }
    observe() {}
    disconnect() {}
  }
  play = vi.spyOn(HTMLMediaElement.prototype, 'play').mockResolvedValue(undefined)
  pause = vi.spyOn(HTMLMediaElement.prototype, 'pause').mockImplementation(() => {})
  state.data = null
  apiClient.get.mockResolvedValue({ data: [] })
  container = document.createElement('div'); document.body.append(container)
  root = createRoot(container)
})
afterEach(async () => { await act(async () => root.unmount()); container.remove(); vi.restoreAllMocks() })
async function render() {
  await act(async () => root.render(<StrictMode><MemoryRouter><HomePage /></MemoryRouter></StrictMode>))
}
function response() {
  return { destinations: [
    { name: 'Singapore', country: 'Singapore', theme: 'City & food', ...photos.Singapore },
    { name: 'Lisbon', country: 'Portugal', theme: 'Coast & culture', ...photos.Lisbon },
    { name: 'Sydney', country: 'Australia', theme: 'Harbour & beaches', ...photos.Sydney },
  ] }
}
test('loading real ranked recommendations preserves the preview video without reordering recommendation cards', async () => {
  await render()
  expect(container.querySelector('video').getAttribute('src')).toBe('/assets/lisbon-film.mp4')
  state.data = response(); await render()
  expect(container.querySelector('.folio-hero-destination h2').textContent).toBe('Lisbon')
  expect(container.querySelector('video').getAttribute('src')).toBe('/assets/lisbon-film.mp4')
  expect([...container.querySelectorAll('.folio-three h3')].map(x => x.textContent)).toEqual(['Singapore', 'Lisbon', 'Sydney'])
  expect(container.querySelector('video').muted).toBe(true)
  expect(container.querySelector('video').loop).toBe(true)
})
test('pause, resume and offscreen visibility control the actual video', async () => {
  await render()
  expect(play).toHaveBeenCalled()
  pause.mockClear()
  await act(async () => container.querySelector('[aria-label="Pause background motion"]').click())
  expect(pause).toHaveBeenCalled()
  play.mockClear()
  await act(async () => container.querySelector('[aria-label="Play background motion"]').click())
  expect(play).toHaveBeenCalled()
  pause.mockClear()
  await act(async () => visibility([{ isIntersecting: false }]))
  expect(pause).toHaveBeenCalled()
})
test('changing slides remounts scene and title, using a Singapore landmark and matching its planning link', async () => {
  state.data = response(); await render()
  const title = container.querySelector('.folio-hero-destination')
  await act(async () => container.querySelector('[aria-label="Previous destination"]').click())
  expect(container.querySelector('video')).toBeNull()
  expect(container.querySelector('.folio-hero-scene img').getAttribute('src')).toBe('/assets/destinations/singapore-marina-bay.jpg')
  expect(container.querySelector('.folio-hero-destination')).not.toBe(title)
  expect(container.querySelector('.folio-hero-destination a').getAttribute('href')).toContain('Singapore')
  await act(async () => container.querySelector('[aria-label="Pause background motion"]').click())
  expect(container.querySelector('.motion-scene').classList.contains('motion-paused')).toBe(true)
})

test('next trip shows current membership and refreshed trip details', async () => {
  const trip = { id: 5, name: 'Melbourne getaway', destination: 'Melbourne', startDate: '2999-11-01', endDate: '2999-11-06', groupSize: 2, memberCount: 3 }
  apiClient.get.mockResolvedValue({ data: [trip] })
  await render()
  expect(container.querySelector('.folio-next-trip').textContent).toContain('3 travellers')
  expect(container.querySelector('.folio-next-trip').textContent).not.toContain('2 travellers')
  apiClient.get.mockResolvedValue({ data: [{ ...trip, name: 'Christmas with friends', memberCount: 4 }] })
  await act(async () => notifyTripUpdated(5))
  expect(container.querySelector('.folio-next-trip').textContent).toContain('Christmas with friends')
  expect(container.querySelector('.folio-next-trip').textContent).toContain('4 travellers')
})
