import { act } from 'react'
import { createRoot } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
vi.mock('../api/httpClient', () => ({ apiClient: { get: vi.fn(), put: vi.fn() } }))
vi.mock('./DestinationInput', () => ({ DestinationInput: ({ onSelect }) => <button onClick={() => onSelect({ name: 'Sydney', latitude: -33.8, longitude: 151.2 })}>Select Sydney</button> }))
const { apiClient } = await import('../api/httpClient')
const { TripDestinationPicker } = await import('./TripDestinationPicker')
let root, container, onSaved, onBusyChange
beforeEach(() => {
  globalThis.IS_REACT_ACT_ENVIRONMENT = true
  container = document.createElement('div'); document.body.append(container)
  onSaved = vi.fn(); onBusyChange = vi.fn()
  apiClient.put.mockResolvedValue({ data: { name: 'Sydney' } })
})
afterEach(async () => { await act(async () => root?.unmount()); container.remove(); vi.resetAllMocks() })
async function click(text) { await act(async () => [...container.querySelectorAll('button')].find(b => b.textContent === text).click()) }
async function mount() {
  await act(async () => { root = createRoot(container); root.render(<TripDestinationPicker trip={{ id: 1, destination: 'Melbourne', hasCoverImage: true, coverRevision: 'old' }} onSaved={onSaved} onBusyChange={onBusyChange} />) })
  await click('Confirm destination'); await click('Select Sydney')
}
test('destination save uses fresh cover metadata from the trip response', async () => {
  const fresh = { id: 1, destination: 'Sydney', hasCoverImage: false, coverRevision: 'new', coverTheme: { source: 'MANUAL' } }
  apiClient.get.mockResolvedValue({ data: fresh })
  await mount(); await click('Save destination')
  expect(onSaved).toHaveBeenCalledWith(fresh)
  expect(onBusyChange.mock.calls.map(([value]) => value)).toContain(true)
  expect(onBusyChange).toHaveBeenLastCalledWith(false)
})
test('retry after a saved destination only reloads and never repeats the mutation', async () => {
  apiClient.get.mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({ data: { id: 1, destination: 'Sydney', hasCoverImage: false } })
  await mount(); await click('Save destination')
  expect(container.textContent).toContain('Destination saved, but')
  expect(onSaved).not.toHaveBeenCalled()
  await click('Reload saved trip')
  expect(apiClient.put).toHaveBeenCalledTimes(1)
  expect(apiClient.get).toHaveBeenCalledTimes(2)
  expect(onSaved).toHaveBeenCalledOnce()
})
test('unmount prevents a late destination response from updating the old page', async () => {
  let resolve
  apiClient.put.mockReturnValue(new Promise(done => { resolve = done }))
  await mount(); await click('Save destination')
  await act(async () => root.unmount()); root = null
  await act(async () => resolve({ data: {} }))
  expect(onSaved).not.toHaveBeenCalled()
  expect(apiClient.get).not.toHaveBeenCalled()
})
