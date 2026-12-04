/** The same reason and recovery action are used everywhere a forecast appears. */
export function forecastFeedback(weather, day) {
  if (weather?.loading) return {
    title: 'Loading forecast…', message: 'Checking the forecast for this day.', action: null,
  }
  if (weather?.status === 'DESTINATION_NOT_SET') return {
    title: 'Destination needed',
    message: 'Add a confirmed destination to this trip to see the forecast.',
    action: 'destination',
  }
  if (weather?.status === 'DESTINATION_UNRESOLVED') return {
    title: 'Confirm the destination',
    message: 'We could not locate this destination. Confirm its city, state or province, and country.',
    action: 'destination',
  }
  if (weather?.status === 'SERVICE_UNAVAILABLE' || weather?.status === 'REQUEST_FAILED') return {
    title: 'Forecast unavailable',
    message: 'Weather is temporarily unavailable. Your itinerary is unaffected.',
    action: 'retry',
  }
  if (day?.available === false || weather?.status === 'OUTSIDE_FORECAST_WINDOW') return {
    title: 'Outside the forecast window',
    message: 'This date is outside the forecast window. Check again closer to the trip.',
    action: null,
  }
  return {
    title: 'Forecast unavailable',
    message: 'Weather is temporarily unavailable. Your itinerary is unaffected.',
    action: 'retry',
  }
}
