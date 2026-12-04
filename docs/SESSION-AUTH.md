# SCRUM-19: Session state and logout

This supplements the existing API contract. Authentication continues to use the
server session and the browser's session cookie. No user ID or authentication
flag in browser storage grants access.

## GET /api/auth/me

Requires an authenticated session. Returns 200 with the existing ApiResponse
wrapper and data containing `id`, `email`, and `displayName`. Passwords and
hashes are excluded. Responds with `Cache-Control: no-store`. Returns 401 for
an anonymous session or a session whose user no longer exists.

## POST /api/auth/logout

Requires an authenticated session and a valid CSRF token; no body. Invalidates
that entire session, including its session-backed CSRF token, clears the current
security context, and returns 204. With a valid CSRF token, an already expired
authenticated session returns 401, which the frontend treats as already signed out.
A missing or invalid CSRF token returns 403 with `CSRF_INVALID`.
A network error does not falsely report successful logout.

## Existing POST /api/auth/login

Request and response shapes are unchanged. Successful login rotates the
session ID, records authenticatedUserId, and clears the pre-login CSRF token.
Login requires a valid CSRF token. Invalid credentials do not establish a new
authenticated session.

## Frontend behavior

- Restore identity from /auth/me on app startup and window focus.
- Render display name (or email) and Logout for authenticated users.
- Protect /trips and its nested pages before mounting trip content.
- Redirect unauthenticated users to login with the original path/query/hash.
- Carry the destination through registration and back to login.
- Accept only internal return paths; reject external URLs and auth loops.
- Clear visible authenticated state after a protected API returns 401.
- Show retry on session lookup/network failure rather than reporting logout.
- Remount page content when the authenticated user changes.

The frontend guard supports navigation; backend API authorization remains
mandatory. CSRF protection is enabled; see [CSRF.md](CSRF.md) for details.
The shared frontend API client fetches a fresh token before every write request,
including login and logout. After logout invalidates the session and its token,
the next write fetches a token against the new session. Failed writes are not
replayed automatically.

## Verification

Run AuthSessionIntegrationTest and the complete backend suite. Run frontend
build, lint and tests. Manually verify login, refresh, logout, protected direct
URLs, failed logout while offline, session expiry, and window-focus refresh.
Verify invitation -> login/register -> same invitation with the integrated
SCRUM-29 invitation route.
