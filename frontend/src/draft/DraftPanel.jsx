import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { useDraftItinerary } from './useDraftItinerary'
import { useTripSummary } from './useTripSummary'
import { formatTripDates, tripDayCount, unusedBriefLength } from './draftScope'

/** The API serves a LocalTime, so 10:00 arrives as "10:00:00". */
function hoursAndMinutes(time) {
  return typeof time === 'string' ? time.slice(0, 5) : ''
}

function groupByDate(activities, selected) {
  const days = new Map()
  activities.forEach((activity, index) => {
    const entries = days.get(activity.activityDate) ?? []
    entries.push({ activity, index, checked: selected.has(index) })
    days.set(activity.activityDate, entries)
  })
  return [...days.entries()].sort(([left], [right]) => left.localeCompare(right))
}

/**
 * UC-D1, presented above the shared itinerary rather than inside it.
 *
 * The separation is the requirement, not a layout preference: FR-D3 makes a
 * proposal advisory until accepted, so it must not read as part of the plan
 * the rest of the trip can see. Accepting moves activities down into the
 * itinerary below, which is the same movement the requirement describes.
 */
export function DraftPanel({ tripId, onAccepted, recommendationContext = null, autoGenerate = false, onBusyChange }) {
  const [brief, setBrief] = useState('')
  // The brief the proposal on screen was built from, which is not necessarily
  // what the box holds now: a member can type on while reading one.
  const [draftedFrom, setDraftedFrom] = useState('')
  const draft = useDraftItinerary(tripId)
  const { generate } = draft
  const started = useRef(false)
  useEffect(() => {
    if (autoGenerate && !started.current) {
      started.current = true
      generate('', recommendationContext)
    }
  }, [autoGenerate, recommendationContext, generate])

  useEffect(() => {
    onBusyChange?.(draft.generating || draft.accepting)
  }, [onBusyChange, draft.generating, draft.accepting])

  const trip = useTripSummary(tripId)

  const dayCount = trip ? tripDayCount(trip.startDate, trip.endDate) : null
  const dates = trip ? formatTripDates(trip.startDate, trip.endDate) : null
  const otherLength = draft.proposal ? unusedBriefLength(draftedFrom, dayCount) : null

  async function handleGenerate() {
    setDraftedFrom(brief)
    await draft.generate(brief, recommendationContext)
  }

  async function handleAccept() {
    const created = await draft.accept()
    if (created) onAccepted(created.length)
  }

  const days = draft.proposal ? groupByDate(draft.proposal.activities, draft.selected) : []

  return (
    <section className="draft-panel" aria-label="AI draft itinerary">
      <div className="draft-panel-head">
        <div>
          <p className="eyebrow">Assistant</p>
          <h2>Draft an itinerary</h2>
          <p className="draft-panel-lead">
            The assistant plans around places it has looked up for your
            destination. Nothing is added until you accept it.
          </p>
          {trip && (
            <p className="draft-scope">
              Drafting for <strong>{trip.destination}</strong>
              {dates && dayCount ? <> · {dates} · {dayCount} {dayCount === 1 ? 'day' : 'days'}</> : null}.
              {' '}The destination and dates come from the trip; what you write
              below shapes what goes in them.
            </p>
          )}
        </div>
      </div>

      <div className="draft-panel-controls">
        <label htmlFor="draft-brief">
          What does the group want? <span className="draft-optional">Optional</span>
        </label>
        <textarea
          id="draft-brief"
          name="brief"
          rows={2}
          maxLength={1000}
          value={brief}
          placeholder="Relaxed pace, lots of walking, one big dinner"
          onChange={(event) => setBrief(event.target.value)}
          disabled={draft.generating}
        />
        <div className="draft-panel-actions">
          <button
            type="button"
            className="primary-button"
            onClick={handleGenerate}
            disabled={draft.generating || draft.accepting}
          >
            {draft.generating
              ? 'Drafting…'
              : draft.proposal ? 'Generate again' : 'Generate draft'}
          </button>
          {draft.proposal && (
            <button
              type="button"
              className="draft-discard-button"
              onClick={draft.discard}
              disabled={draft.generating || draft.accepting}
            >
              Discard
            </button>
          )}
        </div>
      </div>

      {draft.generating && (
        <p className="draft-status" aria-live="polite">
          Looking up places and drafting a plan. This usually takes under half a
          minute.
        </p>
      )}

      {draft.error && (
        <p
          className={draft.conflict ? 'draft-conflict' : 'draft-error'}
          role="alert"
        >
          {draft.error}
        </p>
      )}

      {otherLength && (
        <p className="draft-scope-notice" role="status">
          Your brief asks for a <strong>{otherLength}</strong>, and this draft
          covers the trip&rsquo;s {dayCount} days. A brief cannot change a
          trip&rsquo;s dates or its destination — they belong to the trip, and
          every member sees them. Everything else you wrote was used. To plan
          something else, {' '}
          <Link to="/trips/new">create a trip for it</Link>.
        </p>
      )}

      {draft.proposal && (
        <div className="draft-proposal">
          <p className="draft-proposal-count" aria-live="polite">
            {draft.selected.size} of {draft.proposal.activities.length} activities
            selected. Clear the ones you do not want.
          </p>

          {days.map(([date, entries]) => (
            <div className="draft-day" key={date}>
              <h3>{date}</h3>
              <ul>
                {entries.map(({ activity, index, checked }) => (
                  <li key={index} className={checked ? '' : 'draft-item-dropped'}>
                    <label>
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={() => draft.toggle(index)}
                        disabled={draft.accepting}
                      />
                      <span className="draft-item-time">
                        {hoursAndMinutes(activity.startTime)}
                      </span>
                      <span className="draft-item-body">
                        <span className="draft-item-name">{activity.name}</span>
                        <span className="draft-item-meta">
                          {activity.locationName} · {activity.activityType}
                        </span>
                        {activity.notes && (
                          <span className="draft-item-notes">{activity.notes}</span>
                        )}
                      </span>
                    </label>
                  </li>
                ))}
              </ul>
            </div>
          ))}

          <div className="draft-panel-actions">
            <button
              type="button"
              className="primary-button"
              onClick={handleAccept}
              disabled={draft.accepting || draft.generating || draft.selected.size === 0}
            >
              {draft.accepting
                ? 'Adding…'
                : draft.generating
                  ? 'Drafting…'
                  : `Add ${draft.selected.size} to itinerary`}
            </button>
          </div>
        </div>
      )}
      <p className="draft-item-meta">
        Places: <a href="https://www.geoapify.com/" target="_blank" rel="noreferrer">Geoapify</a> / <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noreferrer">© OpenStreetMap contributors</a>.
        City lookup: <a href="https://open-meteo.com/" target="_blank" rel="noreferrer">Open-Meteo</a> / <a href="https://www.geonames.org/" target="_blank" rel="noreferrer">GeoNames</a>.
      </p>
    </section>
  )
}
