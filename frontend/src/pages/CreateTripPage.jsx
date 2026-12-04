import { DestinationInput } from '../components/DestinationInput'

import { createTripWithCover } from './createTripFlow'
import { uploadTripCover, prepareTripCover, waitForTripCover } from '../api/tripCover'
import { ForkKnife, Mountains, Bank } from '@phosphor-icons/react'
import { personalBudgetError, EXPENSE_CATEGORIES, emptyAllocations, allocationError, buildAllocations, allocationTotals } from './budgetAllocations'
import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { apiClient } from '../api/httpClient'

import { CoverPicker } from '../components/TripCover'
import './PlanningForms.css'

const initialForm = {
  name: '',
  destination: '',
  startDate: '',
  endDate: '',
  groupSize: '',
  groupBudget: '',
  personalBudget: '',
  interests: '',
}

export function CreateTripPage() {
  const navigate = useNavigate()
  const [destinationLocation, setDestinationLocation] = useState(null)
  const [searchParams, setSearchParams] = useSearchParams()
  const creationLock = useRef(false)
  const active = useRef(false)
  useEffect(() => {
    active.current = true
    return () => { active.current = false }
  }, [])
  const [createdTrip, setCreatedTrip] = useState(null)
  const [uncertain, setUncertain] = useState(false)
  const [resumeError, setResumeError] = useState('')
  const resumeId=searchParams.get('resume')
  useEffect(() => {
    if (!resumeId || createdTrip) return
    let active=true
    apiClient.get(`/trips/${encodeURIComponent(resumeId)}`).then(r => { if(active) {setCreatedTrip(r.data);setResumeError('')} }).catch(e=>{if(active)setResumeError(e.message)})
    return()=>{active=false}
  }, [resumeId, createdTrip])
  function checkpoint(trip) {
    if (!active.current) return
    setCreatedTrip(trip)
    setSearchParams({resume:String(trip.id)},{replace:true})
  }
  async function finishCover() {
    if(creationLock.current || !createdTrip || coverReading) return
    creationLock.current=true;setIsSubmitting(true);setError('')
    try {
      const result=cover?await uploadTripCover(createdTrip.id,cover):await prepareTripCover(createdTrip.id)
      if (!active.current) return
      await waitForTripCover(result.data)
      if (active.current) navigate(`/trips/${createdTrip.id}`,{replace:true})
    } catch(e) { if (active.current) setError(e.message || 'The cover could not be prepared. Please retry.') }
    finally { creationLock.current=false;if (active.current) setIsSubmitting(false) }
  }
  const interestsTouched = useRef(false)


  const [coverReading, setCoverReading] = useState(false)
  const [cover, setCover] = useState(null)
  const [form, setForm] = useState(() => ({ ...initialForm, destination: (searchParams.get('destination') || '').slice(0, 255) }))
  useEffect(() => {
    let active = true
    apiClient.get('/account').then(result => {
      if (active && !interestsTouched.current) setForm(current => ({ ...current, interests: (result.data.interests || []).join(', ') }))
    }).catch(() => {})
    return () => { active = false }
  }, [])
  const [allocations, setAllocations] = useState(emptyAllocations)
  const [allocationsOpen, setAllocationsOpen] = useState(false)
  const hasAllocations = Object.values(allocations).some((value) => value !== '')
  const totals = allocationTotals(form.groupBudget, allocations)
  const [error, setError] = useState('')
  const [isSubmitting, setIsSubmitting] = useState(false)

  function handleChange(event) {
    const { name, value } = event.target

    setForm((current) => ({
      ...current,
      [name]: value,
    }))
  }

  function handleDestinationChange(value) {
    setDestinationLocation(null)
    setForm((current) => ({ ...current, destination: value }))
  }

  function validateForm() {
    if (!form.name.trim()) {
      return 'Trip name is required.'
    }

    if (form.name.trim().length > 150) {
      return 'Trip name must not exceed 150 characters.'
    }

    if (!form.destination.trim()) {
      return 'Destination is required.'
    }

    if (form.destination.trim().length > 255) {
      return 'Destination must not exceed 255 characters.'
    }

    if (!form.startDate) {
      return 'Start date is required.'
    }

    if (!form.endDate) {
      return 'End date is required.'
    }

    if (form.endDate < form.startDate) {
      return 'End date must not be before start date.'
    }

    const groupSize = Number(form.groupSize)

    if (
      !Number.isInteger(groupSize) ||
      groupSize < 1
    ) {
      return 'Group size must be at least 1.'
    }

    if (
      form.groupBudget !== '' &&
      Number(form.groupBudget) < 0
    ) {
      return 'Group budget must be 0 or greater.'
    }

    const budgetError = personalBudgetError(form.personalBudget)
    if (budgetError) return budgetError

    return allocationError(form.groupBudget, allocations)
  }

  async function handleSubmit(event) {
    event.preventDefault()
    if (coverReading || isSubmitting || creationLock.current || createdTrip || resumeId || uncertain) return

    const validationError = validateForm()

    if (validationError) {
      setError(validationError)
      if (allocationError(form.groupBudget, allocations)) setAllocationsOpen(true)
      return
    }

    setError('')
    creationLock.current=true
    setIsSubmitting(true)

    try {
      const payload = {
        name: form.name.trim(),
        destination: form.destination.trim(),
        destinationLocation,
        startDate: form.startDate,
        endDate: form.endDate,
        groupSize: Number(form.groupSize),
        groupBudget:
          form.groupBudget === ''
            ? null
            : Number(form.groupBudget),
        budgetAllocations: buildAllocations(allocations),
        personalBudget: Number(form.personalBudget),
        interests:
          form.interests.trim() === ''
            ? null
            : form.interests.trim(),
      }

      const result = await createTripWithCover({
        create: payload => apiClient.post('/trips', payload),
        uploadCover: uploadTripCover,
        payload,
        cover,
        prepareCover: prepareTripCover,
        onCreated: checkpoint,
      })
      if (!active.current) return
      if(result.coverUploadError) { setError(result.coverUploadError); return }
      try { await waitForTripCover(result.trip); if (active.current) navigate(`/trips/${result.trip.id}`,{replace:true}) }
      catch(e) { if (active.current) setError(e.message) }
    } catch (err) {
      if (!active.current) return
      if (err.status === 401) {
        navigate('/login', { replace: true })
        return
      }

      if (!err.status || err.status>=500) setUncertain(true)
      setError(
        err.message ||
          'Unable to create the trip. Please try again.'
      )
    } finally {
      creationLock.current=false
      if (active.current) setIsSubmitting(false)
    }
  }

  if(createdTrip || resumeId || uncertain) return <section className="cover-preparation">
    <header className="page-title"><h1>{isSubmitting?'Preparing your journey.':createdTrip?'Your trip is saved.':'Checking your trip.'}</h1></header>
    <div className={`cover-preparation-scene ${isSubmitting?'working':''}`} aria-hidden="true"><span/><span/><span/></div>
    <h2>{isSubmitting?'Finding your destination cover…':createdTrip?.destination||form.destination}</h2>
    <p>{isSubmitting?'Preparing the photograph and its colors before opening your overview.':'We will open your overview when its cover and theme are ready.'}</p>
    {(error||resumeError)&&<p className="notice error" role="alert">{error||resumeError}</p>}
    {!createdTrip&&!isSubmitting&&<p>We could not confirm the creation result. Check My Trips before creating another trip.</p>}
    {createdTrip&&!isSubmitting&&<><button className="btn primary" onClick={finishCover} disabled={coverReading}>{cover?'Use this photo & continue':'Prepare cover & continue'}</button><details className="cover-alternative"><summary>Use your own photograph</summary><CoverPicker value={cover} onChange={setCover} onBusyChange={setCoverReading}/></details></>}
    {!isSubmitting&&<Link className="text-link" to="/trips">Back to My trips</Link>}
    <div role="status" aria-live="polite">{isSubmitting?'Your trip is saved. Preparing its cover.':''}</div>
  </section>

  return (
    <section className="create-trip-page">
      <div className="create-trip-breadcrumb">
        <Link to="/trips">My Trips</Link>
        <span aria-hidden="true">›</span>
        <span>New trip</span>
      </div>

      <div className="create-trip-heading">
        <div>
          <h1>Create a trip</h1>
          <p>
            Add the basics now. You can continue planning
            together after the trip is created.
          </p>
        </div>
      </div>

      <form
        className="create-trip-form"
        onSubmit={handleSubmit}
        noValidate
      >
        {error && (
          <div className="create-trip-error" role="alert">
            {error}
          </div>
        )}

        <aside className="design-create-preview"><CoverPicker value={cover} onChange={setCover} onBusyChange={setCoverReading} disabled={isSubmitting || coverReading} /><h2>A place to begin.</h2><p>Your destination photograph and its colors will be prepared when you create the trip.</p></aside>
        <div className="create-trip-section">
          <div className="create-trip-section-heading">
            <span>01</span>

            <div>
              <h2>Trip details</h2>
              <p>
                Give your trip a name and destination.
              </p>
            </div>
          </div>

          <div className="create-trip-fields">
            <label className="create-trip-field trip-name-field">
              <span>
                Trip name
                <strong aria-hidden="true">*</strong>
              </span>

              <input
                name="name"
                type="text"
                value={form.name}
                onChange={handleChange}
                maxLength={150}
                placeholder="Australia East Coast Adventure"
                required
              />
            </label>

            <DestinationInput value={form.destination} onChange={handleDestinationChange} onSelect={setDestinationLocation} />
            {!destinationLocation && <p className="field-hint">Select a city result to save its location. Manual destinations can be saved, but AI drafts may ask you to resolve an ambiguous city.</p>}
          </div>
        </div>

        <div className="create-trip-section">
          <div className="create-trip-section-heading">
            <span>02</span>

            <div>
              <h2>Dates</h2>
              <p>
                Choose when the trip starts and ends.
              </p>
            </div>
          </div>

          <div className="create-trip-fields two-columns">
            <label className="create-trip-field">
              <span>
                Start date
                <strong aria-hidden="true">*</strong>
              </span>

              <input
                name="startDate"
                type="date"
                value={form.startDate}
                onChange={handleChange}
                required
              />
            </label>

            <label className="create-trip-field">
              <span>
                End date
                <strong aria-hidden="true">*</strong>
              </span>

              <input
                name="endDate"
                type="date"
                value={form.endDate}
                onChange={handleChange}
                min={form.startDate || undefined}
                required
              />
            </label>
          </div>
        </div>

        <div className="create-trip-section">
          <div className="create-trip-section-heading">
            <span>03</span>

            <div>
              <h2>Group and budget</h2>
              <p>
                Set the expected group size and planning
                budgets.
              </p>
            </div>
          </div>

          <div className="create-trip-fields budget-fields">
            <label className="create-trip-field">
              <span>
                Group size
                <strong aria-hidden="true">*</strong>
              </span>

              <input
                name="groupSize"
                type="number"
                min="1"
                step="1"
                value={form.groupSize}
                onChange={handleChange}
                placeholder="5"
                required
              />

              <small>
                Expected number of travelers.
              </small>
            </label>

            <label className="create-trip-field">
              <span>Group budget</span>

              <div className="money-input">
                <span>$</span>

                <input
                  name="groupBudget"
                  type="number"
                  min="0"
                  step="0.01"
                  value={form.groupBudget}
                  onChange={handleChange}
                  placeholder="4500"
                />
              </div>

              <small>
                Optional shared budget for the trip.
              </small>
            </label>

            <label className="create-trip-field">
              <span>
                Personal budget
                <strong aria-hidden="true">*</strong>
              </span>

              <div className="money-input">
                <span>$</span>

                <input
                  name="personalBudget"
                  type="number"
                  min="0"
                  step="0.01"
                  value={form.personalBudget}
                  onChange={handleChange}
                  placeholder="1200"
                  required
                />
              </div>

              <small>
                Your own budget for this trip.
              </small>
            </label>

            <div className="create-trip-allocations">
              {form.groupBudget === '' ? (
                <>
                  <p className="allocation-title">Category budgets <span>(optional)</span></p>
                  <p className="allocation-help">
                    {hasAllocations
                      ? 'Your category amounts are saved in this form. Restore a group budget above to review them before creating your trip.'
                      : 'Set a group budget above to allocate it by category.'}
                  </p>
                </>
              ) : (
                <>
                  <button type="button" className="allocation-toggle" aria-expanded={allocationsOpen}
                    aria-controls="category-budget-fields" onClick={() => setAllocationsOpen((open) => !open)}>
                    <span>Category budgets <span className="allocation-optional">(optional)</span></span>
                    <span>{allocationsOpen ? 'Hide' : 'Show'}</span>
                  </button>
                  {!allocationsOpen && hasAllocations && (
                    <p className="allocation-help">Allocated ${(totals.allocated / 100).toFixed(2)} — expand to review your amounts.</p>
                  )}
                  <div id="category-budget-fields" hidden={!allocationsOpen}>
                    {allocationsOpen && (
                      <fieldset className="allocation-fields" disabled={isSubmitting || coverReading}>
                        <legend className="allocation-title">Plan spending by category</legend>
                        <p className="allocation-help">You can leave some of your budget unallocated.</p>
              <div className="allocation-grid">
                {EXPENSE_CATEGORIES.map((category) => (
                  <label className="create-trip-field" key={category}>
                    <span>{category}</span>
                    <div className="money-input">
                      <span aria-hidden="true">$</span>
                      <input type="number" min="0" step="0.01" max="9999999999.99"
                        value={allocations[category]} placeholder="Not allocated"
                        onChange={(event) => setAllocations((current) => ({ ...current, [category]: event.target.value }))} />
                    </div>
                  </label>
                ))}
              </div>
              <div className={`allocation-summary${totals.remaining !== null && totals.remaining < 0 ? ' over-budget' : ''}`}
                role="status" aria-live="polite">
                <span>Allocated <strong>${(totals.allocated / 100).toFixed(2)}</strong></span>
                <span>{totals.remaining !== null && totals.remaining < 0 ? 'Over budget' : 'Unallocated'}{' '}
                  <strong>{totals.remaining === null ? '—' : `$${(Math.abs(totals.remaining) / 100).toFixed(2)}`}</strong>
                </span>
              </div>
                      </fieldset>
                    )}
                  </div>
                </>
              )}
            </div>
          </div>
        </div>

        <div className="create-trip-section">
          <div className="create-trip-section-heading">
            <span>04</span>

            <div>
              <h2>Interests</h2>
              <p>
                Add optional preferences to guide planning.
              </p>
            </div>
          </div>

          <div className="create-trip-field"><span>Interests (optional)</span><div className="interest-choices" role="group" aria-label="Trip interests">{[{ name: 'Food', icon: ForkKnife }, { name: 'Nature', icon: Mountains }, { name: 'Culture', icon: Bank }].map(({ name, icon: Icon }) => { const selected = form.interests.split(',').map(item => item.trim()).filter(Boolean); const active = selected.includes(name); return <button type="button" key={name} aria-pressed={active} onClick={() => { interestsTouched.current = true; setForm(current => ({ ...current, interests: (active ? selected.filter(item => item !== name) : [...selected, name]).join(', ') })) }}><Icon size={22} aria-hidden="true" />{name}</button> })}</div><p className="field-hint">Choose the things you enjoy.</p></div>
        </div>

        <div className="create-trip-actions">
          {isSubmitting ? <button type="button" className="create-trip-cancel" disabled>Creating trip…</button> : <Link className="create-trip-cancel" to="/trips">Cancel</Link>}

          <button
            className="create-trip-submit"
            type="submit"
            disabled={isSubmitting || coverReading}
          >
            {isSubmitting
              ? 'Creating trip...'
              : 'Create trip'}
          </button>
        </div>
        {isSubmitting && <p className="field-hint" role="status">Creation is in progress. If you leave this page, the trip may still be saved. Check My Trips before trying again.</p>}
      </form>
    </section>
  )
}
