import { travellerLabel } from '../trips/memberCount'
import { notifyTripUpdated, subscribeTripRefresh } from '../trips/tripRefresh'
import { X, WarningCircle } from '@phosphor-icons/react'
import { useSession } from '../auth/useSession'
import { DesignDialog } from './DesignFlow'
import { useEffect, useRef, useState } from 'react'
import { apiClient } from '../api/httpClient'
import { MemberAvatar } from './MemberAvatar'
import './MemberUi.css'

const label = (member) => member.displayName || `User ${member.userId}`
const amount = (value) => new Intl.NumberFormat('en-AU', {
  style: 'currency', currency: 'AUD',
}).format(Math.abs(Number(value)))

export function TripMembersPanel({ tripId, owner, onCountChange }) {
  const { user } = useSession()
  const [members, setMembers] = useState([])
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const pending = useRef(false)
  const active = useRef(false)
  const requestVersion = useRef(0)
  const [loaded, setLoaded] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const [selection, setSelection] = useState(null)

  useEffect(() => { if (loaded) onCountChange?.(members.length) }, [members.length, loaded, onCountChange])

  async function refresh() {
    const version = ++requestVersion.current
    try {
      const result = await apiClient.get(`/trips/${tripId}/members`)
      if (active.current && version === requestVersion.current) {
        setMembers(result.data || [])
        setLoaded(true)
        setError('')
      }
    } catch (err) {
      if (active.current && version === requestVersion.current) {
        if (err.status === 403 || err.status === 404) {
          setMembers([])
          setLoaded(false)
          setSelection(null)
          setMessage('')
        }
        setError(err.message || 'Unable to load members.')
      }
      throw err
    } finally {
      if (active.current && version === requestVersion.current) setLoading(false)
    }
  }

  useEffect(() => {
    active.current = true
    setMembers([])
    setLoaded(false)
    setLoading(true)
    setError('')
    const stop = subscribeTripRefresh(refresh, { tripId, immediate: true })
    return () => { active.current = false; requestVersion.current++; stop() }
  }, [tripId])

  async function run(operation) {
    if (pending.current) return
    pending.current = true
    setBusy(true)
    setError('')
    setMessage('')
    try {
      await operation()
    } catch (err) {
      setError(err.message || 'Unable to update members. Please try again.')
    } finally {
      pending.current = false
      setBusy(false)
    }
  }

  function preview(member) {
    run(async () => {
      setSelection(null)
      try {
        const result = await apiClient.get(`/trips/${tripId}/members/${member.userId}/removal-preview`)
        // What is still owed, not what the ledger recorded: removal waits on
        // money settlement has not already cleared.
        setSelection({ member, balance: result.data.outstandingBalance })
      } catch (err) {
        if (err.status === 404) await refresh()
        throw err
      }
    })
  }

  function confirm() {
    // The balance shown came from the preview and may be stale; the server
    // recomputes it and refuses a removal that is no longer settled.
    if (Number(selection.balance) !== 0) {
      return
    }
    run(async () => {
      try {
        await apiClient.delete(`/trips/${tripId}/members/${selection.member.userId}`)
      } catch (err) {
        if (err.status === 409 || err.status === 404) {
          setSelection(null)
          await refresh()
        }
        throw err
      }
      const removed = selection.member
      requestVersion.current++
      setMembers(current => current.filter(member => member.userId !== removed.userId))
      setSelection(null)
      setMessage(`${label(removed)} has been removed. Their historical records remain.`)
      notifyTripUpdated(tripId)
    })
  }

  return (
    <section className="trip-members-panel" aria-labelledby="trip-members-title" aria-busy={busy}>
      {loaded && <div className="members-intro"><div className="avatar-cluster">{members.slice(0,5).map(member=><MemberAvatar key={member.userId} tripId={tripId} member={member} />)}</div><p id="trip-members-title">Your travel group.</p><span>{travellerLabel(members.length)}</span></div>}
      {loading ? <p role="status">Loading members…</p> : <div className="members-list">{members.map(member=><article key={member.userId}><MemberAvatar tripId={tripId} member={member} className="medium" /><div><h2>{label(member)}{member.userId===user?.id && <small>You</small>}</h2><p>{member.isOwner?'Keeping the journey together.':'Along for the adventure.'}</p></div><span className="member-role">{member.isOwner?'Trip owner':'Member'}</span>{owner&&!member.isOwner&&<button className="icon-btn" aria-label={`Remove ${label(member)}`} disabled={busy||Boolean(selection)} onClick={()=>preview(member)}><X size={17}/></button>}</article>)}</div>}
      {selection && (
        <DesignDialog title="Remove member?" closeDisabled={busy} onClose={() => { if (!busy) setSelection(null) }}>
          <div className="member-removal-confirmation">
            <div className="removal-identity"><MemberAvatar tripId={tripId} member={selection.member} /><div><strong>{label(selection.member)}</strong><span>Member</span></div></div>
            <p>{label(selection.member)} will lose access to this trip. Their activities and expense records will remain.</p>
            {Number(selection.balance) !== 0 ? <>
              <div className="removal-balance"><WarningCircle size={30} weight="fill" aria-hidden="true" /><div><strong>Outstanding balance</strong><span>{Number(selection.balance) > 0 ? 'The group still owes this member' : 'This member still owes the group'}</span></div><strong className="removal-amount">{amount(selection.balance)}</strong></div>
              <p className="removal-note">Membership ends only once nothing is outstanding. Settle this balance in Settle up, then remove them.</p>
            </> : <p className="removal-settled">This member has no outstanding balance.</p>}
            {error && <p role="alert" className="member-removal-error">{error}</p>}
            <div className="member-removal-actions"><button className="btn secondary" type="button" disabled={busy} onClick={() => setSelection(null)}>Cancel</button><button className="btn member-danger member-remove-confirm" type="button" disabled={busy || Number(selection.balance) !== 0} onClick={confirm}>{busy ? 'Removing…' : 'Remove member'}</button></div>
          </div>
        </DesignDialog>
      )}
      {error && !selection && <p role="alert" className="member-removal-error">{error}</p>}
      {message && <p role="status">{message}</p>}
    </section>
  )
}
