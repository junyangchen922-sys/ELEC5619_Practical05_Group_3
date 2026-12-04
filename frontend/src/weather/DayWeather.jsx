
import { CloudSun } from '@phosphor-icons/react'
import { Link } from 'react-router-dom'
import { forecastFeedback } from './forecastFeedback'

const temperature = (value) =>
  typeof value === 'number' ? `${Math.round(value)}°` : null

/**
 * The forecast for one day of the itinerary, shown beside that day's heading
 * (UC-W1 main flow step 5).
 *
 * `day` is null when the trip has no forecast at all; the surrounding page says
 * why once rather than repeating it against every date.
 */
function ForecastAction({ feedback, weather, tripId }) {
  if (feedback.action === 'destination' && tripId) {
    return <Link className="text-link" to={`/trips/${tripId}`}>Confirm destination</Link>
  }
  if (feedback.action === 'retry' && weather?.retry) {
    return <button type="button" className="text-link" onClick={weather.retry}>Retry forecast</button>
  }
  return null
}

export function WeatherNotice({ weather, day, tripId, className }) {
  const feedback = forecastFeedback(weather, day)
  return <p className={className} role="status"><span>{feedback.message}</span>{' '}<ForecastAction feedback={feedback} weather={weather} tripId={tripId} /></p>
}

export function DayWeather({ day, weather, tripId }) {
  if (!day || !day.available) {
    const feedback = forecastFeedback(weather, day)
    return <span className="weather-note" role="status"><CloudSun size={21}/><span><strong>{feedback.title}</strong><small>{feedback.message}</small><ForecastAction feedback={feedback} weather={weather} tripId={tripId} /></span></span>
  }

  const high = temperature(day.maxTemp)
  const low = temperature(day.minTemp)
  const summary = day.description || day.condition || ''

  return (
    <span className="day-weather" title={summary}>
      {day.icon && (
        <img
          className="day-weather-icon"
          src={`https://openweathermap.org/img/wn/${day.icon}@2x.png`}
          alt=""
          width="40"
          height="40"
          loading="lazy"
        />
      )}
      <span className="day-weather-temps">
        {high && <strong>{high}</strong>}
        {low && <span>{low}</span>}
      </span>
      {summary && <span className="day-weather-summary">{summary}</span>}
    </span>
  )
}
