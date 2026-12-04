import { useTripWeather } from '../weather/useTripWeather'
import { chronologicalActivities } from '../trips/activityOrder'
import { DayWeather } from '../weather/DayWeather'
import { TripMembersPage } from './TripMembersPage'
import { useAutomaticTripCover } from '../covers/useAutomaticTripCover'
import { TripDestinationPicker } from '../components/TripDestinationPicker'
import { TripEditDialog } from '../components/TripEditDialog'
import { TripThemeDialog } from '../components/TripThemeDialog'
import { DeleteTripDialog } from '../components/DeleteTripDialog'
import { travellerLabel } from '../trips/memberCount'
import { shiftedTripDay, tripDatesChanged } from '../trips/dateSelection'
import { notifyTripUpdated, subscribeTripRefresh } from '../trips/tripRefresh'
import { uploadTripCover } from '../api/tripCover'
import { ArrowUpRight, Plus, ArrowDown, MapPin, Pause, Play } from '@phosphor-icons/react'
import { useCallback, useEffect, useRef, useState } from 'react'
import {
  Link,
  useNavigate,
  useLocation,
  useParams,
} from 'react-router-dom'
import { DesignDialog, DayTabs } from '../components/DesignFlow'
import { TripCover, CoverPicker } from '../components/TripCover'

import { apiClient } from '../api/httpClient'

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

function formatDateRange(startDate, endDate) {
  if (!startDate || !endDate) {
    return 'Dates not available'
  }

  return `${formatDate(startDate)} – ${formatDate(endDate)}`
}

function formatBudget(value) {
  if (value === null || value === undefined) {
    return 'Not set'
  }

  return `$${Number(value).toLocaleString('en-AU', {
    maximumFractionDigits: 2,
  })}`
}

export function TripDetailPage() {
  const { tripId } = useParams()
  const navigate = useNavigate()
  const location = useLocation()
  const [editOpen, setEditOpen] = useState(false)
  const [themeOpen, setThemeOpen] = useState(false)
  const [deleteOpen, setDeleteOpen] = useState(false)
  const [savedMessage, setSavedMessage] = useState('')
  const [refreshError, setRefreshError] = useState('')
  const tripRef = useRef(null)
  const requestSerial = useRef(0)
  const [selectedDay,setSelectedDay]=useState('')
  const [expanded,setExpanded]=useState(null)
  const [destinationOpen,setDestinationOpen]=useState(false)
  const [destinationBusy,setDestinationBusy]=useState(false)
  const [paused,setPaused]=useState(()=>window.matchMedia('(prefers-reduced-motion: reduce)').matches)
  const [coverReading, setCoverReading] = useState(false)
  const [cover, setCover] = useState(null)
  const [coverOpen, setCoverOpen] = useState(false)
  const [coverBusy, setCoverBusy] = useState(false)
  const [coverError, setCoverError] = useState('')
  const [activities, setActivities] = useState([])
  const [activitiesError, setActivitiesError] = useState('')
  const [activitiesLoading, setActivitiesLoading] = useState(true)
  const membersOpen = location.pathname.endsWith('/members') || location.hash === '#members'

  async function saveCover() {
    if (!cover || coverBusy || coverReading) return
    setCoverBusy(true)
    setCoverError('')
    try {
      const result = await uploadTripCover(tripId, cover)
      requestSerial.current += 1
      acceptTrip(result.data)
      notifyTripUpdated(tripId)
      setCover(null)
      setCoverOpen(false)
    } catch (err) { setCoverError(err.message || 'Unable to save cover.') }
    finally { setCoverBusy(false) }
  }

  const [storedTrip, setTrip] = useState(null)
  const automaticCover = useAutomaticTripCover(storedTrip)
  const trip = automaticCover.trip
  const weather = useTripWeather(tripId, trip ? `${trip.startDate}:${trip.endDate}:${trip.destination}:${trip.destinationLocation?.latitude}:${trip.destinationLocation?.longitude}` : '')
  const [isLoading, setIsLoading] = useState(true)
  const [error, setError] = useState(null)

  const acceptTrip = useCallback(nextTrip => {
    const previous = tripRef.current
    tripRef.current = nextTrip
    setTrip(nextTrip)
    setSelectedDay(current => shiftedTripDay(current, previous, nextTrip))
    if (tripDatesChanged(previous, nextTrip)) setExpanded(null)
  }, [])

  function themeSaved(nextTrip) {
    requestSerial.current += 1
    acceptTrip(nextTrip)
    setThemeOpen(false)
    setSavedMessage('Trip colours saved.')
    notifyTripUpdated(tripId)
  }

  function tripSaved(nextTrip) {
    // Discard any GET started before this successful write.
    requestSerial.current += 1
    acceptTrip(nextTrip)
    setEditOpen(false)
    setSavedMessage('Trip details saved.')
    setActivitiesLoading(true)
    notifyTripUpdated(tripId)
  }

  function tripDeleted(deletedTrip) {
    requestSerial.current += 1
    // The destination mounts and fetches a fresh list. Refreshing this deleted
    // route first could replace its success notice with a background 404.
    navigate('/trips', { replace: true, state: { tripDeletion: { tripId: deletedTrip.id, name: deletedTrip.name } } })
  }

  useEffect(() => {
    let active = true
    tripRef.current = null
    setTrip(null)
    setSelectedDay('')
    setIsLoading(true)
    setError(null)
    setRefreshError('')
    setSavedMessage('')
    setActivitiesLoading(true)
    setActivitiesError('')

    async function refresh() {
      const serial = ++requestSerial.current
      const [tripResult, activityResult] = await Promise.allSettled([
        apiClient.get(`/trips/${tripId}`),
        apiClient.get(`/trips/${tripId}/activities`),
      ])
      if (!active || serial !== requestSerial.current) return
      if (tripResult.status === 'fulfilled') {
        acceptTrip(tripResult.value.data)
        setError(null)
        setRefreshError('')
      } else {
        const cause = tripResult.reason
        if (cause.status === 401) {
          navigate('/login', { replace: true })
        } else if (cause.status === 403 || cause.status === 404 || !tripRef.current) {
          setError({
            title: cause.status === 403 ? 'Access denied' : cause.status === 404 ? 'Trip not found' : 'Unable to load trip',
            message: cause.status === 403 ? 'You do not have access to this trip.' : cause.status === 404 ? 'This trip does not exist or may have been removed.' : cause.message || 'Please try again later.',
          })
        } else {
          setRefreshError('Trip details could not be refreshed. The information below may be out of date.')
        }
      }
      if (activityResult.status === 'fulfilled') {
        setActivities(activityResult.value.data || [])
        setActivitiesError('')
      } else {
        setActivitiesError('Activities could not be loaded. Open the itinerary to retry.')
      }
      setActivitiesLoading(false)
      setIsLoading(false)
    }

    const unsubscribe = subscribeTripRefresh(refresh, { tripId, immediate: true })
    return () => { active = false; requestSerial.current += 1; unsubscribe() }
  }, [acceptTrip, navigate, tripId])

  if (isLoading) return <p className="empty-state" role="status">Loading your journey…</p>

  if (error) {
    return (
      <section className="trip-workspace">
        <div className="trip-detail-error">
          <span
            className="trip-detail-error-icon"
            aria-hidden="true"
          >
            !
          </span>

          <h1>{error.title}</h1>
          <p>{error.message}</p>

          <Link
            className="trip-back-button"
            to="/trips"
          >
            Back to My Trips
          </Link>
        </div>
      </section>
    )
  }

  if (!trip) {
    return null
  }

  const day=selectedDay||trip.startDate
  const items=chronologicalActivities(activities.filter(a=>a.activityDate===day))
  const dayIndex=Math.round((Date.parse(day)-Date.parse(trip.startDate))/86400000)+1
  const coverDialog=coverOpen&&<DesignDialog title="Your destination cover" closeDisabled={coverBusy || coverReading} onClose={()=>{if(!coverBusy && !coverReading)setCoverOpen(false)}}><CoverPicker value={cover} onChange={setCover} onBusyChange={setCoverReading} disabled={coverBusy}/>{trip.coverCreditUrl&&<p className="quiet"><a href={trip.coverCreditUrl} target="_blank" rel="noreferrer">{trip.coverCredit||'Photo & licence'} ↗</a></p>}{coverError&&<p role="alert">{coverError}</p>}<button className="btn primary" disabled={!cover||coverBusy||coverReading} onClick={saveCover}>{coverBusy?'Saving…':'Save cover'}</button>{!trip.hasCoverImage&&<Link className="text-link" to={`/trips/new?resume=${trip.id}`}>Find a destination photograph</Link>}</DesignDialog>
  if(membersOpen) return <TripMembersPage />
  return <>
    <section className={`trip-hero ${paused ? 'paused' : ''}`}>
      <div className="hero-photo"><div className={`motion-scene ${paused ? 'motion-paused' : ''}`}><TripCover trip={trip} /></div></div>
      <div className="hero-shade" />
      <div className="hero-inner">
        <h1>{trip.destinationCity || trip.destination?.split(',')[0] || trip.name}</h1>
        <button className="journey-cue" onClick={() => document.getElementById('journey')?.scrollIntoView({ behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth' })}><span>View itinerary</span><i><ArrowDown size={21} /></i></button>
        <div className="hero-meta">
          <div><strong>{formatDateRange(trip.startDate, trip.endDate)}</strong><div className="hero-trip-caption"><small>{trip.name}</small>{trip.owner && <button type="button" className="text-link hero-edit-trip" onClick={() => { setSavedMessage(''); setEditOpen(true) }}>Edit trip</button>}</div></div>
          <div>{trip.owner ? <button className="destination-button" onClick={() => setDestinationOpen(true)}><MapPin size={14} />{trip.destination}<ArrowUpRight size={13} /></button> : <span>{trip.destination}</span>}<Link to={`/trips/${tripId}/members`}>{travellerLabel(trip.memberCount)}</Link></div>
          <div className="hero-controls">{trip.owner && <><button type="button" onClick={() => setCoverOpen(true)}>Change cover</button><button type="button" onClick={() => { setSavedMessage(''); setThemeOpen(true) }}>Theme</button></>}<button className="icon-btn motion-toggle" aria-label={paused ? 'Play background motion' : 'Pause background motion'} onClick={() => setPaused(!paused)}>{paused ? <Play size={18} /> : <Pause size={18} />}</button></div>
        </div>
      </div>
    </section>
    <div className="overview-body reading-body" id="journey">
      {savedMessage && <p className="notice" role="status">{savedMessage}</p>}
      {refreshError && <p className="notice error" role="alert">{refreshError} <button type="button" className="text-link" onClick={() => notifyTripUpdated(tripId)}>Retry</button></p>}
      {themeOpen && trip.owner && <TripThemeDialog trip={trip} onClose={() => setThemeOpen(false)} onSaved={themeSaved} />}
      {editOpen && trip.owner && <TripEditDialog trip={trip} onClose={() => setEditOpen(false)} onSaved={tripSaved} />}
      {deleteOpen && trip.owner && <DeleteTripDialog trip={trip} onClose={() => setDeleteOpen(false)} onDeleted={tripDeleted} />}
      {destinationOpen&&<DesignDialog title="Destination details" closeDisabled={destinationBusy} onClose={()=>{if(!destinationBusy)setDestinationOpen(false)}}><TripDestinationPicker trip={trip} onBusyChange={setDestinationBusy} onSaved={t=>{requestSerial.current+=1;acceptTrip(t);setDestinationOpen(false);notifyTripUpdated(tripId)}}/></DesignDialog>}
      <DayTabs trip={trip} value={day} onChange={d=>{setSelectedDay(d);setExpanded(null)}}/>
      <section className="overview-chapter" key={day}><div className="chapter-heading"><span className="eyebrow">DAY {String(dayIndex).padStart(2,'0')} / {new Date(day+'T12:00:00').toLocaleDateString('en-AU',{weekday:'long'})}</span><h2>{items.length?'Your day, taking shape.':'A day to call your own.'}</h2><p>{formatDate(day)}</p>{trip.interests&&<p className="quiet">{trip.interests}</p>}</div><div className="chapter-list"><div className="plans-label"><span>{items.length} plans</span></div>{activitiesLoading?<p role="status">Loading activities…</p>:activitiesError?<p role="alert">{activitiesError}</p>:items.length?items.map(a=><article key={a.id}><button className="chapter-activity" onClick={()=>setExpanded(expanded===a.id?null:a.id)} aria-expanded={expanded===a.id}><time>{a.startTime?.slice(0,5)||'Anytime'}</time><span><strong>{a.name}</strong><small>{a.activityType?.toLowerCase()}{a.locationName?` · ${a.locationName}`:''}</small></span><Plus size={17}/></button>{expanded===a.id&&<p className="chapter-note">{a.notes||a.description||'Open the itinerary to view and edit this activity.'}</p>}</article>):<div className="chapter-empty"><p>Leave a little room for possibility.</p><Link className="text-link" to={`/trips/${tripId}/draft`} state={{recommendationContext:location.state?.recommendationContext}}>Plan with AI <ArrowUpRight size={16}/></Link></div>}<Link className="text-link" to={`/trips/${tripId}/itinerary`}>Add a plan <Plus size={16}/></Link></div></section>
      <div className="overview-tail"><DayWeather tripId={tripId} day={weather.forDate(day)} weather={weather} /><Link to={`/trips/${tripId}/map`}><small>YOUR DESTINATION</small><strong>{trip.destination} <ArrowUpRight size={16}/></strong></Link><Link to={`/trips/${tripId}/budget`}><small>GROUP BUDGET</small><strong>{formatBudget(trip.groupBudget)} <ArrowUpRight size={16}/></strong></Link><Link to={`/trips/${tripId}/album`}><small>SHARED ALBUM</small><strong>Your trip moments <ArrowUpRight size={16}/></strong></Link></div>
      {trip.owner && <section className="trip-delete-area" aria-label="Delete this trip"><p>No longer need this trip? Deleting it removes it for everyone.</p><button type="button" className="text-link trip-delete-entry" onClick={() => setDeleteOpen(true)}>Delete trip</button></section>}
    </div>{coverDialog}
  </>
}
