import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Eye, EyeSlash, ForkKnife, Mountains, Bank, Check } from '@phosphor-icons/react'
import { apiClient } from '../api/httpClient'
import { useSession } from '../auth/useSession'
import { sessionStore } from '../auth/sessionStore'
import { normalizePassword } from '../auth/registrationRules'
import { DesignDialog } from '../components/DesignFlow'
import { PlaceAutocomplete } from '../components/PlaceAutocomplete'
import { formatTripDestination } from '../pages/formatTripDestination'
import { AccountAvatar } from './AccountAvatar'
import { INTERESTS, accountError, changePasswordError } from './accountRules'

const emptyForm = { displayName: '', departureCity: '', interests: [] }
const asForm = data => ({ displayName: data.displayName || '', departureCity: data.departureCity || '', interests: data.interests || [] })
const icons = { Food: ForkKnife, Nature: Mountains, Culture: Bank }

function PasswordDialog({ onClose }) {
  const navigate = useNavigate()
  const [form, setForm] = useState({ currentPassword: '', newPassword: '', confirmPassword: '' })
  const [visible, setVisible] = useState({})
  const [busy, setBusy] = useState(false)
  const pending = useRef(false)
  const [error, setError] = useState('')
  async function submit(event) {
    event.preventDefault()
    if (pending.current) return
    const issue = changePasswordError(form)
    if (issue) { setError(issue); return }
    pending.current = true; setBusy(true); setError('')
    try {
      await apiClient.post('/account/password', Object.fromEntries(Object.entries(form).map(([key, value]) => [key, normalizePassword(value)])))
      sessionStore.accept(null)
      navigate('/login', { replace: true, state: { message: 'Password updated. Please sign in with your new password.' } })
    } catch (err) { setError(err.message || 'Unable to update your password.') }
    finally { pending.current = false; setBusy(false) }
  }
  return <DesignDialog title="Change password" closeDisabled={busy} onClose={() => { if (!pending.current) onClose() }}>
    <form className="account-password-form" onSubmit={submit} aria-busy={busy}>
      <p>Update the password you use to sign in.</p>
      {Object.entries({ currentPassword: 'Current password', newPassword: 'New password', confirmPassword: 'Confirm new password' }).map(([name, label]) => <label key={name} htmlFor={`account-${name}`}>{label}<div className="account-password-input"><input id={`account-${name}`} name={name} type={visible[name] ? 'text' : 'password'} autoComplete={name === 'currentPassword' ? 'current-password' : 'new-password'} value={form[name]} onChange={e => setForm(current => ({ ...current, [name]: e.target.value }))} disabled={busy} required /><button type="button" aria-label={`${visible[name] ? 'Hide' : 'Show'} ${label.toLowerCase()}`} aria-pressed={Boolean(visible[name])} onClick={() => setVisible(current => ({ ...current, [name]: !current[name] }))}>{visible[name] ? <Eye size={21} /> : <EyeSlash size={21} />}</button></div></label>)}
      <small>Use at least 6 characters without spaces, up to 72 UTF-8 bytes. Changing your password signs you out on all devices.</small>
      {error && <p className="account-error" role="alert">{error}</p>}
      <div className="account-dialog-actions"><button className="account-secondary" type="button" disabled={busy} onClick={onClose}>Cancel</button><button className="account-primary" type="submit" disabled={busy}>{busy ? 'Saving…' : 'Save password'}</button></div>
    </form>
  </DesignDialog>
}

export function AccountPage() {
  const session = useSession()
  const navigate = useNavigate()
  const [account, setAccount] = useState(null)
  const [form, setForm] = useState(emptyForm)
  const [loading, setLoading] = useState(true)
  const [loadAttempt, setLoadAttempt] = useState(0)
  const [busy, setBusy] = useState(false)
  const pending = useRef(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const [passwordOpen, setPasswordOpen] = useState(false)
  const photoInput = useRef(null)
  useEffect(() => {
    let active = true
    apiClient.get('/account', { cache: 'no-store' }).then(result => {
      if (active) { setAccount(result.data); setForm(asForm(result.data)); setError('') }
    }).catch(err => { if (active) setError(err.message || 'Unable to load your account.') })
      .finally(() => { if (active) setLoading(false) })
    return () => { active = false }
  }, [loadAttempt])
  const dirty = account && JSON.stringify(form) !== JSON.stringify(asForm(account))
  async function run(operation) {
    if (pending.current) return
    pending.current = true; setBusy(true); setError(''); setMessage('')
    try { await operation() } catch (err) { setError(err.message || 'Unable to save changes. Please try again.') }
    finally { pending.current = false; setBusy(false) }
  }
  function save(event) {
    event.preventDefault()
    const issue = accountError(form)
    if (issue) { setError(issue); return }
    run(async () => {
      const result = await apiClient.put('/account', { ...form, displayName: form.displayName.trim(), departureCity: form.departureCity.trim() })
      setAccount(result.data); setForm(asForm(result.data))
      sessionStore.accept({ ...sessionStore.getSnapshot().user, ...result.data })
      setMessage('Account changes saved.')
    })
  }
  function choosePhoto(event) {
    const file = event.target.files?.[0]; event.target.value = ''
    if (!file) return
    if (!['image/jpeg', 'image/png'].includes(file.type) || file.size > 2 * 1024 * 1024) { setError('Choose a JPEG or PNG up to 2 MB.'); return }
    run(async () => {
      const body = new FormData(); body.append('file', file)
      await apiClient.post('/account/avatar', body)
      setAccount(current => ({ ...current, hasAvatar: true }))
      sessionStore.accept({ ...sessionStore.getSnapshot().user, hasAvatar: true, avatarRevision: Date.now() })
      setMessage('Profile photo saved.')
    })
  }
  function removePhoto() {
    run(async () => {
      await apiClient.delete('/account/avatar')
      setAccount(current => ({ ...current, hasAvatar: false }))
      sessionStore.accept({ ...sessionStore.getSnapshot().user, hasAvatar: false, avatarRevision: Date.now() })
      setMessage('Profile photo removed.')
    })
  }
  function logout() { run(async () => { await sessionStore.logout(); navigate('/login', { replace: true }) }) }
  if (loading) return <p role="status">Loading your account…</p>
  if (!account) return <div role="alert"><p>{error}</p><button type="button" onClick={() => { setLoading(true); setLoadAttempt(value => value + 1) }}>Retry</button></div>
  return <section className="account-page" aria-labelledby="account-title">
    <form onSubmit={save}>
      <header className="account-heading"><div><p className="account-eyebrow">Account</p><h1 id="account-title">Account settings</h1><p>A few details to make every trip feel more like you.</p></div><div className="account-header-actions"><button type="button" className="account-secondary" disabled={!dirty || busy} onClick={() => { setForm(asForm(account)); setError(''); setMessage('') }}>Cancel</button><button className="account-primary" type="submit" disabled={!dirty || busy}>{busy ? 'Saving…' : 'Save changes'}</button></div></header>
      {error && <p className="account-error account-notice" role="alert">{error}</p>}
      {message && <p className="account-success account-notice" role="status">{message}</p>}
      <section className="account-section"><h2>Your profile</h2><div className="account-profile-grid"><div className="account-photo"><AccountAvatar user={session.user} /><input ref={photoInput} type="file" accept="image/jpeg,image/png" onChange={choosePhoto} disabled={busy} hidden /><button className="account-secondary" type="button" disabled={busy} onClick={() => photoInput.current.click()}>Change photo</button>{account.hasAvatar && <button className="account-text-button" type="button" onClick={removePhoto} disabled={busy}>Remove photo</button>}<small>JPEG or PNG, up to 2 MB.<br />Photo changes save immediately.</small></div><div className="account-profile-fields"><label htmlFor="account-name">Display name<input id="account-name" autoComplete="nickname" maxLength={100} value={form.displayName} onChange={e => setForm(current => ({ ...current, displayName: e.target.value }))} disabled={busy} required /></label><label htmlFor="account-email">Email address<input id="account-email" type="email" value={account.email} readOnly /><small>Your sign-in email cannot be changed here.</small></label></div></div></section>
      <section className="account-section"><h2>Travel preferences</h2><div className="account-preference-grid"><fieldset className="account-departure" disabled={busy}><label htmlFor="account-departure">Usual departure city</label><PlaceAutocomplete id="account-departure" value={form.departureCity} onChange={value => setForm(current => ({ ...current, departureCity: value }))} formatSelection={formatTripDestination} maxLength={255} disabled={busy} placeholder="Search for a city" /></fieldset></div><p className="account-field-label">Interests</p><div className="account-interests" role="group" aria-label="Travel interests">{INTERESTS.map(interest => { const Icon = icons[interest]; const selected = form.interests.includes(interest); return <button key={interest} type="button" aria-pressed={selected} disabled={busy} onClick={() => setForm(current => ({ ...current, interests: current.interests.includes(interest) ? current.interests.filter(value => value !== interest) : [...current.interests, interest] }))}>{selected ? <Check size={22} /> : <Icon size={22} />} {interest}</button> })}</div><small>Your saved departure city and interests prefill trip planning. Interests are kept with your chosen trip for activity drafts.</small></section>
    </form>
    <section className="account-section account-security"><div><h2>Account security</h2><p>Manage your password and sign-in.</p></div><div><button className="account-secondary" type="button" disabled={busy} onClick={() => setPasswordOpen(true)}>Change password</button><button className="account-logout" type="button" disabled={busy} onClick={logout}>Log out</button></div></section>
    {passwordOpen && <PasswordDialog onClose={() => setPasswordOpen(false)} />}
  </section>
}
