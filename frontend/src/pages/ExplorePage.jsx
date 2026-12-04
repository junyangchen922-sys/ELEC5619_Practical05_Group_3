import { prepareTripCover, waitForTripCover } from '../api/tripCover'
import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ArrowRight, Compass, MagnifyingGlass } from '@phosphor-icons/react'
import { apiClient } from '../api/httpClient'
import { initialBrief, recommendationRequest, tripFromRecommendation, validateBrief, validateRecommendations, daysBetween, personalBudgetMissing, validatePersonalBudget } from '../destinations/discovery'
import { formatCurrency } from './expenseForm'
import { DraftPanel } from '../draft/DraftPanel'
import { costLabels, recommendationContext, budgetComparison } from '../destinations/discovery'
import './PlanningForms.css'
import './ExploreCreationRecovery.css'

function creationMayHaveSucceeded(error) {
  if (error?.requestAttempted === false) return false
  const status = Number(error?.status)
  return !(Number.isFinite(status) && status >= 400 && status < 500 && status !== 408)
}

function usableTripId(id) {
  return typeof id === 'number' ? Number.isSafeInteger(id) && id > 0 : typeof id === 'string' && /^[1-9]\d*$/.test(id)
}

function BudgetNotice({ option, brief }) {
  const comparison = budgetComparison(option, brief)
  return <div className={comparison.status === 'WITHIN' ? 'recommendation-budget within' : 'recommendation-budget over'}>
    <strong>{comparison.status === 'WITHIN' ? 'Within your group budget' : comparison.status === 'OVER' ? 'Over your group budget' : 'May exceed your group budget'}</strong>
    <span>Your budget: AUD {formatCurrency(Number(brief.budget))}</span>
    {comparison.excess > 0 && <span>Upper estimate exceeds it by AUD {formatCurrency(comparison.excess)} ({comparison.percent}%). Creating this trip keeps your original budget.</span>}
  </div>
}

function PersonalBudgetDialog({ destination, onConfirm, onClose }) {
  const dialogRef = useRef(null)
  const [value, setValue] = useState('')
  const [error, setError] = useState('')
  useEffect(() => {
    const dialog = dialogRef.current
    const previousFocus = document.activeElement
    dialog.showModal()
    return () => { dialog.close(); previousFocus?.focus() }
  }, [])
  function submit(event) {
    event.preventDefault()
    const validation = validatePersonalBudget(value)
    if (validation) { setError(validation); return }
    onConfirm(value.trim())
  }
  return <dialog ref={dialogRef} className="personal-budget-dialog" aria-labelledby="personal-budget-title" aria-describedby="personal-budget-help" onCancel={event => { event.preventDefault(); onClose() }}>
    <form onSubmit={submit}>
      <h2 id="personal-budget-title">Your budget for {destination}</h2>
      <p id="personal-budget-help">Set your own spending limit to create this trip. The group budget stays unchanged.</p>
      <label htmlFor="creation-personal-budget">Your personal budget · AUD</label>
      <input id="creation-personal-budget" inputMode="decimal" value={value} onChange={event => { setValue(event.target.value); setError('') }} placeholder="Your own spending limit" required autoFocus aria-invalid={Boolean(error)} aria-describedby={error ? 'personal-budget-error' : 'personal-budget-zero'} />
      <small id="personal-budget-zero">Enter 0 if your personal budget is zero.</small>
      {error && <p id="personal-budget-error" role="alert">{error}</p>}
      <div className="personal-budget-actions"><button type="button" className="design-outline-action" onClick={onClose}>Cancel</button><button type="submit" className="primary-button">Create trip</button></div>
    </form>
  </dialog>
}

export function ExplorePage({ photo }) {
  const navigate = useNavigate()
  const [draftTrip, setDraftTrip] = useState(null)
  const [coverTrip, setCoverTrip] = useState(null)
  const [coverBusy, setCoverBusy] = useState(false)
  const [coverError, setCoverError] = useState('')
  const [brief, setBrief] = useState(initialBrief)
  const [availability, setAvailability] = useState(null)
  const [availabilityError, setAvailabilityError] = useState('')
  const [statusRetry, setStatusRetry] = useState(0)
  const [options, setOptions] = useState([])
  const [resultBrief, setResultBrief] = useState(null)
  const [searchError, setSearchError] = useState('')
  const [busy, setBusy] = useState(false)
  const [creating, setCreating] = useState(null)
  const [created, setCreated] = useState({})
  const [creationFeedback, setCreationFeedback] = useState(null)
  const [checkedMyTrips, setCheckedMyTrips] = useState(false)
  const [expanded, setExpanded] = useState(null)
  const [pendingTrip, setPendingTrip] = useState(null)
  const createLock = useRef(false)
  const searchLock = useRef(false)
  const coverLock = useRef(false)
  const attemptRef = useRef(null)
  const uncertainRef = useRef(false)
  const creationFeedbackRef = useRef(null)
  const active = useRef(false)
  const preferencesTouched = useRef(new Set())
  useEffect(() => {
    active.current = true
    return () => { active.current = false }
  }, [])
  useEffect(() => {
    if (!creationFeedback) return
    creationFeedbackRef.current?.focus()
    creationFeedbackRef.current?.scrollIntoView?.({ block: 'nearest', behavior: 'smooth' })
  }, [creationFeedback])
  useEffect(() => {
    let current = true
    apiClient.get('/account').then(response => {
      if (!current) return
      setBrief(previous => ({
        ...previous,
        ...(!preferencesTouched.current.has('departure') ? { departure: (response.data.departureCity || '').slice(0, 120) } : {}),
        ...(!preferencesTouched.current.has('interests') ? { interests: (response.data.interests || []).join(', ') } : {}),
      }))
    }).catch(() => {})
    return () => { current = false }
  }, [])
  useEffect(() => {
    const controller = new AbortController()
    apiClient.get('/destinations/recommendations/status', { signal: controller.signal }).then(response => { if (!controller.signal.aborted) { setAvailability(response.data); setAvailabilityError('') } }).catch(() => { if (!controller.signal.aborted) setAvailabilityError('Could not check AI availability. Try again in a moment.') })
    return () => controller.abort()
  }, [statusRetry])
  function change(event) {
    const { name, value } = event.target
    preferencesTouched.current.add(name)
    setBrief(current => ({ ...current, [name]: value })); setSearchError('')
  }
  async function search(event) {
    event.preventDefault()
    if (searchLock.current || createLock.current || uncertainRef.current || !availability?.available) return
    const validation = validateBrief(brief)
    if (validation) { setSearchError(validation); return }
    searchLock.current = true
    attemptRef.current = null
    setBusy(true); setSearchError(''); setOptions([]); setCreated({}); setCreationFeedback(null); setCheckedMyTrips(false); setExpanded(null)
    const snapshot = { ...brief }
    try {
      const response = await apiClient.post('/destinations/recommendations', recommendationRequest(snapshot))
      if (!active.current) return
      setOptions(validateRecommendations(response.data?.options, snapshot)); setResultBrief(snapshot)
    } catch (err) { if (active.current) setSearchError(err.message || 'Recommendations are unavailable. Please try again later.') }
    finally { searchLock.current = false; if (active.current) setBusy(false) }
  }
  function requestCreate(option, index) {
    if (createLock.current || searchLock.current || created[index] || uncertainRef.current) return
    if (personalBudgetMissing(resultBrief.personalBudget)) { setPendingTrip({ option, index }); return }
    create(option, index, resultBrief.personalBudget)
  }
  function create(option, index, personalBudget) {
    if (createLock.current || searchLock.current || created[index] || uncertainRef.current || !active.current) return
    // Keep the searched option and personal budget together. Form edits cannot change a retry.
    const attempt = { index, destination: option.destination, option: JSON.parse(JSON.stringify(option)), brief: { ...resultBrief, personalBudget } }
    attemptRef.current = attempt
    sendCreateAttempt(attempt)
  }
  function creationFailed(attempt, message, uncertain) {
    uncertainRef.current = uncertain
    setCreationFeedback({ index: attempt.index, message, uncertain })
  }
  function retryCreate() {
    const attempt = attemptRef.current
    if (!attempt || createLock.current || searchLock.current || created[attempt.index] || !active.current) return
    if (uncertainRef.current && !checkedMyTrips) return
    sendCreateAttempt(attempt)
  }
  async function sendCreateAttempt(attempt) {
    if (createLock.current || !active.current) return
    createLock.current = true
    uncertainRef.current = false
    setCreating(attempt.index); setCreationFeedback(null); setCheckedMyTrips(false)
    setPendingTrip(null)
    try {
      // Local validation and context construction finish before any creation request.
      // A secure-request failure can retry the same payload without rerunning AI or these helpers.
      try {
        if (attempt.context === undefined) attempt.context = recommendationContext(attempt.option, attempt.brief)
        if (attempt.payload === undefined) attempt.payload = tripFromRecommendation(attempt.option, attempt.brief)
      } catch (err) {
        creationFailed(attempt, err.message || 'The trip details could not be prepared.', false)
        return
      }
      const response = await apiClient.post('/trips', attempt.payload)
      if (!active.current) return
      if (!usableTripId(response?.data?.id)) {
        creationFailed(attempt, 'The server replied without a usable trip ID. This trip may already be saved. Check My trips before retrying.', true)
        return
      }
      const saved = { id: response.data.id, destination: attempt.destination, context: attempt.context }
      setCreated(current => ({ ...current, [attempt.index]: saved }))
      setCoverTrip(saved)
      await prepareCover(saved)
    } catch (err) {
      if (!active.current) return
      // A lost response may follow a successful POST. Do not replay it automatically.
      const uncertain = creationMayHaveSucceeded(err)
      const status = Number(err?.status)
      const statusNotice = Number.isInteger(status) && status >= 100 && status <= 599 ? ` Server response: HTTP ${status}.` : ''
      creationFailed(attempt, uncertain
        ? `We could not confirm whether this trip was saved.${statusNotice} Open My trips in a new tab and check before retrying.`
        : err.message || 'The trip could not be created. You can retry this trip.', uncertain)
    } finally { createLock.current = false; if (active.current) setCreating(null) }
  }
  async function prepareCover(trip) {
    if (coverLock.current || !active.current) return
    coverLock.current = true
    setCoverBusy(true);setCoverError('')
    try {
      const response = await prepareTripCover(trip.id)
      if (!active.current) return
      await waitForTripCover(response.data)
      if (!active.current) return
      setCoverTrip(null)
      setDraftTrip(trip)
    } catch(e) { if (active.current) setCoverError(e.message || 'Unable to prepare the destination cover.') }
    finally { coverLock.current = false; if (active.current) setCoverBusy(false) }
  }
  function keepTripAndLeave() {
    active.current = false
    navigate('/trips')
  }
  return <section id="home-explore" className="home-explorer">
    <div className="folio-explore-spread"><div className="folio-explore-form"><h2>Find a trip<br/>for your budget.</h2>
    <form className="explore-search-form form-grid" onSubmit={search}>
      <label>Departure city<input name="departure" value={brief.departure} onChange={change} maxLength={120} placeholder="Sydney, Australia" required /></label>
      <label>Travellers<input name="groupSize" type="number" min="1" max="100" value={brief.groupSize} onChange={change} required /></label>
      <label>Start date<input name="startDate" type="date" value={brief.startDate} onChange={change} required /></label>
      <label>End date<input name="endDate" type="date" min={brief.startDate || undefined} value={brief.endDate} onChange={change} required /></label>
      <label>Group budget · AUD<input name="budget" inputMode="decimal" value={brief.budget} onChange={change} placeholder="Total for all travellers" required /></label>
      <label>Country · optional<input name="country" value={brief.country} onChange={change} maxLength={80} placeholder="Anywhere" /></label>
      <label>Your personal budget · AUD · optional<input name="personalBudget" inputMode="decimal" value={brief.personalBudget} onChange={change} placeholder="Add now or when creating a trip" /></label>
      <label>Trip interests · optional<input name="interests" value={brief.interests} onChange={change} maxLength={1000} placeholder="Food, Nature, Culture" aria-describedby="explore-interests-help" /></label>
      <button type="submit" className="primary-button" disabled={!availability?.available || busy || creating !== null || creationFeedback?.uncertain}><MagnifyingGlass size={20} />{busy ? 'Finding ideas…' : 'Find destinations'}</button>
      <p className="explore-budget-note">Plan 1–14 days. Recommendations use your group budget. You can leave your personal budget blank and add it when creating a trip.</p>
      <p id="explore-interests-help" className="explore-budget-note">Your account preferences are prefilled. Interests are saved to the trip you choose and guide its activity drafts; destination recommendations use the travel details above.</p>
    </form>
    {availabilityError ? <p role="alert" className="discovery-notice">{availabilityError} <button type="button" onClick={() => { setAvailabilityError(''); setStatusRetry(value => value + 1) }}>Retry</button></p> : availability && !availability.available ? <p role="status" className="discovery-notice">{availability.message} <Link to="/">Browse destinations</Link></p> : !availability && <p role="status">Checking AI availability…</p>}
    {searchError && <p role="alert" className="discovery-notice">{searchError}</p>}
    </div><div className="folio-explore-photo">{photo?.imageUrl?<img src={photo.imageUrl} alt={photo.name}/>:<div className="destination-image-missing"><Compass size={60}/></div>}</div></div>
    {options.length>0&&<div className="folio-results-heading"><h2>Three ways to get away</h2></div>}
    {options.length ? <>
      <div className="folio-explore-results">{options.map((option, index) => <article className="recommendation" key={option.destination}>
        <div className="recommendation-image destination-image-missing"><Compass size={32} /><span>Option {String(index + 1).padStart(2, '0')}</span></div>
        <div className="recommendation-main">
          <span className="eyebrow">{daysBetween(resultBrief.startDate, resultBrief.endDate)} days · {resultBrief.groupSize} travellers</span>
          <h3>{option.destination}</h3><p>{option.reason}</p><p className="recommendation-route">{option.route.join(' → ')}</p>
          <BudgetNotice option={option} brief={resultBrief} />
          <button type="button" className="text-link" onClick={() => setExpanded(expanded === index ? null : index)} aria-expanded={expanded === index} aria-controls={`recommendation-details-${index}`}>{expanded === index ? 'Hide details' : 'View daily plan & costs'} <ArrowRight size={16} /></button>
        </div>
        <div className="recommendation-price"><span>Estimated group total · AUD</span><strong>{formatCurrency(option.budgetMin)}–{formatCurrency(option.budgetMax)}</strong>
          {created[index] ? <><Link className="btn" to={`/trips/${created[index].id}/itinerary`}>View itinerary <ArrowRight size={18} /></Link><button type="button" className="text-link" onClick={() => setDraftTrip(created[index])}>Generate another draft</button></> : <>
            {creationFeedback?.index !== index && <button type="button" className="btn" disabled={creating !== null || Boolean(creationFeedback?.uncertain)} onClick={() => requestCreate(option, index)}>{creating === index ? 'Creating trip…' : 'Create this trip'} <ArrowRight size={18} /></button>}
          </>}
        </div>
        {creationFeedback?.index === index && <div className="explore-creation-recovery">
          <p role="alert" tabIndex={-1} ref={creationFeedbackRef}>{creationFeedback.message}</p>
          {creationFeedback.uncertain && <>
            <Link to="/trips" target="_blank" rel="noopener noreferrer">Open My trips in a new tab</Link>
            <label className="explore-creation-check"><input type="checkbox" checked={checkedMyTrips} onChange={event => setCheckedMyTrips(event.target.checked)} />I checked My trips and this trip is not there.</label>
          </>}
          <button type="button" className="btn" disabled={creating !== null || (creationFeedback.uncertain && !checkedMyTrips)} onClick={retryCreate}>Retry creating this trip <ArrowRight size={18} /></button>
        </div>}
        <div id={`recommendation-details-${index}`} className="recommendation-details" hidden={expanded !== index}>
          <div><h3>Daily outline</h3><p>{resultBrief.departure} → {option.destination}</p><p>{resultBrief.startDate} – {resultBrief.endDate}</p><ol className="recommendation-days">{option.days.map(day => <li key={day.day}><strong>Day {day.day}</strong><p>{day.summary}</p></li>)}</ol></div>
          <div><h3>Estimated group costs · AUD</h3><dl className="recommendation-costs">{option.costs.map(cost => <div key={cost.category}><dt>{costLabels[cost.category]}</dt><dd>{formatCurrency(cost.min)}–{formatCurrency(cost.max)}<small>{cost.basis}</small></dd></div>)}</dl><p>{daysBetween(resultBrief.startDate, resultBrief.endDate)} days · normally {Math.max(0, daysBetween(resultBrief.startDate, resultBrief.endDate) - 1)} nights. Totals are AUD for the whole group. Local prices and exchange rates are AI assumptions, not verified quotes. Final activities may differ after place verification.</p></div>
        </div>
      </article>)}</div>
      <p className="discovery-source">Estimated total for all travellers, including return transport, accommodation, meals and basic sightseeing. AI estimates are not live quotes. Review transport and accommodation costs before booking. Your entered budget is saved unchanged. City verification uses Photon and <a href="https://open-meteo.com/" target="_blank" rel="noreferrer">Open-Meteo</a> / <a href="https://www.geonames.org/" target="_blank" rel="noreferrer">GeoNames</a>.</p>
    </> : busy ? <p role="status" className="explore-loading">Preparing three destination options…</p> : null}
    {coverTrip && <CoverProgressDialog trip={coverTrip} busy={coverBusy} error={coverError} retry={()=>prepareCover(coverTrip)} onLeave={keepTripAndLeave} />}
    {draftTrip && <RecommendationDraftDialog trip={draftTrip} onClose={() => navigate(`/trips/${draftTrip.id}`, { state: { recommendationContext: draftTrip.context } })} onAccepted={count => navigate(`/trips/${draftTrip.id}/itinerary`, { state: { draftAcceptance: { tripId: String(draftTrip.id), count } } })} />}
    {pendingTrip && <PersonalBudgetDialog destination={pendingTrip.option.destination} onClose={() => setPendingTrip(null)} onConfirm={value => create(pendingTrip.option, pendingTrip.index, value)} />}
  </section>
}

function RecommendationDraftDialog({ trip, onClose, onAccepted }) {
  const [working, setWorking] = useState(true)
  const ref = useRef(null)
  useEffect(() => {
    const dialog = ref.current
    const previous = document.activeElement
    dialog.showModal()
    return () => { dialog.close(); previous?.focus() }
  }, [])
  return <dialog ref={ref} className="recommendation-draft-dialog" aria-labelledby="recommendation-draft-title" onCancel={event => event.preventDefault()}>
    <h2 id="recommendation-draft-title">Your trip to {trip.destination} is created</h2>
    <p>Now preparing daily activities from your selected recommendation. Nothing is added until you accept it. If generation fails, retry below — your trip will not be created twice.</p>
    <DraftPanel key={trip.id} tripId={trip.id} recommendationContext={trip.context} autoGenerate onBusyChange={setWorking} onAccepted={onAccepted} />
    <button type="button" className="design-outline-action" disabled={working} onClick={onClose}>Skip for now · open trip</button>
    <p className="discovery-source">Skipping keeps the trip and discards this unsaved preview. You can draft activities later from the itinerary.</p>
  </dialog>
}

function CoverProgressDialog({trip,busy,error,retry,onLeave}) {
 const ref=useRef(null)
 useEffect(()=>{const dialog=ref.current;dialog.showModal();return()=>dialog.close()},[])
 return <dialog ref={ref} className="design-dialog" onCancel={e=>e.preventDefault()} aria-label="Preparing destination cover"><h2>{busy?'Preparing your destination cover…':'Your trip is saved.'}</h2><p>{trip.destination}</p>{error&&<p role="alert" className="notice error">{error}</p>}{busy?<p role="status">Preparing the image and its colors before drafting your daily activities.</p>:<div className="button-row"><button type="button" className="btn primary" onClick={retry}>Retry cover</button><Link className="text-link" to={`/trips/new?resume=${trip.id}`}>Use your own photograph</Link><button type="button" className="text-link" onClick={onLeave}>Keep trip and return to My trips</button></div>}</dialog>
}
