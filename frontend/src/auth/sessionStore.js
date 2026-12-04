import { apiClient } from '../api/httpClient.js'

export function safeRedirect(value) {
  return typeof value === 'string' && value.startsWith('/') &&
    !value.startsWith('//') && !Array.from(value).some((char) => char === '\\' || char.charCodeAt(0) <= 32) &&
    !/^\/(login|register)([/?#]|$)/.test(value) ? value : '/trips'
}

export function createSessionStore(client = apiClient) {
  let state = { status: 'loading', user: null, error: '' }
  let revision = 0
  const listeners = new Set()
  const publish = (next) => { state = next; listeners.forEach((listener) => listener()) }
  const accept = (user) => {
    revision++
    publish({ status: user ? 'authenticated' : 'anonymous', user, error: '' })
  }
  return {
    getSnapshot: () => state,
    subscribe: (listener) => { listeners.add(listener); return () => listeners.delete(listener) },
    accept,
    async refresh() {
      const current = ++revision
      try {
        const result = await client.get('/auth/me', { cache: 'no-store' })
        if (!result?.data?.id) throw new Error('Unable to read your account. Please try again.')
        if (current === revision) publish({ status: 'authenticated', user: result.data, error: '' })
      } catch (error) {
        if (current !== revision) return
        publish(error.status === 401
          ? { status: 'anonymous', user: null, error: '' }
          : { status: 'error', user: null, error: error.message || 'Unable to check your session.' })
      }
    },
    async logout() {
      try { await client.post('/auth/logout') }
      catch (error) { if (error.status !== 401) throw error }
      accept(null)
    },
  }
}

export const sessionStore = createSessionStore()
