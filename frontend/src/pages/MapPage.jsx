import { ReferencePlaceMap } from '../components/ReferencePlaceMap'
import { ArrowRight, MapPin } from '@phosphor-icons/react'
import { DayTabs, Breadcrumb } from '../components/DesignFlow'
import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { ApiError, apiClient } from '../api/httpClient'
import { useTripWeather } from '../weather/useTripWeather'
import { DayWeather } from '../weather/DayWeather'
import { PlaceAutocomplete } from '../components/PlaceAutocomplete'
import { chronologicalActivities } from '../trips/activityOrder'
import { subscribeTripRefresh } from '../trips/tripRefresh'
import { shiftedTripDay, tripDatesChanged } from '../trips/dateSelection'

function hasCoordinates(activity) {
  const latitude = Number(activity.latitude)
  const longitude = Number(activity.longitude)
  return activity.latitude != null && activity.longitude != null &&
    Number.isFinite(latitude) && Number.isFinite(longitude) &&
    latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180
}

export function MapPage() {
  const { tripId } = useParams()
  const [selectedStop, setSelectedStop] = useState(null)
  const [panel, setPanel] = useState('stops')
  const [trip, setTrip] = useState(null)
  const [date, setDate] = useState('')
  const dateRef = useRef(date)
  dateRef.current = date
  const mapRequest = useRef(0)
  const [mapRevision, setMapRevision] = useState(0)
  const [activities, setActivities] = useState([])
  const [mapError, setMapError] = useState('')
  const weather = useTripWeather(tripId, trip ? `${trip.startDate}:${trip.endDate}:${trip.destination}:${trip.destinationLocation?.latitude}:${trip.destinationLocation?.longitude}` : '')
  const destinationPosition = useMemo(() => trip?.destinationLocation ? [[trip.destinationLocation.latitude, trip.destinationLocation.longitude]] : [], [trip])
  const [query, setQuery] = useState('')
  const [selectedPlace, setSelectedPlace] = useState(null)
  const [resolvingActivity, setResolvingActivity] = useState(null)
  const placeSearchRef = useRef(null)
  const [saving, setSaving] = useState(false)
  const savingRef = useRef(false)
  const refreshDayRef = useRef(null)
  const mounted = useRef(false)
  useEffect(() => { mounted.current = true; return () => { mounted.current = false } }, [])
  const [actionError, setActionError] = useState('')
  const [message, setMessage] = useState('')

  useEffect(() => {
    let cancelled = false
    let previousTrip = null
    const refresh = async () => {
      try {
        const response = await apiClient.get(`/trips/${tripId}`)
        if (cancelled) return
        const nextTrip = response.data
        const changed = tripDatesChanged(previousTrip, nextTrip)
        const previous = previousTrip
        previousTrip = nextTrip
        setTrip(nextTrip)
        setDate(current => shiftedTripDay(current, previous, nextTrip))
        if (changed) {
          mapRequest.current++
          setActivities([])
          setMapRevision(current => current + 1)
        }
      } catch (error) { if (!cancelled) setMapError(error.message) }
    }
    const stop = subscribeTripRefresh(refresh, { tripId, immediate: true })
    return () => { cancelled = true; stop(); mapRequest.current++ }
  }, [tripId])

  async function loadMapDay(selectedDate) {
    const request = ++mapRequest.current
    const response = await apiClient.get(`/trips/${tripId}/map?date=${selectedDate}`)
    if (request === mapRequest.current && selectedDate === dateRef.current) {
      setActivities(chronologicalActivities(response.data?.activities ?? []))
      setMapError('')
    }
  }

  useEffect(() => {
    if (!date) return
    let cancelled = false
    const refresh = async () => {
      if (savingRef.current) return
      const request = ++mapRequest.current
      try {
        const response = await apiClient.get(`/trips/${tripId}/map?date=${date}`)
        if (!cancelled && request === mapRequest.current) {
          setActivities(chronologicalActivities(response.data?.activities ?? []))
          setMapError('')
        }
      } catch (error) {
        if (!cancelled && request === mapRequest.current) setMapError(error.message)
      }
    }
    refreshDayRef.current = refresh
    const stop = subscribeTripRefresh(refresh, { tripId, immediate: true })
    return () => { cancelled = true; stop(); mapRequest.current++; refreshDayRef.current = null }
  }, [tripId, date, mapRevision])

  useEffect(() => {
    setSelectedStop(current => activities.some(activity => activity.id === current && hasCoordinates(activity)) ? current : null)
  }, [activities])

  const located = useMemo(() => activities.filter(hasCoordinates), [activities])
  const unlocated = activities.filter((activity) => !hasCoordinates(activity))
  const searchNear = located.at(-1) ?? trip?.destinationLocation
  const positions = useMemo(() => located.map((activity) =>
    [Number(activity.latitude), Number(activity.longitude)]), [located])

  useEffect(() => {
    if (resolvingActivity) placeSearchRef.current?.focus()
  }, [resolvingActivity])

  function changeQuery(value) {
    setQuery(value)
    setSelectedPlace(null)
  }

  function resolveLocation(activity) {
    setPanel('search')
    setResolvingActivity(activity)
    changeQuery('')
    setActionError('')
  }

  function changeDay(value) {
    if (saving) return
    setSelectedStop(null)
    setDate(value)
    setActivities([])
    setResolvingActivity(null)
    changeQuery('')
    setMessage('')
    setActionError('')
  }

  const displayPositions = useMemo(() => selectedPlace && hasCoordinates(selectedPlace)
    ? [...positions, [Number(selectedPlace.latitude), Number(selectedPlace.longitude)]]
    : positions, [positions, selectedPlace])

  async function savePlace() {
    if (!selectedPlace || !date || savingRef.current) return
    savingRef.current = true
    setSaving(true)
    setActionError('')
    setMessage('')
    try {
      if (resolvingActivity) {
        await apiClient.put(`/trips/${tripId}/activities/${resolvingActivity.id}`, {
          name: resolvingActivity.name,
          activityType: resolvingActivity.activityType,
          activityDate: resolvingActivity.activityDate,
          startTime: resolvingActivity.startTime,
          locationName: selectedPlace.name,
          latitude: selectedPlace.latitude,
          longitude: selectedPlace.longitude,
          notes: resolvingActivity.notes,
          version: resolvingActivity.version,
        })
        if (!mounted.current) return
        setMessage(`Location updated for ${resolvingActivity.name}.`)
      } else {
        await apiClient.post(`/trips/${tripId}/activities`, {
          name: selectedPlace.name,
          activityType: 'ATTRACTION',
          activityDate: date,
          startTime: null,
          locationName: selectedPlace.name,
          latitude: selectedPlace.latitude,
          longitude: selectedPlace.longitude,
          notes: null,
        })
        if (!mounted.current) return
        setMessage(`${selectedPlace.name} added to ${date}.`)
      }
      setSelectedPlace(null)
      setResolvingActivity(null)
      changeQuery('')
      try { await loadMapDay(date) }
      catch { if (mounted.current) setMapError('Saved successfully, but the map could not refresh. Refresh the map to see the latest stops.') }
    } catch (error) {
      if (!mounted.current) return
      setActionError(error instanceof ApiError && error.status === 409
        ? 'This activity changed while you were resolving its location. Cancel location editing, then reopen it from the refreshed map and try again.'
        : error.message)
    } finally {
      savingRef.current = false
      if (mounted.current) setSaving(false)
    }
  }

  const itineraryUrl = `/trips/${tripId}/itinerary${date ? `?date=${encodeURIComponent(date)}` : ''}`

  return (
    <main className="journey-map-page design-map"><Breadcrumb trip={trip} label="Map" />
      <header className="journey-map-header">
        <div>

          <h1>Map</h1>
          <p>Your day, place by place.</p>
        </div>
        <Link className="design-outline-action" to={itineraryUrl}>Open itinerary <ArrowRight size={18} /></Link>
      </header>

      <div className="map-day-row">
        <DayTabs trip={trip} value={date} onChange={changeDay} />
        {/* Every marker shown belongs to the selected day, so the forecast for that
            day is stated once here rather than repeated on each marker. */}
        <DayWeather tripId={tripId} day={weather.forDate(date)} weather={weather} />
      </div>

      {mapError && <p role="alert" className="map-feedback">{mapError}</p>}
      <button type="button" className="text-link" disabled={saving || !date} onClick={() => refreshDayRef.current?.()}>Refresh map</button>
      {message && <p role="status" className="map-feedback map-success">{message}</p>}
      {actionError && <p role="alert" className="map-feedback">{actionError}</p>}

      <div className="journey-map-grid">
        <div className="map-main-column"><section className="map-panel" aria-label="Daily itinerary map">
          {(displayPositions.length > 0 || destinationPosition.length > 0) ? <ReferencePlaceMap className="journey-map-canvas" activities={selectedPlace ? [...located, {...selectedPlace,id:"search-preview"}] : located} active={selectedPlace ? "search-preview" : selectedStop} onSelect={setSelectedStop} center={trip?.destinationLocation} /> : <div className="map-coordinate-empty"><MapPin size={44} /><h2>No mapped stops yet</h2><p>{activities.length ? 'Add a location to a planned activity to see it on the map.' : 'Find a place and add your first stop for this day.'}</p><button type="button" className="design-outline-action" onClick={() => { setPanel('search'); window.requestAnimationFrame(() => document.getElementById('place-search')?.focus()) }}>Find a place <ArrowRight size={18} /></button></div>}
          <footer className="map-route-footer"><strong>{located.length} mapped stops · {date}</strong><span>{positions.length > 1 ? 'Saved place locations · distances and routes are not calculated.' : 'Stops with a saved location appear on the map.'}</span></footer>
        </section>
        {!!unlocated.length && <div className="map-location-alert"><MapPin size={24} /><span>{unlocated.length === 1 ? `${unlocated[0].name} needs a location.` : `${unlocated.length} activities need a location.`}</span><button type="button" disabled={saving} onClick={() => resolveLocation(unlocated[0])}>Add location <ArrowRight size={18} /></button></div>}
        </div>

        <aside className="map-sidebar">
          <section className="map-card map-workspace-card">
            {resolvingActivity ? <header className="map-resolve-heading"><h2>Add location</h2><strong>{resolvingActivity.name}</strong><p>{date}{resolvingActivity.startTime ? ` · ${resolvingActivity.startTime.slice(0, 5)}` : ''}</p></header> : <nav className="map-panel-tabs" aria-label="Map panel"><button type="button" aria-pressed={panel === 'stops'} onClick={() => setPanel('stops')}>Day stops</button><button type="button" aria-pressed={panel === 'search'} onClick={() => setPanel('search')}>Find a place</button></nav>}
            {panel === 'stops' && !resolvingActivity ? <>
              <h2>{date && new Date(`${date}T12:00:00`).toLocaleDateString('en-AU', {weekday:'long',day:'numeric',month:'short'})}</h2>
              {!activities.length && <p className="map-muted">No activities yet. Search for a place to start planning.</p>}
              <ol className="map-activity-list">{activities.map((activity) => <li key={activity.id}><span className="map-stop-number">{hasCoordinates(activity) ? located.findIndex(item => item.id === activity.id) + 1 : <MapPin size={17} />}</span><div><small>{activity.startTime?.slice(0, 5) || 'Anytime'}</small><button className="map-select-stop" aria-pressed={selectedStop === activity.id} disabled={!hasCoordinates(activity)} onClick={() => setSelectedStop(activity.id)}>{activity.name}</button><span>{activity.locationName || 'No location added'}</span>{!hasCoordinates(activity) && <><time dateTime={activity.activityDate || date}>{activity.activityDate || date}</time><Link to={`/trips/${tripId}/itinerary?editActivity=${activity.id}`}>Resolve in itinerary</Link></>}{!hasCoordinates(activity) && <button type="button" disabled={saving} onClick={() => resolveLocation(activity)}>Add location <ArrowRight size={16} /></button>}</div></li>)}</ol>
              <Link className="map-manual-link" to={itineraryUrl}>Edit day in itinerary <ArrowRight size={17} /></Link>
            </> : <>
              <label htmlFor="place-search">{resolvingActivity ? 'Search for the activity location' : 'Search places'}</label>
              <PlaceAutocomplete key={resolvingActivity?.id ?? 'new-place'} id="place-search"
                inputRef={placeSearchRef} searchOnMount near={searchNear} value={query} onChange={changeQuery}
                onSelect={setSelectedPlace} placeholder="Search a place or address"
                unavailableMessage="Place search is temporarily unavailable. You can still add an activity manually." />
              {selectedPlace && <div className="map-selected-place"><h2>{selectedPlace.name}</h2><span>{selectedPlace.description}</span><small>Selected place</small><p>{resolvingActivity ? `This updates the location for ${resolvingActivity.name}.` : `This adds an attraction to ${date}. You can edit its time in the itinerary.`}</p><button type="button" disabled={saving} onClick={savePlace}>{saving ? 'Saving…' : resolvingActivity ? 'Save location' : 'Add to this day'}</button></div>}
              {resolvingActivity && <button type="button" className="map-cancel design-outline-action" disabled={saving} onClick={() => { setResolvingActivity(null); changeQuery(''); setPanel('stops') }}>Cancel</button>}
              <p className="map-muted">You can also <Link to={itineraryUrl}>add an activity manually</Link>.</p>
            </>}
          </section>
        </aside>
      </div>
    </main>
  )
}
