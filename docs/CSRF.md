# INFRA-4: session-based CSRF protection

## Contract

GET /api/auth/csrf is public and responds with Cache-Control: no-store:

```json
{"success":true,"message":"CSRF token","data":{"headerName":"X-CSRF-TOKEN","token":"<masked session token>"}}
```

Keep the session cookie and send the returned header on each unsafe request. CSRF also protects anonymous registration and login, any future logout endpoint. A token does not authenticate a user or grant access to a trip. Invalid or missing tokens return HTTP 403 with data.code CSRF_INVALID before the business operation runs. With a valid token, unauthenticated protected requests still return 401.

The frontend fetches a token before every mutation, including FormData requests, and does not automatically replay a failed mutation. This adds one small GET per write and avoids retaining tokens across session changes. The server uses Spring's HttpSessionCsrfTokenRepository and its default XOR masking. Successful controller-based login clears the old token after rotating the session ID; a future logout endpoint must invalidate its session. No token is stored in localStorage and no CORS permissions are broadened.

Reference: https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html

## Integration and validation

This change is based directly on main (c487315), independently of SCRUM-19 and SCRUM-17.
It changes login only to rotate the session ID and clear the pre-login CSRF token.
The current main does not expose logout or current-user endpoints; those remain in SCRUM-19.
When integrating SCRUM-19, preserve the token clearing on login and its session invalidation on logout.

All frontend writes use the shared HTTP client. Newly merged invitation redemption tests
also provide valid tokens. Seven dedicated CSRF tests use real endpoint tokens to check
missing, invalid and cross-session tokens, registration, login token rotation and authentication.
Run the full backend suite after applying. Future write endpoint tests must supply CSRF tokens.
