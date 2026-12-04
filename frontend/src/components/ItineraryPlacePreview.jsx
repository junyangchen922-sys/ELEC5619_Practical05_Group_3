import { ReferencePlaceMap, hasMapCoordinates } from './ReferencePlaceMap'
import { ArrowLeft, ArrowRight, MapPin } from '@phosphor-icons/react'

export function ItineraryPlacePreview({ activities, activity, onSelect }) {
  if (!activity) return null
  const index = activities.findIndex(item => item.id === activity.id)
  const hasLocation = hasMapCoordinates(activity)
  return <aside className="place-preview" aria-label="Selected place">
    <div className="preview-top"><em>A closer look</em><span><MapPin size={14} /> Map</span></div>
    <div className="place-media">
      {hasLocation ? <ReferencePlaceMap activities={activities} active={activity.id} onSelect={onSelect} className="place-preview-map" /> : <div className="place-preview-empty"><MapPin size={34} /><p>No location pin yet.</p></div>}
    </div>
    <div className="place-caption"><span className="eyebrow">STOP {String(index + 1).padStart(2, '0')} / {activity.startTime?.slice(0, 5) || 'YOUR OWN TIME'}</span><h3>{activity.name}</h3><p><MapPin size={13} />{activity.locationName || 'A place to be decided'}</p></div>
    <div className="preview-bottom"><small>{hasLocation ? 'Saved place location' : 'Location pin not set'}</small><div>
      <button type="button" aria-label="Previous place preview" disabled={index <= 0} onClick={() => onSelect(activities[index - 1].id)}><ArrowLeft size={16} /></button>
      <button type="button" aria-label="Next place preview" disabled={index >= activities.length - 1} onClick={() => onSelect(activities[index + 1].id)}><ArrowRight size={16} /></button>
    </div></div>
  </aside>
}
