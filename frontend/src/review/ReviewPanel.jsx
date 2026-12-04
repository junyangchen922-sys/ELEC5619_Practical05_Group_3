import { useItineraryReview } from './useItineraryReview'
import { Link } from 'react-router-dom'
import {
  CATEGORY_LABELS,
  coverageNotes,
  groupFindingsByDate,
  itinerarySignature,
  reportIsStale,
} from './reviewReport'

/**
 * UC-R1, beside the itinerary it describes.
 *
 * A review is a report and nothing else (AC-R2), so the panel offers no way to
 * act on a finding beyond reading it and editing the itinerary yourself. Each
 * finding links to the activities it is about, which is the shortest path from
 * reading a problem to fixing it without the review doing the fixing.
 */
export function ReviewPanel({ tripId, activities = [], activitiesUnavailable = false }) {
  const review = useItineraryReview(tripId)
  const report = review.report

  const activityNames = Object.fromEntries(
    activities.filter((activity) => activity?.id != null)
      .map((activity) => [activity.id, activity.name]),
  )

  const grouped = report ? groupFindingsByDate(report.findings) : []
  const notes = coverageNotes(report, activityNames)
  const stale = reportIsStale(report, itinerarySignature(activities))

  function activityLink(activityId, findingDate) {
    const activity = activities.find(item => String(item.id) === String(activityId))
    const query = new URLSearchParams({ date: activity?.activityDate || findingDate, activity: String(activityId) })
    return `/trips/${tripId}/itinerary?${query}`
  }

  return (
    <section className="review-panel" aria-label="AI itinerary review">
      <div className="review-panel-head">
        <p className="eyebrow">Assistant</p>
        <h2>Review this itinerary</h2>
        <p className="review-panel-lead">
          The assistant checks how far apart your activities are, how full each
          day is, and how the forecast suits what you have planned. It only
          reports — nothing is changed for you.
        </p>
      </div>

      <div className="review-panel-actions">
        <button
          type="button"
          className="primary-button"
          onClick={() => review.review(activities)}
          disabled={review.reviewing || activitiesUnavailable}
        >
          {review.reviewing ? 'Reviewing…' : report ? 'Review again' : 'Review itinerary'}
        </button>
        {report && !review.reviewing && (
          <button type="button" className="review-dismiss" onClick={review.dismiss}>
            Dismiss
          </button>
        )}
      </div>

      {review.reviewing && (
        <p role="status" className="review-progress">
          Reading the itinerary and the forecast. This takes around twenty seconds.
        </p>
      )}

      {review.error && (
        <p role="alert" className="review-error">{review.error}</p>
      )}

      {report && activitiesUnavailable && (
        <p role="status" className="review-stale">The latest itinerary could not be verified. Refresh it before relying on this review.</p>
      )}

      {stale && (
        <p role="status" className="review-stale">
          The itinerary has changed since this review was produced. Review again
          to check the current plan.
        </p>
      )}

      {report?.outcome === 'NOTHING_TO_REVIEW' && (
        <p className="review-verdict">
          There is nothing to review yet. Add an activity and the assistant can
          look at how the days fit together.
        </p>
      )}

      {report?.outcome === 'SOUND' && (
        <p className="review-verdict review-verdict-sound">
          This itinerary looks sound. Nothing stood out as a problem.
        </p>
      )}

      {notes.length > 0 && (
        <ul className="review-coverage" aria-label="What the review could not check">
          {notes.map((note) => <li key={note}>{note}</li>)}
        </ul>
      )}

      {grouped.map(([date, findings]) => (
        <div className="review-day" key={date}>
          <h3>{date}</h3>
          <ul>
            {findings.map((finding, index) => (
              <li className="review-finding" key={`${date}-${finding.category}-${index}`}>
                <span className={`review-tag review-tag-${finding.category.toLowerCase()}`}>
                  {CATEGORY_LABELS[finding.category] ?? finding.category}
                </span>
                <p>{finding.summary}</p>
                {finding.activityIds?.length > 0 && (
                  <p className="review-finding-links">
                    {finding.activityIds.map((activityId) => (
                      <Link
                        key={activityId}
                        to={activityLink(activityId, date)}
                      >
                        {activityNames[activityId] ?? `Activity ${activityId}`}
                      </Link>
                    ))}
                  </p>
                )}
              </li>
            ))}
          </ul>
        </div>
      ))}
    </section>
  )
}
