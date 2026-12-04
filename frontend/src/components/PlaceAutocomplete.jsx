import { useEffect, useState } from 'react'
import { apiClient } from '../api/httpClient'

export function PlaceAutocomplete({
  id, name, value, onChange, onSelect = () => {}, placeholder, required = false,
  inputRef, searchOnMount = false, searchPath = '/places/search',
  near,
  formatSelection = (place) => place.name,
  maxLength, unavailableMessage = 'Place search is temporarily unavailable. You can enter a location manually.',
}) {
  const [results, setResults] = useState({ term: '', suggestions: [], error: '', loading: false })
  const [selectedName, setSelectedName] = useState(() => searchOnMount ? '' : value.trim())
  const term = value.trim()
  const active = term.length >= 2 && term !== selectedName
  const suggestions = active && results.term === term ? results.suggestions : []
  const error = active && results.term === term ? results.error : ''
  const searching = active && (results.term !== term || results.loading)

  useEffect(() => {
    const term = value.trim()
    if (term.length < 2 || term === selectedName) return

    const controller = new AbortController()
    const timer = window.setTimeout(async () => {
      setResults({ term, suggestions: [], error: '', loading: true })
      try {
        const searchTerm = searchPath === '/destinations/cities' ? term.split(',')[0].trim() : term
        const nearby = searchPath === '/places/search' &&
          Number.isFinite(Number(near?.latitude)) && Number.isFinite(Number(near?.longitude)) &&
          near?.latitude != null && near?.longitude != null
        const bias = nearby ? `&lat=${encodeURIComponent(near.latitude)}&lon=${encodeURIComponent(near.longitude)}` : ''
        const response = await apiClient.get(`${searchPath}?q=${encodeURIComponent(searchTerm)}${bias}`,
          { signal: controller.signal })
        if (!controller.signal.aborted) {
          setResults({ term, suggestions: response.data ?? [], error: '', loading: false })
        }
      } catch (cause) {
        if (!controller.signal.aborted) {
          setResults({ term, suggestions: [],
            error: cause.status === 503 ? unavailableMessage : cause.message,
            loading: false })
        }
      }
    }, 350)

    return () => {
      window.clearTimeout(timer)
      controller.abort()
    }
  }, [value, selectedName, unavailableMessage, searchPath, near?.latitude, near?.longitude])

  function handleSelect(place) {
    const selectedValue = formatSelection(place)
    setSelectedName(selectedValue)
    setResults({ term: '', suggestions: [], error: '', loading: false })
    onChange(selectedValue)
    onSelect(place)
  }

  return (
    <div className="place-autocomplete">
      <input ref={inputRef} id={id} name={name} type="search" value={value} placeholder={placeholder}
        required={required} maxLength={maxLength}
        onChange={(event) => {
          setSelectedName('')
          setResults({ term: '', suggestions: [], error: '', loading: false })
          onChange(event.target.value)
        }}
        aria-describedby={error ? `${id}-search-error` : undefined} />
      {searching && <p role="status">Searching…</p>}
      {error && <p id={`${id}-search-error`} role="alert">{error}</p>}
      {!searching && value.trim().length >= 2 && !error && !suggestions.length &&
        value.trim() !== selectedName && <p>No matches found. Try another search or enter it manually.</p>}
      {!!suggestions.length && (
        <ul className="place-suggestions" aria-label="Place suggestions">
          {suggestions.map((place, index) => (
            <li key={`${place.latitude}-${place.longitude}-${index}`}>
              <button type="button" onClick={() => handleSelect(place)}>
                <strong>{place.name}</strong>
                {(place.description || place.countryCode) && <span>{place.description || [place.region, place.countryCode].filter(Boolean).join(', ')}</span>}
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
