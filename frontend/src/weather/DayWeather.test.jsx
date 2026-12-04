import { afterEach, expect, test, vi } from 'vitest'
import { mountComponent } from '../testing/mountComponent'
import { DayWeather, WeatherNotice } from './DayWeather'

let page
afterEach(async () => { await page?.unmount() })

test.each([
  ['DESTINATION_NOT_SET', 'Add a confirmed destination'],
  ['DESTINATION_UNRESOLVED', 'Confirm its city, state or province, and country'],
])('destination issue %s offers the same recovery on the page and on a day', async (status, message) => {
  const weather = { status, loading: false, retry: vi.fn() }
  page = mountComponent(<><WeatherNotice weather={weather} tripId={5} /><DayWeather weather={weather} tripId={5} /></>)
  await page.render()
  const notices = [...page.container.querySelectorAll('[role="status"]')]
  expect(notices).toHaveLength(2)
  notices.forEach(notice => {
    expect(notice.textContent).toContain(message)
    expect(notice.querySelector('a').getAttribute('href')).toBe('/trips/5')
    expect(notice.querySelector('button')).toBeNull()
  })
})

test.each(['SERVICE_UNAVAILABLE', 'REQUEST_FAILED'])('%s offers a working retry without claiming the date is outside the forecast', async status => {
  const retry = vi.fn()
  page = mountComponent(<DayWeather weather={{ status, retry }} day={{ available: false }} tripId={5} />)
  await page.render()
  expect(page.text()).toContain('temporarily unavailable')
  expect(page.text()).not.toContain('outside')
  await page.click(page.container.querySelector('button'))
  expect(retry).toHaveBeenCalledTimes(1)
})

test('an uncovered date explains the forecast window without a misleading retry', async () => {
  page = mountComponent(<DayWeather weather={{ status: 'OK', retry: vi.fn() }} day={{ available: false }} tripId={5} />)
  await page.render()
  expect(page.text()).toContain('Check again closer to the trip')
  expect(page.container.querySelector('button')).toBeNull()
})

test('loading has no recovery action and a valid forecast preserves temperatures and summary', async () => {
  page = mountComponent(<DayWeather weather={{ loading: true, retry: vi.fn() }} tripId={5} />)
  await page.render()
  expect(page.text()).toContain('Loading forecast')
  expect(page.container.querySelector('button, a')).toBeNull()
  await page.unmount()
  page = mountComponent(<DayWeather weather={{ status: 'OK' }} day={{ available: true, maxTemp: 24.4, minTemp: 12.6, description: 'Clear sky' }} />)
  await page.render()
  expect(page.text()).toContain('24°13°Clear sky')
  expect(page.text()).not.toContain('unavailable')
})
