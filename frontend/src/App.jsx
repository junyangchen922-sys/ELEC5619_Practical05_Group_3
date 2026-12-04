import { useEffect } from 'react'
import { sessionStore } from './auth/sessionStore'
import { RouterProvider } from 'react-router-dom'
import { router } from './routes/router'



export default function App() {
  useEffect(() => {
    const refresh = () => { void sessionStore.refresh() }
    const expired = () => sessionStore.accept(null)
    refresh()
    window.addEventListener('focus', refresh)
    window.addEventListener('session-expired', expired)
    return () => {
      window.removeEventListener('focus', refresh)
      window.removeEventListener('session-expired', expired)
    }
  }, [])
  return <RouterProvider router={router} />
}
