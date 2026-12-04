import { ArrowRight, Eye, EyeSlash } from '@phosphor-icons/react'
import { normalizeEmail, normalizePassword, passwordError } from '../auth/registrationRules'
import { safeRedirect, sessionStore } from '../auth/sessionStore'
import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { apiClient } from '../api/httpClient'
import { AuthBrandPanel } from '../components/AuthBrandPanel'
import './PlanningForms.css'

export function LoginPage() {
  const navigate = useNavigate()
  const location = useLocation()

  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [passwordVisible, setPasswordVisible] = useState(false)
  const [error, setError] = useState('')
  const [isSubmitting, setIsSubmitting] = useState(false)

  const redirectTo = safeRedirect(location.state?.redirectTo)

  const successMessage = location.state?.message

  async function handleSubmit(event) {
    event.preventDefault()
    setError('')

    if (!email.trim()) {
      setError('Email is required.')
      return
    }

    const validationError = passwordError(password)
    if (validationError) {
      setError(validationError)
      return
    }

    setIsSubmitting(true)

    try {
      const result = await apiClient.post('/auth/login', {
        email: normalizeEmail(email),
        password: normalizePassword(password),
      })

      sessionStore.accept(result.data)
      navigate(redirectTo, { replace: true })
    } catch (err) {
      setError(err.message || 'Unable to sign in.')
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <main className="auth-page">
      <AuthBrandPanel />

      <section className="auth-form-side">
        <div className="auth-form-wrap">
          <h1>Welcome<br /><em>back.</em></h1>

          <p className="auth-form-subtitle">
            Your people, your plans, your next adventure.
          </p>

          {successMessage && (
            <div className="auth-success" role="status">
              {successMessage}
            </div>
          )}

          <form className="auth-form" onSubmit={handleSubmit}>
            <label htmlFor="email">Email</label>
            <input
              id="email"
              name="email"
              type="email"
              placeholder="you@example.com"
              autoComplete="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              disabled={isSubmitting}
              required
            />

            <label htmlFor="password">Password</label>
            <div className="auth-password-field">
            <input
              id="password"
              name="password"
              type={passwordVisible ? 'text' : 'password'}
              placeholder="Enter your password"
              autoComplete="current-password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              disabled={isSubmitting}
              required
            />
            <button type="button" className="auth-password-toggle" aria-label={passwordVisible ? 'Hide password' : 'Show password'} aria-pressed={passwordVisible} disabled={isSubmitting} onClick={() => setPasswordVisible(visible => !visible)}>{passwordVisible ? <Eye size={21} aria-hidden="true" /> : <EyeSlash size={21} aria-hidden="true" />}</button>
            </div>

            {error && (
              <div className="auth-error" role="alert">
                {error}
              </div>
            )}

            <button
              className="btn auth-submit-button"
              type="submit"
              disabled={isSubmitting}
            >
              <span>{isSubmitting ? 'Logging in...' : 'Log in'}</span><ArrowRight size={24} aria-hidden="true" />
            </button>
          </form>

          <p className="auth-switch">
            <span>New around here?</span> <Link to="/register" state={{ redirectTo }}>Create an account <ArrowRight size={22} aria-hidden="true" /></Link>
          </p>
        </div>
      </section>
    </main>
  )
}
