import { ItineraryPlacePreview } from '../components/ItineraryPlacePreview'
import { MapPin, ForkKnife, Bed, Train, Compass, Plus } from '@phosphor-icons/react'
import { useEffect, useRef, useState } from 'react'
import { Link, useParams, useSearchParams, useLocation, useNavigate } from 'react-router-dom'
import { ApiError, apiClient } from '../api/httpClient'
import { DraftPanel } from '../draft/DraftPanel'
import { DraftAcceptanceNotice } from '../draft/DraftAcceptanceNotice'
import { ReviewPanel } from '../review/ReviewPanel'
import { useTripWeather } from '../weather/useTripWeather'
import { DayTabs, Breadcrumb, DesignDialog } from '../components/DesignFlow'
import { DayWeather, WeatherNotice } from '../weather/DayWeather'
import { PlaceAutocomplete } from '../components/PlaceAutocomplete'
import { subscribeTripRefresh } from '../trips/tripRefresh'
import { shiftedTripDay } from '../trips/dateSelection'
import { chronologicalActivities } from '../trips/activityOrder'

const activityIcons = { ATTRACTION: MapPin, DINING: ForkKnife, ACCOMMODATION: Bed, TRANSPORT: Train, OTHER: Compass }

const initialForm = {
  name: '',
  activityType: 'ATTRACTION',
  activityDate: '',
  startTime: '',
  locationName: '',
  latitude: '',
  longitude: '',
  notes: '',
}

export function ItineraryPage() {
  const { tripId } = useParams()
  const pageLocation=useLocation(),pageNavigate=useNavigate()
  const planningPage=pageLocation.pathname.endsWith('/draft')?'draft':pageLocation.pathname.endsWith('/review')?'review':'itinerary'
  const planningTabs=<nav className="section-tabs" aria-label="Itinerary sections">{[['itinerary','Your itinerary'],['draft','AI draft'],['review','Review the plan']].map(([path,label])=><Link className={planningPage===path?'current':''} key={path} to={`/trips/${tripId}/${path}`}>{label}</Link>)}</nav>
  const [searchParams, setSearchParams] = useSearchParams()

  const [trip, setTrip] = useState(null)
  const [selectedDay, setSelectedDay] = useState(searchParams.get('date') || '')
  const [previewId, setPreviewId] = useState(null)
  const [expandedId, setExpandedId] = useState(null)
  const [formOpen, setFormOpen] = useState(false)
  const tripRefresh = useRef(null)
  const activityRequest = useRef(0)
  useEffect(() => {
    let active = true
    let previousTrip = null
    let request = 0
    const refresh = async ({ forceActivities = false } = {}) => {
      const currentRequest = ++request
      try {
        const result = await apiClient.get(`/trips/${tripId}`)
        if (!active || currentRequest !== request) return false
        const nextTrip = result.data
        const previous = previousTrip
        if (previous || forceActivities) {
          const activityRevision = ++activityRequest.current
          const latest = await apiClient.get(`/trips/${tripId}/activities`)
          if (!active || currentRequest !== request) return false
          if (activityRevision === activityRequest.current) {
            setActivities(chronologicalActivities(latest.data ?? []))
            setLoadError('')
            setLoading(false)
          }
        }
        previousTrip = nextTrip
        setTrip(nextTrip)
        setSelectedDay(current => shiftedTripDay(current, previous, nextTrip))
        // Editing inputs deliberately retain their original versions;
        // a remote shift must never silently replace another member's work.
        return true
      } catch (error) {
        if (active && currentRequest === request) setLoadError(error.message)
        return false
      }
    }
    tripRefresh.current = refresh
    const stop = subscribeTripRefresh(refresh, { tripId, immediate: true })
    return () => { active = false; request++; activityRequest.current++; stop(); tripRefresh.current = null }
  }, [tripId])
  const [activities, setActivities] = useState([])
  const [form, setForm] = useState(initialForm)

  const [editingActivity, setEditingActivity] = useState(null)
  const locationSearchRef = useRef(null)
  const focusLocationOnEdit = useRef(false)
  const handledDeepLink = useRef('')
  const [focusActivityId, setFocusActivityId] = useState(null)

  const [loading, setLoading] = useState(true)
  const [submitting, setSubmitting] = useState(false)
  const [deletingActivityId, setDeletingActivityId] = useState(null)

  const [loadError, setLoadError] = useState('')
  const weather = useTripWeather(tripId, trip ? `${trip.startDate}:${trip.endDate}:${trip.destination}:${trip.destinationLocation?.latitude}:${trip.destinationLocation?.longitude}` : '')
  const [actionError, setActionError] = useState('')
  const [duplicateConflict, setDuplicateConflict] = useState(null)
  const [highlightedActivityId, setHighlightedActivityId] = useState(null)
  const [message, setMessage] = useState('')
  const [conflict, setConflict] = useState(null)
  const feedbackRef = useRef(null)
  const duplicateFeedbackRef = useRef(null)
  const [otherMembers, setOtherMembers] = useState([])
  const [presenceUnavailable, setPresenceUnavailable] = useState(false)
  const [changeBadge, setChangeBadge] = useState(false)
  const presenceRevision = useRef(null)

  useEffect(() => {
    if (!formOpen || (!actionError && !conflict)) return
    const frame = window.requestAnimationFrame(() => {
      feedbackRef.current?.focus({ preventScroll: true })
      feedbackRef.current?.scrollIntoView?.({ behavior: 'smooth', block: 'nearest' })
    })
    return () => window.cancelAnimationFrame(frame)
  }, [formOpen, actionError, conflict])

  function viewConflictingActivity() {
    // A native modal makes the page behind it inert. Show the saved activity
    // inside the editor so checking a duplicate never loses the pending input.
    if (formOpen) {
      duplicateFeedbackRef.current?.focus({ preventScroll: true })
      duplicateFeedbackRef.current?.scrollIntoView?.({ behavior: 'smooth', block: 'nearest' })
      return
    }
    const id = duplicateConflict?.conflictingActivityId
    if (id == null) return
    const activity = activities.find(item => item.id === id)
    if (activity) setSelectedDay(activity.activityDate)
    setHighlightedActivityId(id)
    window.requestAnimationFrame(() => {
    const target = document.getElementById(`itinerary-activity-${id}`)
    if (!target) {
      setActionError('The conflicting activity is no longer visible. Refresh the itinerary.')
      return
    }
    target.scrollIntoView({ behavior: 'smooth', block: 'center' })
    target.focus({ preventScroll: true })
    })
  }

  async function loadActivities() {
    const request = ++activityRequest.current
    setLoading(true)
    setLoadError('')

    try {
      const result = await apiClient.get(`/trips/${tripId}/activities`)
      if (request !== activityRequest.current) return null
      setActivities(chronologicalActivities(result.data ?? []))
      return result.data ?? []
    } catch (error) {
      if (request === activityRequest.current) setLoadError(error.message)
    } finally {
      if (request === activityRequest.current) setLoading(false)
    }
  }

  useEffect(() => {
    let active = true
    const request = ++activityRequest.current
    setLoading(true)
    apiClient.get(`/trips/${tripId}/activities`)
      .then((result) => {
        if (!active || request !== activityRequest.current) return
        const loadedActivities = chronologicalActivities(result.data ?? [])
        setActivities(loadedActivities)
        setLoadError('')
        setLoading(false)
      })
      .catch((error) => {
        if (!active || request !== activityRequest.current) return
        setLoadError(error.message)
        setLoading(false)
      })
    return () => { active = false }
  }, [tripId])

  useEffect(() => {
    if (planningPage !== 'itinerary' || loading || loadError || String(trip?.id) !== String(tripId)) return
    const deepLink = `${tripId}:${pageLocation.key}`
    if (handledDeepLink.current === deepLink) return
    handledDeepLink.current = deepLink
    const editId = searchParams.get('editActivity')
    const activityId = editId || searchParams.get('activity')
    const date = searchParams.get('date')
    if (date) setSelectedDay(shiftedTripDay(date, null, trip))
    if (!activityId) return
    const activity = activities.find(item => String(item.id) === activityId)
    if (!activity) {
      setActionError('This activity could not be found in the itinerary. It may have been removed.')
      return
    }
    setSelectedDay(activity.activityDate)
    setPreviewId(activity.id)
    setExpandedId(activity.id)
    setHighlightedActivityId(activity.id)
    if (editId) {
      focusLocationOnEdit.current = true
      startEdit(activity, true)
      setSearchParams(current => {
        const next = new URLSearchParams(current)
        next.delete('editActivity')
        return next
      }, { replace: true })
    } else {
      setFocusActivityId(activity.id)
    }
  }, [activities, loading, loadError, trip, tripId, planningPage, pageLocation.key, searchParams, setSearchParams])

  useEffect(() => {
    if (focusActivityId == null || formOpen || planningPage !== 'itinerary') return
    const target = document.getElementById(`itinerary-activity-${focusActivityId}`)
    if (!target || target.querySelector('.timeline-trigger')?.getAttribute('aria-expanded') !== 'true') return
    target.scrollIntoView?.({ behavior: 'smooth', block: 'center' })
    target.focus({ preventScroll: true })
    setFocusActivityId(null)
  }, [focusActivityId, selectedDay, expandedId, formOpen, planningPage])

  useEffect(() => {
    let active = true
    let polling = false
    presenceRevision.current = null

    async function pollPresence() {
      if (polling || !active) return
      polling = true
      try {
        const since = presenceRevision.current
        const suffix = since == null ? '' : `?since=${since}`
        const response = await apiClient.post(`/trips/${tripId}/presence${suffix}`, {})
        if (!active) return
        setOtherMembers(response.data?.otherMembers ?? [])
        setPresenceUnavailable(false)
        if (response.data?.changedByAnotherMember) {
          setChangeBadge(true)
          void tripRefresh.current?.({ forceActivities: true })
        }
        presenceRevision.current = response.data?.revision ?? since
      } catch {
        if (active) {
          setOtherMembers([])
          setPresenceUnavailable(true)
        }
      } finally {
        polling = false
      }
    }

    pollPresence()
    const timer = window.setInterval(pollPresence, 10000)
    return () => {
      active = false
      window.clearInterval(timer)
      apiClient.delete(`/trips/${tripId}/presence`).catch(() => {})
    }
  }, [tripId])

  async function refreshAfterChange() {
    if (await tripRefresh.current?.({ forceActivities: true })) setChangeBadge(false)
  }

  function handleChange(event) {
    const { name, value } = event.target

    setForm((current) => ({
      ...current,
      [name]: value,
    }))
  }

  function handleLocationChange(value) {
    setForm((current) => ({
      ...current,
      locationName: value,
      ...(value !== current.locationName ? { latitude: '', longitude: '' } : {}),
    }))
  }

  function handlePlaceSelect(place) {
    setForm((current) => ({
      ...current,
      locationName: place.name,
      latitude: String(place.latitude),
      longitude: String(place.longitude),
    }))
  }

  function startEdit(activity, resolveLocation = false) {
    setFormOpen(true)
    setSelectedDay(activity.activityDate)

    setEditingActivity(activity)

    setForm({
      name: activity.name ?? '',
      activityType: activity.activityType ?? 'OTHER',
      activityDate: activity.activityDate ?? '',
      startTime: activity.startTime
        ? activity.startTime.slice(0, 5)
        : '',
      locationName: resolveLocation ? '' : activity.locationName ?? '',
      latitude:
        resolveLocation || activity.latitude === null ||
        activity.latitude === undefined
          ? ''
          : String(activity.latitude),
      longitude:
        resolveLocation || activity.longitude === null ||
        activity.longitude === undefined
          ? ''
          : String(activity.longitude),
      notes: activity.notes ?? '',
    })

    setActionError('')
    setDuplicateConflict(null)
    setHighlightedActivityId(null)
    setMessage('')
    setConflict(null)
  }

  useEffect(() => {
    if (editingActivity && focusLocationOnEdit.current) {
      locationSearchRef.current?.focus()
      focusLocationOnEdit.current = false
    }
  }, [editingActivity])

  function cancelEdit() {
    setFormOpen(false)
    setEditingActivity(null)
    setForm(initialForm)
    setActionError('')
    setDuplicateConflict(null)
    setHighlightedActivityId(null)
    setMessage('')
    setConflict(null)
  }

  async function showConflict(kind, target, localInput) {
    try {
      const result = await apiClient.get(`/trips/${tripId}/activities`)
      const latest = chronologicalActivities(result.data ?? [])
      setActivities(latest)
      setConflict({
        kind,
        target,
        localInput,
        current: latest.find((activity) => activity.id === target.id) ?? null,
      })
    } catch {
      setConflict({ kind, target, localInput, current: null, unavailable: true })
    }
    setDuplicateConflict(null)
    setHighlightedActivityId(null)
    setActionError('The itinerary changed while you were working. Review the conflict below.')
  }

  async function deleteActivity(activity, requireConfirmation = true) {
    const confirmed = !requireConfirmation || window.confirm(
      `Delete "${activity.name}" from the itinerary?`,
    )

    if (!confirmed) {
      return
    }

    setDeletingActivityId(activity.id)
    setActionError('')
    setDuplicateConflict(null)
    setHighlightedActivityId(null)
    setMessage('')

    try {
      await apiClient.delete(`/trips/${tripId}/activities/${activity.id}?version=${activity.version}`)

      if (editingActivity?.id === activity.id) {
        setFormOpen(false)
        setEditingActivity(null)
        setForm(initialForm)
      }

      setMessage('Activity deleted successfully.')
      setConflict(null)

      await loadActivities()
    } catch (error) {
      if (error instanceof ApiError && (error.status === 409 || error.status === 404)) {
        await showConflict('delete', activity, null)
      } else {
        setDuplicateConflict(null)
        setHighlightedActivityId(null)
        setActionError(error.message)
      }
    } finally {
      setDeletingActivityId(null)
    }
  }

  function formPayload() {
    return {
      name: form.name,
      activityType: form.activityType,
      activityDate: form.activityDate,
      startTime: form.startTime || null,
      locationName: form.locationName,
      latitude:
        form.latitude === ''
          ? null
          : Number(form.latitude),
      longitude:
        form.longitude === ''
          ? null
          : Number(form.longitude),
      notes: form.notes || null,
    }
  }

  async function saveActivity(activity = editingActivity, version = activity?.version) {
    setSubmitting(true)
    setActionError('')
    setDuplicateConflict(null)
    setHighlightedActivityId(null)
    setMessage('')
    const basePayload = formPayload()

    try {
      if (activity) {
        await apiClient.put(`/trips/${tripId}/activities/${activity.id}`, {
          ...basePayload,
          version,
        })
      } else {
        await apiClient.post(`/trips/${tripId}/activities`, basePayload)
      }

      setMessage(
        activity
          ? 'Activity updated successfully.'
          : 'Activity added successfully.',
      )

      setEditingActivity(null)
      setFormOpen(false)
      setForm(initialForm)
      setConflict(null)

      await loadActivities()
    } catch (error) {
      if (activity && error instanceof ApiError &&
          (error.status === 409 || error.status === 404)) {
        await showConflict('edit', activity, basePayload)
      } else {
        setActionError(error.message)
        setDuplicateConflict(error instanceof ApiError && error.status === 400
          && error.data?.conflictingActivityId != null ? error.data : null)
      }
    } finally {
      setSubmitting(false)
    }
  }

  async function handleSubmit(event) {
    event.preventDefault()
    await saveActivity()
  }

  function draftAccepted(count) {
    // The draft and itinerary routes reuse this component for the same trip.
    // Navigation alone does not rerun the tripId-based activity loader.
    void loadActivities()
    pageNavigate(`/trips/${tripId}/itinerary`, { state: { draftAcceptance: { tripId: String(tripId), count } } })
  }

  const duplicateActivity = activities.find(activity => activity.id === duplicateConflict?.conflictingActivityId)
  const actionFeedback = (actionError || conflict) && (
    <div ref={feedbackRef} tabIndex={-1} role="region" aria-label="Activity feedback">
      {actionError && (
        <div className="page-feedback error-message" role="alert">
          <span>{actionError}</span>
          {duplicateConflict && (
            <> {' '}<button type="button" onClick={viewConflictingActivity}>
              View conflicting activity: {duplicateConflict.conflictingActivityName}
            </button></>
          )}
          {formOpen && duplicateConflict && (
            <section ref={duplicateFeedbackRef} tabIndex={-1} aria-label="Conflicting activity">
              <h3>{duplicateConflict.conflictingActivityName}</h3>
              {duplicateActivity ? <>
                <p><strong>Day:</strong> {duplicateActivity.activityDate}</p>
                <p><strong>Time:</strong> {duplicateActivity.startTime?.slice(0, 5) || 'Unscheduled'}</p>
                <p><strong>Location:</strong> {duplicateActivity.locationName || 'Not set'}</p>
                <p><strong>Notes:</strong> {duplicateActivity.notes || 'None'}</p>
              </> : <p>This saved activity is not in the currently loaded itinerary. Your input remains in the form.</p>}
            </section>
          )}
        </div>
      )}

      {conflict && (
        <section className="itinerary-conflict" role="alert" aria-label="Itinerary conflict">
          <h2>{conflict.target.name} {conflict.current ? 'changed' : 'was removed'} while you were working</h2>
          {conflict.unavailable ? (
            <p>The current itinerary could not be retrieved. Your unsaved input is still here. Refresh the page when the service is available.</p>
          ) : conflict.current ? (
            <div className="itinerary-conflict-versions">
              <div>
                <h3>Currently saved</h3>
                <p><strong>Name:</strong> {conflict.current.name}</p>
                <p><strong>Day:</strong> {conflict.current.activityDate}</p>
                <p><strong>Location:</strong> {conflict.current.locationName}</p>
                <p><strong>Notes:</strong> {conflict.current.notes || 'None'}</p>
              </div>
              <div>
                <h3>{conflict.kind === 'delete' ? 'Your earlier view' : 'Your unsaved input'}</h3>
                <p><strong>Name:</strong> {conflict.localInput?.name || conflict.target.name}</p>
                <p><strong>Day:</strong> {conflict.localInput?.activityDate || conflict.target.activityDate}</p>
                <p><strong>Location:</strong> {conflict.localInput?.locationName || conflict.target.locationName}</p>
                <p><strong>Notes:</strong> {conflict.localInput?.notes || conflict.target.notes || 'None'}</p>
              </div>
            </div>
          ) : (
            <p>This activity was removed by another member. {conflict.kind === 'edit'
              ? 'Your input remains in the form; you can use it to create a new activity.'
              : 'There is no saved activity to delete.'}</p>
          )}
          <div className="itinerary-conflict-actions">
            {conflict.kind === 'edit' && conflict.current && !conflict.unavailable &&
              <button type="button" disabled={submitting}
                onClick={() => saveActivity(conflict.current, conflict.current.version)}>
                Reapply my input and resubmit
              </button>}
            {conflict.kind === 'edit' && !conflict.current && !conflict.unavailable &&
              <button type="button" onClick={() => { setEditingActivity(null); setConflict(null); setActionError(''); setDuplicateConflict(null); setHighlightedActivityId(null) }}>
                Use my input to add a new activity
              </button>}
            {conflict.kind === 'delete' && conflict.current && !conflict.unavailable &&
              <button type="button" disabled={deletingActivityId != null}
                onClick={() => deleteActivity(conflict.current, false)}>
                Delete the current version
              </button>}
            <button type="button" disabled={submitting || deletingActivityId != null} onClick={() => {
              if (conflict.kind === 'edit') cancelEdit()
              else { setConflict(null); setActionError(''); setDuplicateConflict(null); setHighlightedActivityId(null) }
            }}>
              {conflict.kind === 'delete' ? 'Keep the saved activity' : 'Discard my changes'}
            </button>
          </div>
        </section>
      )}

    </div>
  )

  const groupedActivities = chronologicalActivities(activities).reduce(
    (groups, activity) => {
      const date = activity.activityDate

      if (!groups[date]) {
        groups[date] = []
      }

      groups[date].push(activity)

      return groups
    },
    {},
  )

  const presenceNotice = (
    <div className="itinerary-presence" aria-live="polite">
      {presenceUnavailable ? (
        <p>Presence is temporarily unavailable. You can still read and edit the itinerary; conflict protection remains active.</p>
      ) : otherMembers.length ? (
        <p>Also viewing: {otherMembers.map((member) => member.displayName).join(', ')}</p>
      ) : (
        <p>No other members are viewing this itinerary right now.</p>
      )}
      {changeBadge && <button type="button" onClick={refreshAfterChange}>
        Itinerary changed · Refresh
      </button>}
    </div>
  )

  if (planningPage !== 'itinerary') return <>
    <header className="page-title"><h1>{planningPage === 'draft' ? 'Plan with AI' : 'Review your plan'}</h1></header>
    {planningTabs}
    {presenceNotice}
    {loadError && <p role="alert">{loadError} <button type="button" onClick={refreshAfterChange}>Retry itinerary refresh</button></p>}
    {planningPage === 'draft' ? <div className="real-assistant-layout">
      <aside><h2>A little inspiration.<br/>Room for your ideas.</h2><p>{trip?.destination}</p><p>Choose which suggestions join the shared plan.</p></aside>
      <DraftPanel key={tripId} tripId={tripId} recommendationContext={pageLocation.state?.recommendationContext} onAccepted={draftAccepted}/>
    </div> : <ReviewPanel key={`review-${tripId}`} tripId={tripId} activities={activities} activitiesUnavailable={loading || Boolean(loadError)}/>}
  </>

  return (
    <div className={`itinerary-page design-itinerary ${formOpen ? 'is-editing' : 'is-viewing'}`}>
      <Breadcrumb trip={trip} label="Itinerary" />
      <section className="itinerary-header">
        <p className="eyebrow">Itinerary</p>

        <h1>Itinerary</h1>
        <div className="design-header-actions"><Link to={`/trips/${tripId}/map`}>View map</Link><button className="btn" type="button" onClick={() => { setEditingActivity(null); setConflict(null); setActionError(''); setMessage(''); setForm({ ...initialForm, activityDate: selectedDay }); setFormOpen(true) }}>+ Add activity</button></div>

        <p>
          Plan each day together and keep the trip
          schedule visible to all members.
        </p>
        {presenceNotice}
      </section>

      {planningTabs}
      <DraftAcceptanceNotice tripId={tripId} />
      <DayTabs trip={trip} value={selectedDay} onChange={day => { setSelectedDay(day); setPreviewId(null); setExpandedId(null); if (!editingActivity) setForm(current => ({ ...current, activityDate: day })); }} />
      {message && (
        <div className="page-feedback success-message">
          {message}
        </div>
      )}

      {!formOpen && actionFeedback}

      <section className="itinerary-grid">
        <div className="itinerary-list-panel">
          <div className="section-heading">
            <div>
              <h2>Your day</h2>

              <p>
                Scheduled and unscheduled activities
                for this trip.
              </p>
            </div>
          </div>

          {loading && (
            <p className="status-message">
              Loading itinerary...
            </p>
          )}

          {!loading && loadError && (
            <p className="status-message error-message">
              {loadError}
            </p>
          )}

          {/* UC-W1 E1/A3: the itinerary is shown in full and the weather area alone
              reports why there is no forecast, with a retry where one would help. */}
          {!loading && !loadError && weather.unavailable && (
            <WeatherNotice weather={weather} tripId={tripId} className="itinerary-weather-notice" />
          )}

          {!loading &&
            !loadError &&
            activities.length === 0 && (
              <div className="empty-state">
                <h3>No activities yet</h3>

                <p>
                  Add the first activity using the form.
                </p>
              </div>
            )}

          {!loading &&
            !loadError &&
            Object.entries({ ...groupedActivities, [selectedDay]: groupedActivities[selectedDay] || [] }).filter(([date]) => !selectedDay || date === selectedDay).map(
              ([date, activitiesForDate]) => {
                const displayedActivities = activitiesForDate

                const previewActivity = displayedActivities.find(item => item.id === previewId) || displayedActivities[0]
                return (
                  <div
                    className="itinerary-day"
                    key={date}
                  >
                    <div className="day-heading-row">
                      <h3>Day {trip ? Math.round((Date.parse(`${date}T00:00:00Z`) - Date.parse(`${trip.startDate}T00:00:00Z`)) / 86400000) + 1 : ''}<span className="timeline-day-date">{new Date(`${date}T00:00:00`).toLocaleDateString('en-AU', { weekday: 'long', day: 'numeric', month: 'short' })}</span></h3>

                      <DayWeather day={weather.forDate(date)} weather={weather} tripId={tripId} />

                    </div>

                    <div className="itinerary-layout">
                    <div className="timeline">
                      <div className="plans-label"><span>{displayedActivities.length} {displayedActivities.length === 1 ? 'plan' : 'plans'}</span></div>
                      {displayedActivities.map((activity, index) => {
                        const Icon = activityIcons[activity.activityType] || Compass
                        const expanded = expandedId === activity.id
                        return <article id={`itinerary-activity-${activity.id}`} tabIndex={-1}
                          key={activity.id} className={`timeline-stop ${previewActivity?.id === activity.id ? 'selected' : ''} ${highlightedActivityId === activity.id ? 'activity-card-conflict-target' : ''} ${editingActivity?.id === activity.id ? 'activity-card-editing' : ''}`}
                          onMouseEnter={() => setPreviewId(activity.id)}>
                          <button type="button" className="timeline-trigger" aria-expanded={expanded} aria-controls={`activity-detail-${activity.id}`} onFocus={() => setPreviewId(activity.id)} onClick={() => { setPreviewId(activity.id); setExpandedId(expanded ? null : activity.id) }}>
                            <span className="timeline-dot">{String(index + 1).padStart(2, '0')}</span>
                            <time>{activity.startTime?.slice(0, 5) || 'Anytime'}</time>
                            <span><small className="activity-type"><Icon size={14} />{activity.activityType?.toLowerCase()}</small><strong>{activity.name}</strong><small>{activity.locationName || 'Location to come'}</small></span>
                            <Plus size={16} aria-hidden="true" />
                          </button>
                          <div id={`activity-detail-${activity.id}`} className="timeline-detail" hidden={!expanded}>
                            <p>{activity.notes || 'No notes yet. A little room for an idea.'}</p>
                            <div><button type="button" className="text-link" onClick={() => startEdit(activity)}>Edit activity</button>
                            <button type="button" className="text-link delete-activity-button" disabled={deletingActivityId === activity.id} onClick={() => deleteActivity(activity)}>{deletingActivityId === activity.id ? 'Deleting…' : 'Remove'}</button>
                            {(activity.latitude == null || activity.longitude == null) && <button type="button" className="text-link" onClick={() => { focusLocationOnEdit.current = true; startEdit(activity, true) }}><MapPin size={16} />Add location</button>}</div>
                          </div>
                        </article>
                      })}

                    <button type="button" className="timeline-add" onClick={() => { cancelEdit(); setForm({ ...initialForm, activityDate: date }); setFormOpen(true) }}><Plus size={20} />Add an unscheduled activity</button>
                    </div>
                    <ItineraryPlacePreview activities={displayedActivities} activity={previewActivity} tripId={tripId} onSelect={setPreviewId} />
                    </div>
                  </div>
                )
              },
            )}
        </div>

        {formOpen&&<DesignDialog title={editingActivity?'Edit activity':'Add a plan'} closeDisabled={submitting} onClose={()=>{if(!submitting)cancelEdit()}}><div className="activity-form-panel">
          {actionFeedback}
          <button className="design-form-close" type="button" disabled={submitting} onClick={cancelEdit}>Cancel</button>
          <div className="section-heading">
            <div>
              <h2>
                {editingActivity
                  ? 'Edit activity'
                  : 'New activity'}
              </h2>

              <p>
                {editingActivity
                  ? 'Update this activity in the shared itinerary.'
                  : 'Add a planned activity to the shared itinerary.'}
              </p>
            </div>
          </div>

          <form
            className="activity-form"
            onSubmit={handleSubmit}
          >
            <label>
              Activity name

              <input
                required
                name="name"
                value={form.name}
                onChange={handleChange}
                placeholder="Sydney Opera House Tour"
              />
            </label>

            <div className="activity-form-details"><label>
              Activity type

              <select
                name="activityType"
                value={form.activityType}
                onChange={handleChange}
              >
                <option value="ATTRACTION">
                  Attraction
                </option>

                <option value="DINING">
                  Dining
                </option>

                <option value="TRANSPORT">
                  Transport
                </option>

                <option value="ACCOMMODATION">
                  Accommodation
                </option>

                <option value="OTHER">
                  Other
                </option>
              </select>
            </label>

            <label>
              Date

              <input
                required
                type="date"
                name="activityDate"
                value={form.activityDate}
                onChange={handleChange}
              />
            </label>

            <label>
              Start time

              <input
                type="time"
                name="startTime"
                value={form.startTime}
                onChange={handleChange}
              />

              <span className="field-hint">
                Leave empty for an unscheduled activity.
              </span>
            </label>

            </div>

            <div className="activity-location-field">
              <label htmlFor="activity-location">Location</label>
              <PlaceAutocomplete key={editingActivity?.id ?? 'new-activity'}
                id="activity-location" name="locationName" required
                inputRef={locationSearchRef}
                near={activities.find(activity => activity.activityDate === form.activityDate &&
                  activity.latitude != null && activity.longitude != null) ?? trip?.destinationLocation}
                value={form.locationName} onChange={handleLocationChange}
                onSelect={handlePlaceSelect} placeholder="Circular Quay" />
              <span className="field-hint">Select a place to fill its coordinates, or enter a location manually.</span>
            </div>

            <label>
              Notes

              <textarea
                name="notes"
                value={form.notes}
                onChange={handleChange}
                rows="4"
                placeholder="Optional notes"
              />
            </label>


            <div className="activity-form-actions"><button type="button" className="cancel-edit-button" onClick={cancelEdit} disabled={submitting}>Cancel</button><button
              className="primary-button"
              type="submit"
              disabled={submitting}
            >
              {submitting
                ? editingActivity
                  ? 'Saving...'
                  : 'Adding...'
                : editingActivity
                  ? 'Save changes'
                  : 'Add activity'}
            </button>

            </div>
          </form>
        </div></DesignDialog>}
      </section>
    </div>
  )
}
