import { ArrowRight, Eye, EyeSlash } from '@phosphor-icons/react'

import { normalizeEmail, normalizePassword, registrationError } from '../auth/registrationRules'
import { safeRedirect } from '../auth/sessionStore'
import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { apiClient } from '../api/httpClient'
import { AuthBrandPanel } from '../components/AuthBrandPanel'
import './PlanningForms.css'

export function RegisterPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const redirectTo = safeRedirect(location.state?.redirectTo)

  const [displayName, setDisplayName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [passwordVisible, setPasswordVisible] = useState(false)
  const [error, setError] = useState('')
  const [isSubmitting, setIsSubmitting] = useState(false)

  async function handleSubmit(event) {
    event.preventDefault()
    setError('')

    const validationError = registrationError({ email, password, displayName })
    if (validationError) {
      setError(validationError)
      return
    }

    setIsSubmitting(true)

    try {
      await apiClient.post('/auth/register', {
        email: normalizeEmail(email),
        password: normalizePassword(password),
        displayName: displayName.trim() || null,
      })

      navigate('/login', {
        state: {
          message: 'Account created successfully. Please sign in.',
          redirectTo,
        },
      })
    } catch (err) {
      setError(err.message || 'Unable to create account.')
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <main className="auth-page auth-page-register">
      <AuthBrandPanel register />

      <section className="auth-form-side">
        <div className="auth-form-wrap">
          <h1>Let’s begin<br /><em>something good.</em></h1>

          <p className="auth-form-subtitle">
            Create an account and make room for a journey.
          </p>

          <form className="auth-form" onSubmit={handleSubmit}>
            <label htmlFor="displayName">Display name (optional)</label>
            <input
              id="displayName"
              maxLength={100}
              name="displayName"
              type="text"
              placeholder="Your name"
              autoComplete="nickname"
              value={displayName}
              onChange={(event) => setDisplayName(event.target.value)}
              disabled={isSubmitting}
            />

            <label htmlFor="email">Email</label>
            <input
              id="email"
              maxLength={255}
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
              className="register-password-input"
              aria-describedby="password-rules"
              autoComplete="new-password"
              name="password"
              type={passwordVisible ? 'text' : 'password'}
              placeholder="Enter your password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              disabled={isSubmitting}
              required
            />
            <button type="button" className="auth-password-toggle" aria-label={passwordVisible ? 'Hide password' : 'Show password'} aria-pressed={passwordVisible} disabled={isSubmitting} onClick={() => setPasswordVisible(visible => !visible)}>{passwordVisible ? <Eye size={21} aria-hidden="true" /> : <EyeSlash size={21} aria-hidden="true" />}</button>
            </div>

            <ul id="password-rules" className="register-password-hints">
              <li>At least 6 characters.</li>
              <li>No spaces within the password.</li>
              <li>Leading and trailing spaces are removed.</li>
            </ul>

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
              <span>{isSubmitting ? 'Creating account...' : 'Create account'}</span><ArrowRight size={24} aria-hidden="true" />
            </button>
          </form>

          <p className="auth-switch">
            <span>Already have an account?</span> <Link to="/login" state={{ redirectTo }}>Log in <ArrowRight size={22} aria-hidden="true" /></Link>
          </p>
        </div>
      </section>
    </main>
  )
}
