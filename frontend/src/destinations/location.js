export function destinationLabel(place) {
  const country = new Intl.DisplayNames(['en'], { type: 'region' }).of(place.countryCode)
  return [place.name, place.region, country].filter(Boolean).join(', ')
}
export function destinationSelection(place) {
  return { name: place.name, region: place.region, countryCode: place.countryCode,
    latitude: place.latitude, longitude: place.longitude, providerId: place.providerId }
}
