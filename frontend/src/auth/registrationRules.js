export const normalizeEmail = (email) => email.trim().toLowerCase()
export const normalizePassword = (password) => password.replace(/^[\s\u0085]+|[\s\u0085]+$/gu, '')

export function passwordError(rawPassword, minimum = 0) {
  const password = normalizePassword(rawPassword)
  if (!password) return 'Password is required.'
  if (/[\s\u0085]/u.test(password)) return 'Password must not contain spaces or other whitespace.'
  if (Array.from(password).length < minimum) return `Password must contain at least ${minimum} characters.`
  if (new TextEncoder().encode(password).length > 72) return 'Password is too long. Use at most 72 UTF-8 bytes.'
  return ''
}

export function registrationError({ email, password, displayName }) {
  if (!email.trim()) return 'Email is required.'
  if (normalizeEmail(email).length > 255) return 'Email must not exceed 255 characters.'
  const error = passwordError(password, 6)
  if (error) return error
  if (displayName.trim().length > 100) return 'Display name must not exceed 100 characters.'
  return ''
}
