import { act, StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { MemoryRouter, Link, Route, Routes, useLocation, useParams, useNavigate } from 'react-router-dom'
import { afterEach, beforeEach, expect, test } from 'vitest'
import { DraftAcceptanceNotice } from './DraftAcceptanceNotice'
let root, container
beforeEach(() => {
  globalThis.IS_REACT_ACT_ENVIRONMENT = true
  container = document.createElement('div'); document.body.append(container); root = createRoot(container)
})
afterEach(async () => { await act(async () => root.unmount()); container.remove() })
function Trip() {
  const { tripId } = useParams()
  const location = useLocation()
  return <><DraftAcceptanceNotice tripId={tripId} /><output>{JSON.stringify({ state: location.state, search: location.search, hash: location.hash })}</output><Link to="/other">Leave itinerary</Link></>
}
function Other() { const navigate = useNavigate(); return <button onClick={() => navigate(-1)}>Return</button> }
async function render(acceptance) {
  await act(async () => root.render(<StrictMode><MemoryRouter initialEntries={[{ pathname: '/trips/5/itinerary', search: '?day=2026-11-01', hash: '#day-1', state: { draftAcceptance: acceptance, retained: 'other-route-context' } }]}><Routes>
    <Route path="/trips/:tripId/itinerary" element={<Trip />} />
    <Route path="/other" element={<Other />} />
  </Routes></MemoryRouter></StrictMode>))
}
test('announces the actual accepted subset count and consumes only its own route state', async () => {
  await render({ tripId: '5', count: 2 })
  expect(container.querySelector('[role="status"]').textContent).toContain('2 activities added from the draft.')
  expect(JSON.parse(container.querySelector('output').textContent)).toEqual({ state: { retained: 'other-route-context' }, search: '?day=2026-11-01', hash: '#day-1' })
  await act(async () => container.querySelector('[aria-label="Dismiss draft confirmation"]').click())
  expect(container.querySelector('[role="status"]')).toBeNull()
})
test('one accepted item uses singular wording', async () => {
  await render({ tripId: 5, count: 1 })
  expect(container.querySelector('[role="status"]').textContent).toContain('1 activity added from the draft.')
})
test('returning to the consumed history entry does not replay an old success', async () => {
  await render({ tripId: '5', count: 2 })
  await act(async () => container.querySelector('a').click())
  await act(async () => container.querySelector('button').click())
  expect(container.querySelector('[role="status"]')).toBeNull()
  expect(JSON.parse(container.querySelector('output').textContent).state).toEqual({ retained: 'other-route-context' })
})
test.each([{ tripId: 6, count: 3 }, { tripId: 5, count: -1 }, { tripId: 5, count: '3' }, { tripId: 5, count: 1.2 }, null])('does not announce mismatched or invalid acceptance %j', async acceptance => {
  await render(acceptance)
  expect(container.querySelector('[role="status"]')).toBeNull()
})
