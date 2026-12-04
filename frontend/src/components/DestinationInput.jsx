import { useState } from 'react'
import { MapPin } from '@phosphor-icons/react'
import { PlaceAutocomplete } from './PlaceAutocomplete'
import { destinationLabel, destinationSelection } from '../destinations/location'
import { usePopularDestinations } from '../destinations/usePopularDestinations'

// Only the empty-input discovery list lives here. Typed searches use UC-M2.
export function DestinationInput({ value, onChange, onSelect = () => {} }) {
  const { data, error } = usePopularDestinations()
  const [open, setOpen] = useState(false)
  const [selectionRevision, setSelectionRevision] = useState(0)

  function selectPopular(city) {
    onChange(`${city.name}, ${city.country}`)
    // Resolve the popular label through the same city picker before creation.
    setSelectionRevision(current => current + 1)
    setOpen(false)
  }

  return <div className="destination-input create-trip-field"
    onFocus={() => setOpen(true)}
    onBlur={event => { if (!event.currentTarget.contains(event.relatedTarget)) setOpen(false) }}
    onKeyDown={event => { if (event.key === 'Escape') setOpen(false) }}>
    <label htmlFor="trip-destination">Destination <span className="required-mark">*</span></label>
    <PlaceAutocomplete key={selectionRevision} id="trip-destination" name="destination"
      required maxLength={255} value={value} onChange={onChange} searchPath="/destinations/cities" searchOnMount={Boolean(value)}
      onSelect={place => onSelect(destinationSelection(place))}
      formatSelection={destinationLabel}
      unavailableMessage="Destination search is temporarily unavailable. You can enter a destination manually."
      placeholder="Search a city or destination" />
    {open && !value.trim() && <div className="destination-dropdown">
      <p>{data?.ranked ? 'Popular destinations · Wikipedia interest' : 'Discover destinations'}</p>
      {!data && <p role="status">{error || 'Loading destinations…'}</p>}
      <ul>{(data?.destinations || []).map(city => <li key={`${city.name}-${city.country}`}>
        <button type="button" onClick={() => selectPopular(city)}>
          <MapPin size={19} aria-hidden="true" />
          <span><strong>{city.name}, {city.country}</strong><small>{city.theme}</small></span>
        </button>
      </li>)}</ul>
    </div>}
  </div>
}
