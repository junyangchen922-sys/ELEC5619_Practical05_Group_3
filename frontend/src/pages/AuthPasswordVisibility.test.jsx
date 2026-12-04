import { afterEach, expect, test, vi } from 'vitest'
import { mountComponent } from '../testing/mountComponent'
import { apiClient } from '../api/httpClient'
import { LoginPage } from './LoginPage'
import { RegisterPage } from './RegisterPage'

vi.mock('../api/httpClient', () => ({ apiClient: { post: vi.fn() } }))
vi.mock('../components/AuthBrandPanel', () => ({ AuthBrandPanel: () => null }))
let page
afterEach(async () => { await page?.unmount(); vi.clearAllMocks() })

test.each([
  ['login', LoginPage, 'current-password'],
  ['registration', RegisterPage, 'new-password'],
])('%s can reveal and hide a password without submitting or changing it', async (_name, Page, autoComplete) => {
  page = mountComponent(<Page />)
  await page.render()
  const input = page.container.querySelector('#password')
  await page.type(input, 'Password123!')
  expect(input.type).toBe('password')
  expect(input.autocomplete).toBe(autoComplete)
  await page.click(page.container.querySelector('[aria-label="Show password"]'))
  expect(input.type).toBe('text')
  expect(input.value).toBe('Password123!')
  expect(page.container.querySelector('[aria-label="Hide password"]').getAttribute('aria-pressed')).toBe('true')
  await page.click(page.container.querySelector('[aria-label="Hide password"]'))
  expect(input.type).toBe('password')
  expect(input.value).toBe('Password123!')
  expect(apiClient.post).not.toHaveBeenCalled()
})
