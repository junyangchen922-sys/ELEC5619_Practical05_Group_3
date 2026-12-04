import { travellerLabel } from '../trips/memberCount'
import { subscribeTripRefresh } from '../trips/tripRefresh'
import { COVER_READY, coverFields, coverEventMatches } from '../covers/useAutomaticTripCover'
import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { apiClient } from '../api/httpClient'
import { MagnifyingGlass, ArrowRight, ArrowUpRight, Plus, SuitcaseRolling } from '@phosphor-icons/react'
import { visibleTrips, tripStatus } from './tripListView.js'

import { TripCover } from '../components/TripCover'

function formatDate(dateString) {
  if (!dateString) {
    return ''
  }

  const date = new Date(`${dateString}T00:00:00`)

  return new Intl.DateTimeFormat('en-AU', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  }).format(date)
}

export function TripListPage() {
  const navigate = useNavigate()
  const location = useLocation()

  const [trips, setTrips] = useState([])
  const [isLoading, setIsLoading] = useState(true)
  const [error, setError] = useState('')
  const [category, setCategory] = useState('upcoming')
  const [query, setQuery] = useState('')
  const [reload, setReload] = useState(0)
  const [tripNotice, setTripNotice] = useState('')
  const consumedNotice = useRef(null)
  useEffect(() => {
    const state = location.state
    if (!state || (!Object.hasOwn(state, 'tripDeletion') && !Object.hasOwn(state, 'tripUnavailableMessage')) || consumedNotice.current === location.key) return
    consumedNotice.current = location.key
    const { tripDeletion, tripUnavailableMessage, ...remaining } = state
    if (typeof tripDeletion?.name === 'string' && tripDeletion.name) {
      setTripNotice(`“${tripDeletion.name}” was deleted for everyone.`)
    } else if (typeof tripUnavailableMessage === 'string') {
      setTripNotice(tripUnavailableMessage)
    }
    navigate({ pathname: location.pathname, search: location.search, hash: location.hash }, {
      replace: true,
      state: Object.keys(remaining).length ? remaining : null,
    })
  }, [location, navigate])
  useEffect(() => {
    const update = event => setTrips(current => current.map(trip => coverEventMatches(trip, event.detail) ? { ...trip, ...coverFields(event.detail) } : trip))
    window.addEventListener(COVER_READY, update)
    return () => window.removeEventListener(COVER_READY, update)
  }, [])
  const filtered = visibleTrips(trips, category, query)
  const [featured, ...remaining] = filtered

  useEffect(() => {
    let isMounted = true
    setIsLoading(true)
    setError('')

    async function loadTrips() {

      try {
        const response = await apiClient.get('/trips')

        if (isMounted) {
          setTrips(response.data || [])
          setError('')
        }
      } catch (err) {
        if (!isMounted) {
          return
        }

        if (err.status === 401) {
          navigate('/login', { replace: true })
          return
        }

        setError(err.message || 'Unable to load your trips.')
      } finally {
        if (isMounted) {
          setIsLoading(false)
        }
      }
    }

    const stop = subscribeTripRefresh(loadTrips, { immediate: true })

    return () => { isMounted = false; stop() }
  }, [navigate, reload])

  return <section aria-labelledby="my-trips-heading">
    <header className="page-title"><h1 id="my-trips-heading">My trips</h1><Link className="btn primary" to="/trips/new"><Plus size={17}/>Create a trip</Link></header>
    {location.state?.membershipMessage&&<p role="status" className="notice">{location.state.membershipMessage}</p>}
    {tripNotice && <div role="status" className="notice"><span>{tripNotice}</span>{' '}<button type="button" className="text-link" aria-label="Dismiss trip notice" onClick={() => setTripNotice('')}>Dismiss</button></div>}
    <div className="collection-toolbar"><div className="mini-tabs" role="group" aria-label="Filter trips">{['upcoming','past'].map(c=><button key={c} aria-pressed={category===c} onClick={()=>setCategory(c)}>{c==='upcoming'?'Current & upcoming':'Past'}</button>)}</div><label className="search"><MagnifyingGlass size={18}/><input type="search" aria-label="Search your trips" placeholder="Search trips" value={query} onChange={e=>setQuery(e.target.value)}/></label></div>
    {error?<div className="empty-state" role="alert"><h2>Unable to load trips</h2><p>{error}</p><button className="btn primary" onClick={()=>setReload(r=>r+1)}>Try again</button></div>:isLoading?<p className="empty-state" role="status">Loading your journeys…</p>:featured?<>
      <article className="collection-feature"><div><span className="eyebrow">01 / {tripStatus(featured).toUpperCase()}</span><h2>{featured.name}</h2><p className="location-line">{featured.destination}</p><p className="trip-date">{formatDate(featured.startDate)} — {formatDate(featured.endDate)} <span>·</span> {travellerLabel(featured.memberCount)}</p><Link className="btn text" to={`/trips/${featured.id}`}>Open trip <ArrowUpRight size={18}/></Link></div><Link className="collection-image" to={`/trips/${featured.id}`} aria-label={`Open ${featured.name}`}><TripCover trip={featured}/><span className="image-corner"><ArrowUpRight size={22}/></span></Link></article>
      <div className="trip-list">{remaining.map((trip,i)=><Link className="trip-list-row" to={`/trips/${trip.id}`} key={trip.id}><span className="ordinal">{String(i+2).padStart(2,'0')}</span><TripCover trip={trip}/><div><h3>{trip.name}</h3><p>{trip.destination} · {formatDate(trip.startDate)} — {formatDate(trip.endDate)}</p></div><span className="theme-dot" style={{background:trip.coverTheme?.accent}}/><ArrowUpRight size={20}/></Link>)}</div>
      <Link className="new-journey-line" to="/trips/new"><span><Plus size={22}/></span><div><h3>Create a trip</h3></div><ArrowRight size={21}/></Link>
    </>:<div className="empty-state"><SuitcaseRolling size={44}/><h2>{query?'No matching journeys.':category==='past'?'Your memories are still ahead.':'Where will you go next?'}</h2><p>{query?'Try another destination or trip name.':'Start with a destination. Make the rest together.'}</p>{query?<button className="btn primary" onClick={()=>setQuery('')}>Clear search</button>:<Link className="btn primary" to="/trips/new">Create a trip <Plus size={16}/></Link>}</div>}
  </section>
}
