import { normalizePassword, passwordError } from '../auth/registrationRules.js'
export const INTERESTS = ['Food', 'Nature', 'Culture']
export function accountError(form) {
  if (!form.displayName.trim()) return 'Display name is required.'
  if (form.displayName.trim().length > 100) return 'Display name must not exceed 100 characters.'
  if (form.departureCity.trim().length > 255) return 'Departure city must not exceed 255 characters.'
  if (!form.interests.every(value => INTERESTS.includes(value))) return 'Choose a supported interest.'
  return ''
}
export function changePasswordError(form) {
  const current = passwordError(form.currentPassword)
  if (current) return `Current password: ${current}`
  const next = passwordError(form.newPassword, 6)
  if (next) return `New password: ${next}`
  if (normalizePassword(form.newPassword) !== normalizePassword(form.confirmPassword)) return 'New passwords do not match.'
  if (normalizePassword(form.currentPassword) === normalizePassword(form.newPassword)) return 'Choose a password different from your current password.'
  return ''
}
