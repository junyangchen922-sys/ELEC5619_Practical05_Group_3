import { act } from 'react'
import { createRoot } from 'react-dom/client'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { useTripWeather } from './useTripWeather'

const mocks = vi.hoisted(() => ({ get: vi.fn() }))
vi.mock('../api/httpClient', () => ({ apiClient: { get: mocks.get } }))
let root, container
beforeEach(() => {
  globalThis.IS_REACT_ACT_ENVIRONMENT = true
  mocks.get.mockReset()
  container = document.createElement('div')
  document.body.append(container)
  root = createRoot(container)
})
afterEach(async () => { await act(async () => root.unmount()); container.remove() })
function Probe({ revision, date }) {
  const weather = useTripWeather(5, revision)
  return <div><p>{weather.loading ? 'Loading' : weather.status}</p><span>{weather.forDate(date)?.summary || 'No forecast'}</span><button onClick={weather.retry}>Retry</button></div>
}
async function render(revision, date = '2026-11-08') {
  await act(async () => root.render(<Probe revision={revision} date={date} />))
}
test('date-range changes refetch and ignore a late forecast for the old range', async () => {
  let resolveOld
  mocks.get.mockImplementationOnce(() => new Promise(resolve => { resolveOld = resolve }))
    .mockResolvedValueOnce({ data: { status: 'OK', days: [{ date: '2026-11-08', summary: 'New forecast' }] } })
  await render('2026-11-01:2026-11-06:Melbourne')
  await render('2026-11-08:2026-11-13:Melbourne')
  expect(container.textContent).toContain('New forecast')
  await act(async () => resolveOld({ data: { status: 'OK', days: [{ date: '2026-11-08', summary: 'Stale forecast' }] } }))
  expect(container.textContent).not.toContain('Stale forecast')
  expect(mocks.get).toHaveBeenCalledTimes(2)
})
test('a new range clears a previous failure and repeated identical metadata does not refetch', async () => {
  mocks.get.mockRejectedValueOnce(new Error('Provider unavailable'))
    .mockResolvedValueOnce({ data: { status: 'OK', days: [{ date: '2026-11-08', summary: 'Sunny' }] } })
  await render('old-range')
  expect(container.textContent).toContain('REQUEST_FAILED')
  await render('new-range')
  expect(container.textContent).toContain('Sunny')
  expect(container.textContent).not.toContain('REQUEST_FAILED')
  await render('new-range')
  expect(mocks.get).toHaveBeenCalledTimes(2)
})
test('null revision waits for trip metadata before requesting a forecast', async () => {
  mocks.get.mockResolvedValue({ data: { status: 'OK', days: [] } })
  await render(null)
  expect(mocks.get).not.toHaveBeenCalled()
  await render('ready-range')
  expect(mocks.get).toHaveBeenCalledTimes(1)
})
