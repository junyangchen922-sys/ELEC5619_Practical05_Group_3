import assert from 'node:assert/strict'
import test from 'node:test'

import { ApiError, createHttpClient as makeHttpClient } from './httpClient.js'

function jsonResponse(payload, init = {}) {
  return new Response(JSON.stringify(payload), {
    status: 200,
    headers: { 'Content-Type': 'application/json' },
    ...init,
  })
}

// Existing response/error tests exercise the business request after a valid token fetch.
function createHttpClient(options) {
  return makeHttpClient({ ...options, fetchImpl: (url, init) => url.endsWith('/auth/csrf')
    ? Promise.resolve(jsonResponse({ success: true, data: { headerName: 'X-CSRF-TOKEN', token: 'valid' } }))
    : options.fetchImpl(url, init) })
}

test('GET uses the configured base URL and includes the session cookie', async () => {
  let capturedUrl
  let capturedOptions
  const client = createHttpClient({
    baseUrl: 'http://localhost:8080/api/',
    fetchImpl: async (url, options) => {
      capturedUrl = url
      capturedOptions = options
      return jsonResponse({ success: true, message: 'OK', data: [1, 2] })
    },
  })

  const result = await client.get('/trips')

  assert.equal(capturedUrl, 'http://localhost:8080/api/trips')
  assert.equal(capturedOptions.method, 'GET')
  assert.equal(capturedOptions.credentials, 'include')
  assert.deepEqual(result.data, [1, 2])
})

test('POST serializes objects as JSON and preserves custom headers', async () => {
  let capturedOptions
  const client = createHttpClient({
    fetchImpl: async (_url, options) => {
      capturedOptions = options
      return jsonResponse({ success: true, message: 'Created', data: { id: 7 } }, {
        status: 201,
      })
    },
  })

  const result = await client.post('/trips/1/activities', { name: 'Museum' }, {
    headers: { 'X-Test-Header': 'test' },
  })

  assert.equal(capturedOptions.headers.get('Content-Type'), 'application/json')
  assert.equal(capturedOptions.headers.get('X-Test-Header'), 'test')
  assert.equal(capturedOptions.body, JSON.stringify({ name: 'Museum' }))
  assert.deepEqual(result, { success: true, message: 'Created', data: { id: 7 } })
})

test('204 responses resolve to null', async () => {
  const client = createHttpClient({
    fetchImpl: async () => new Response(null, { status: 204 }),
  })

  assert.equal(await client.delete('/trips/1'), null)
})

test('API error envelopes become ApiError instances', async () => {
  const client = createHttpClient({
    fetchImpl: async () =>
      jsonResponse(
        { success: false, message: 'Invalid email or password', data: null },
        { status: 401 },
      ),
  })

  await assert.rejects(client.post('/auth/login', {}), (error) => {
    assert.ok(error instanceof ApiError)
    assert.equal(error.message, 'Invalid email or password')
    assert.equal(error.status, 401)
    assert.equal(error.requestAttempted, true)
    return true
  })
})

test('plain-text HTTP errors retain the server message', async () => {
  const client = createHttpClient({
    fetchImpl: async () =>
      new Response('Service unavailable', {
        status: 503,
        headers: { 'Content-Type': 'text/plain' },
      }),
  })

  await assert.rejects(client.get('/weather'), {
    name: 'ApiError',
    message: 'Service unavailable',
    status: 503,
  })
})

test('network failures use a stable user-facing error', async () => {
  const cause = new TypeError('fetch failed')
  const client = createHttpClient({
    fetchImpl: async () => {
      throw cause
    },
  })

  await assert.rejects(client.get('/trips'), (error) => {
    assert.ok(error instanceof ApiError)
    assert.equal(error.message, 'Unable to reach the server')
    assert.equal(error.status, 0)
    assert.equal(error.cause, cause)
    assert.equal(error.requestAttempted, true)
    return true
  })
})

test('unreadable JSON responses are reported consistently', async () => {
  const client = createHttpClient({
    fetchImpl: async () =>
      new Response('{invalid', {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
  })

  await assert.rejects(client.get('/trips'), {
    name: 'ApiError',
    message: 'The server returned an unreadable response',
    status: 200,
    requestAttempted: true,
  })
})

test('legacy ApiError does not claim whether a request was attempted', () => {
  assert.equal(new ApiError('Legacy error').requestAttempted, undefined)
})

test('failed CSRF retrieval marks the outer mutation unattempted and preserves the error', async () => {
  const cause = new TypeError('offline')
  const cases = [
    { response: () => { throw cause }, status: 0, message: 'Unable to reach the server', data: null },
    { response: () => jsonResponse({ success: false, message: 'Token service unavailable', data: { code: 'CSRF_UNAVAILABLE' } }, { status: 503 }), status: 503, message: 'Token service unavailable', data: { code: 'CSRF_UNAVAILABLE' } },
    { response: () => new Response('{invalid', { status: 200, headers: { 'Content-Type': 'application/json' } }), status: 200, message: 'The server returned an unreadable response', data: null },
  ]
  for (const scenario of cases) {
    const calls = []
    const client = makeHttpClient({ fetchImpl: async (url) => { calls.push(url); return scenario.response() } })
    await assert.rejects(client.post('/trips', { name: 'Test trip' }), error => {
      assert.ok(error instanceof ApiError)
      assert.equal(error.requestAttempted, false)
      assert.equal(error.status, scenario.status)
      assert.equal(error.message, scenario.message)
      assert.deepEqual(error.data, scenario.data)
      assert.ok(error.cause instanceof ApiError)
      assert.equal(error.cause.requestAttempted, true)
      if (scenario.status === 0) assert.equal(error.cause.cause, cause)
      return true
    })
    assert.deepEqual(calls, ['/api/auth/csrf'])
  }
})

test('malformed CSRF token prevents the mutation and marks it unattempted', async () => {
  const calls = []
  const client = makeHttpClient({ fetchImpl: async (url) => {
    calls.push(url)
    return jsonResponse({ success: true, data: { headerName: 'X-CSRF-TOKEN', token: '' } })
  } })
  await assert.rejects(client.post('/trips', {}), {
    name: 'ApiError',
    message: 'Unable to prepare a secure request. Please try again.',
    status: 0,
    requestAttempted: false,
  })
  assert.deepEqual(calls, ['/api/auth/csrf'])
})

test('mutation network failure records a fetch attempt without replaying the POST', async () => {
  const cause = new TypeError('connection lost')
  let writes = 0
  const client = createHttpClient({ fetchImpl: async () => { writes++; throw cause } })
  await assert.rejects(client.post('/trips', {}), error => {
    assert.equal(error.message, 'Unable to reach the server')
    assert.equal(error.status, 0)
    assert.equal(error.cause, cause)
    assert.equal(error.requestAttempted, true)
    return true
  })
  assert.equal(writes, 1)
})

test('unreadable 201 response remains an attempted mutation, not a preparation failure', async () => {
  let writes = 0
  const client = createHttpClient({ fetchImpl: async () => {
    writes++
    return new Response('{invalid', { status: 201, headers: { 'Content-Type': 'application/json' } })
  } })
  await assert.rejects(client.post('/trips', {}), error => {
    assert.equal(error.message, 'The server returned an unreadable response')
    assert.equal(error.status, 201)
    assert.equal(error.requestAttempted, true)
    assert.ok(error.cause instanceof SyntaxError)
    return true
  })
  assert.equal(writes, 1)
})

test('mutation HTTP rejection preserves status and data with attempt metadata', async () => {
  let writes = 0
  const data = { code: 'INVALID_DATES' }
  const client = createHttpClient({ fetchImpl: async () => {
    writes++
    return jsonResponse({ success: false, message: 'Check trip dates', data }, { status: 400 })
  } })
  await assert.rejects(client.post('/trips', {}), error => {
    assert.equal(error.message, 'Check trip dates')
    assert.equal(error.status, 400)
    assert.deepEqual(error.data, data)
    assert.equal(error.requestAttempted, true)
    return true
  })
  assert.equal(writes, 1)
})

test('an ApiError from fetch retains its fields but cannot claim the mutation was unattempted', async () => {
  const cause = new TypeError('transport failed')
  const client = createHttpClient({ fetchImpl: async () => {
    throw new ApiError('Transport unavailable', { status: 503, data: { code: 'OFFLINE' }, cause, requestAttempted: false })
  } })
  await assert.rejects(client.post('/trips', {}), error => {
    assert.equal(error.message, 'Transport unavailable')
    assert.equal(error.status, 503)
    assert.deepEqual(error.data, { code: 'OFFLINE' })
    assert.equal(error.cause, cause)
    assert.equal(error.requestAttempted, true)
    return true
  })
})
