import { act, StrictMode, useState } from 'react'
import { createRoot } from 'react-dom/client'
import { afterEach, expect, test, vi } from 'vitest'
import { DayTabs } from './DesignFlow'
let root, container
afterEach(async () => {
  await act(async () => root?.unmount())
  container?.remove()
  vi.unstubAllGlobals()
})
test('keyboard day navigation selects and focuses days within the trip bounds in StrictMode', async () => {
  globalThis.IS_REACT_ACT_ENVIRONMENT = true
  vi.stubGlobal('ResizeObserver', class { observe() {} disconnect() {} })
  function Harness() {
    const [value, setValue] = useState('2026-11-01')
    return <DayTabs trip={{ startDate: '2026-11-01', endDate: '2026-11-06' }} value={value} onChange={setValue} />
  }
  container = document.createElement('div'); document.body.append(container)
  await act(async () => { root = createRoot(container); root.render(<StrictMode><Harness /></StrictMode>) })
  const days = [...container.querySelectorAll('.design-day-tabs button')]
  await act(async () => days[0].dispatchEvent(new KeyboardEvent('keydown', { key: 'End', bubbles: true })))
  expect(days[5].getAttribute('aria-pressed')).toBe('true')
  expect(document.activeElement).toBe(days[5])
  await act(async () => days[5].dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true })))
  expect(document.activeElement).toBe(days[5])
  await act(async () => days[5].dispatchEvent(new KeyboardEvent('keydown', { key: 'Home', bubbles: true })))
  expect(days[0].getAttribute('aria-pressed')).toBe('true')
})
test('scroll controls track available space and scroll only the date strip', async () => {
  globalThis.IS_REACT_ACT_ENVIRONMENT = true
  let resized
  vi.stubGlobal('ResizeObserver', class { constructor(callback) { resized = callback } observe() {} disconnect() {} })
  vi.stubGlobal('matchMedia', () => ({ matches: true }))
  container = document.createElement('div'); document.body.append(container)
  await act(async () => { root = createRoot(container); root.render(<DayTabs trip={{ startDate: '2026-11-01', endDate: '2026-11-06' }} value="2026-11-01" onChange={() => {}} />) })
  const track = container.querySelector('.design-day-tabs')
  Object.defineProperties(track, { clientWidth: { value: 300, configurable: true }, scrollWidth: { value: 900, configurable: true } })
  track.scrollBy = vi.fn()
  await act(async () => resized())
  const [previous, next] = container.querySelectorAll('.day-scroll')
  expect(previous.disabled).toBe(true)
  expect(next.disabled).toBe(false)
  await act(async () => next.click())
  expect(track.scrollBy).toHaveBeenCalledWith({ left: 225, behavior: 'instant' })
  track.scrollLeft = 600
  await act(async () => track.dispatchEvent(new Event('scroll')))
  expect(previous.disabled).toBe(false)
  expect(next.disabled).toBe(true)
  Object.defineProperty(track, 'clientWidth', { value: 900 })
  track.scrollLeft = 0
  await act(async () => resized())
  expect(previous.disabled).toBe(true)
  expect(next.disabled).toBe(true)
})
