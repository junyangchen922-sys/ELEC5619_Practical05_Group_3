# Frontend

React frontend for the AI-Powered Collaborative Trip Planner. The application is scaffolded with Vite and uses React Router for page-level navigation.

## Run locally

```bash
pnpm install
pnpm dev
```

Create a production build with `pnpm build` and run static checks with `pnpm lint`.

## HTTP client

Shared API calls use `src/api/httpClient.js`. The default client sends requests
to `/api`, includes the session cookie, serializes object bodies as JSON, and
converts backend or network failures into `ApiError` instances.

```js
import { apiClient, ApiError } from './api/httpClient'

try {
  const response = await apiClient.post('/auth/login', {
    email: 'traveller@example.com',
    password: 'Password123',
  })

  console.log(response.data)
} catch (error) {
  if (error instanceof ApiError) {
    console.error(error.status, error.message)
  }
}
```

Methods for `get`, `post`, `put`, `patch`, and `delete` are available. Feature
modules may pass additional fetch options, including temporary headers such as
`X-User-Id`, without changing the shared client.

During local development, Vite proxies `/api` to the Spring Boot server at
`http://localhost:8080`. Copy `.env.example` to `.env.local` only when the API
base path needs to be overridden. Run the client tests with `pnpm test`.

## Routes

| Route | Owner / purpose |
| --- | --- |
| `/login` | Accounts login page |
| `/trips` | Trip list |
| `/trips/:tripId` | Trip details and feature entry point |
| `/trips/:tripId/itinerary` | Itinerary page |

Unknown paths render the shared not-found page. The root path redirects to `/trips` until authentication-aware routing is introduced.

## Source structure

```text
src/
├── assets/       Static images and other bundled assets
├── components/   Reusable UI components without page-level routing
├── layouts/      Shared page shells rendered around route content
├── pages/        Route-level screen components
├── routes/       Central route definitions
├── App.jsx       Application router entry
└── main.jsx      React DOM bootstrap
```

Feature owners should add route-level screens under `pages/`, extract reusable UI into `components/`, and keep path definitions in `routes/router.jsx`. API integration is deliberately excluded from INFRA-1 and will be added after the backend response and error formats are agreed.
