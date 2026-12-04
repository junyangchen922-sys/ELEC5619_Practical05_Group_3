import test from 'node:test'
import assert from 'node:assert/strict'
import { createHttpClient } from './httpClient.js'
const json = (data, status = 200) => new Response(JSON.stringify(data), { status, headers: { 'Content-Type': 'application/json' } })
const token = (value = 'token') => json({ success: true, data: { headerName: 'X-CSRF-TOKEN', token: value } })

test('each mutation obtains current token and sends it with cookies and existing headers', async () => {
  const calls = []
  let sequence = 0
  const client = createHttpClient({ fetchImpl: async (url, options) => {
    calls.push({ url, options })
    return url.endsWith('/auth/csrf') ? token(`token-${++sequence}`) : json({ success: true })
  } })
  for (const method of ['POST', 'PUT', 'PATCH', 'DELETE']) {
    await client.request('/trips/1', { method, body: { title: 'Test' }, headers: { 'X-Custom': 'kept' } })
    const [first, second] = calls.slice(-2)
    assert.equal(first.options.cache, 'no-store')
    assert.equal(first.options.credentials, 'include')
    assert.equal(second.options.headers.get('X-CSRF-TOKEN'), `token-${sequence}`)
    assert.equal(second.options.headers.get('X-Custom'), 'kept')
    assert.equal(second.options.credentials, 'include')
    assert.equal(second.options.body, '{"title":"Test"}')
  }
})
test('safe requests do not fetch tokens', async () => {
  const calls = []
  const client = createHttpClient({ fetchImpl: async (url) => { calls.push(url); return json({ success: true }) } })
  await client.get('/trips')
  assert.deepEqual(calls, ['/api/trips'])
})
test('unavailable or malformed token prevents any mutation', async () => {
  for (const mode of ['network', 'invalid', 'error']) {
    const calls = []
    const client = createHttpClient({ fetchImpl: async (url) => {
      calls.push(url)
      if (mode === 'network') throw new TypeError('offline')
      return mode === 'error' ? json({ message: 'Unavailable' }, 503) : json({ success: true, data: {} })
    } })
    await assert.rejects(client.post('/auth/login', {}))
    assert.deepEqual(calls, ['/api/auth/csrf'])
  }
})
test('failed writes are never replayed automatically', async () => {
  for (const status of [403, 500]) {
    let writes = 0
    const client = createHttpClient({ fetchImpl: async (url) => {
      if (url.endsWith('/auth/csrf')) return token()
      writes++
      return json({ success: false, message: 'Try again', data: { code: 'CSRF_INVALID' } }, status)
    } })
    await assert.rejects(client.post('/trips', {}), { status })
    assert.equal(writes, 1)
  }
})
test('login, logout and next registration each fetch a new token', async () => {
  const headers = []
  let next = 0
  const client = createHttpClient({ fetchImpl: async (url, init) => {
    if (url.endsWith('/auth/csrf')) return token(String(++next))
    headers.push(init.headers.get('X-CSRF-TOKEN'))
    return url.endsWith('/logout') ? new Response(null, { status: 204 }) : json({ success: true })
  } })
  await client.post('/auth/login', {})
  await client.post('/auth/logout')
  await client.post('/auth/register', {})
  assert.deepEqual(headers, ['1', '2', '3'])
})
