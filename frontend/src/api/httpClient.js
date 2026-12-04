const DEFAULT_BASE_URL = '/api'

function getConfiguredBaseUrl() {
  return import.meta.env?.VITE_API_BASE_URL || DEFAULT_BASE_URL
}

function joinUrl(baseUrl, path) {
  const normalizedBaseUrl = baseUrl.replace(/\/$/, '')
  const normalizedPath = path.startsWith('/') ? path : `/${path}`

  return `${normalizedBaseUrl}${normalizedPath}`
}

function isBodyInit(body) {
  return (
    typeof body === 'string' ||
    body instanceof Blob ||
    body instanceof FormData ||
    body instanceof URLSearchParams ||
    body instanceof ArrayBuffer ||
    ArrayBuffer.isView(body)
  )
}

async function readResponseBody(response) {
  if (response.status === 204) {
    return null
  }

  const contentType = response.headers.get('content-type') || ''

  if (contentType.includes('application/json')) {
    return response.json()
  }

  const text = await response.text()
  return text || null
}

export class ApiError extends Error {
  constructor(message, { status = 0, data = null, cause, requestAttempted } = {}) {
    super(message, { cause })
    this.name = 'ApiError'
    this.status = status
    this.data = data
    // True means fetch was invoked, not that the request reached the server.
    // Undefined preserves uncertainty for errors constructed by legacy callers.
    this.requestAttempted = requestAttempted
  }
}

export function createHttpClient({
  baseUrl = getConfiguredBaseUrl(),
  fetchImpl = globalThis.fetch,
} = {}) {
  if (typeof fetchImpl !== 'function') {
    throw new TypeError('A fetch implementation is required')
  }

  async function request(path, options = {}) {
    const { body, headers: customHeaders, ...requestOptions } = options
    const headers = new Headers(customHeaders)
    let requestBody = body

    if (body !== undefined && body !== null && !isBodyInit(body)) {
      requestBody = JSON.stringify(body)

      if (!headers.has('Content-Type')) {
        headers.set('Content-Type', 'application/json')
      }
    }

    const method = (requestOptions.method || 'GET').toUpperCase()
    if (!['GET', 'HEAD', 'OPTIONS', 'TRACE'].includes(method)) {
      // Fetch against the current session each time, including after login/logout.
      // Never replay a mutation automatically when a request fails.
      try {
        const result = await request('/auth/csrf', { method: 'GET', cache: 'no-store', signal: requestOptions.signal })
        const token = result?.data
        if (token?.headerName !== 'X-CSRF-TOKEN' || typeof token.token !== 'string' || !token.token) {
          throw new ApiError('Unable to prepare a secure request. Please try again.')
        }
        headers.set(token.headerName, token.token)
      } catch (error) {
        // The token GET may have run, but this outer mutation has not.
        throw new ApiError(error?.message || 'Unable to prepare a secure request. Please try again.', {
          status: error?.status ?? 0,
          data: error?.data ?? null,
          cause: error,
          requestAttempted: false,
        })
      }
    }

    let response

    try {
      response = await fetchImpl(joinUrl(baseUrl, path), {
        credentials: 'include',
        ...requestOptions,
        headers,
        body: requestBody,
      })
    } catch (error) {
      if (error instanceof ApiError) {
        throw new ApiError(error.message, {
          status: error.status,
          data: error.data,
          cause: error.cause ?? error,
          requestAttempted: true,
        })
      }

      throw new ApiError('Unable to reach the server', { cause: error, requestAttempted: true })
    }

    if (response.status === 401 && path !== '/auth/login' && path !== '/auth/me' &&
        path !== '/auth/logout' && typeof window !== 'undefined') {
      window.dispatchEvent(new Event('session-expired'))
    }

    let payload

    try {
      payload = await readResponseBody(response)
    } catch (error) {
      throw new ApiError('The server returned an unreadable response', {
        status: response.status,
        cause: error,
        requestAttempted: true,
      })
    }

    if (!response.ok || payload?.success === false) {
      const message =
        (typeof payload === 'object' && payload?.message) ||
        (typeof payload === 'string' && payload) ||
        `Request failed with status ${response.status}`

      throw new ApiError(message, {
        status: response.status,
        data: payload?.data ?? null,
        requestAttempted: true,
      })
    }

    return payload
  }

  return {
    request,
    get: (path, options) => request(path, { ...options, method: 'GET' }),
    post: (path, body, options) =>
      request(path, { ...options, method: 'POST', body }),
    put: (path, body, options) =>
      request(path, { ...options, method: 'PUT', body }),
    patch: (path, body, options) =>
      request(path, { ...options, method: 'PATCH', body }),
    delete: (path, options) => request(path, { ...options, method: 'DELETE' }),
  }
}

export const apiClient = createHttpClient()

export function apiUrl(path) {
  return joinUrl(getConfiguredBaseUrl(), path)
}
