import { Plus, Users, ArrowUpRight } from '@phosphor-icons/react'
import { DesignDialog } from '../components/DesignFlow'
import { useEffect, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import { apiClient } from '../api/httpClient'
import { LeaveTripPanel } from '../components/LeaveTripPanel'
import { TripInvitationPanel } from '../components/TripInvitationPanel'
import { TripMembersPanel } from '../components/TripMembersPanel'
import { subscribeTripRefresh } from '../trips/tripRefresh'

export function TripMembersPage() {
  const { tripId } = useParams()
  const [searchParams, setSearchParams] = useSearchParams()
  const [inviteOpen,setInviteOpen]=useState(false)
  const [inviteBusy, setInviteBusy] = useState(false)
  const [result, setResult] = useState({ tripId: null, trip: null, error: '' })
  const trip = result.tripId === tripId ? result.trip : null
  const error = result.tripId === tripId ? result.error : ''

  useEffect(() => {
    let active = true
    setInviteOpen(false)
    setInviteBusy(false)
    const stop = subscribeTripRefresh(() => apiClient.get(`/trips/${tripId}`)
      .then((response) => { if (active) setResult({ tripId, trip: response.data, error: '' }) })
      .catch((cause) => {
        if (!active) return
        setResult(previous => ({ tripId, trip: cause.status === 403 || cause.status === 404 ? null : previous.tripId === tripId ? previous.trip : null, error: cause.message || 'Unable to load this trip.' }))
        if (cause.status === 403 || cause.status === 404) setInviteOpen(false)
      }), { tripId, immediate: true })
    return () => { active = false; stop() }
  }, [tripId])

  useEffect(() => {
    if (!trip || searchParams.get('invite') !== '1') return
    setInviteOpen(true)
    const next = new URLSearchParams(searchParams)
    next.delete('invite')
    setSearchParams(next, { replace: true })
  }, [trip, searchParams, setSearchParams])

  return (
    <section className="trip-members-page">
      <div className="trip-breadcrumb"><Link to="/trips">My Trips</Link><span aria-hidden="true">›</span><span>Members</span></div>
      <header className="page-title"><h1>Members</h1><button className="btn primary" onClick={()=>setInviteOpen(true)} disabled={!trip}><Plus size={16}/>Invite someone</button></header>
      {error && <p role="alert">{error}</p>}
      {!trip && !error && <p role="status">Loading trip members…</p>}
      {trip && (
        <>
          {inviteOpen && <DesignDialog title="Invite someone" closeDisabled={inviteBusy} onClose={()=>{ if (!inviteBusy) setInviteOpen(false) }}><TripInvitationPanel key={`invitations-${tripId}`} tripId={tripId} owner={trip.owner === true} onBusyChange={setInviteBusy} /></DesignDialog>}
          <TripMembersPanel key={`members-${tripId}`} tripId={tripId} owner={trip.owner === true} />
          <div className="members-bottom"><Users size={26}/><p>Shared album</p><Link className="text-link" to={`/trips/${tripId}/album`}>Open the shared album <ArrowUpRight size={16}/></Link></div>
          {trip.owner === false && <LeaveTripPanel key={`leave-${tripId}`} tripId={tripId} />}
        </>
      )}
    </section>
  )
}
