export function localDateKey(date = new Date()) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

export function tripStatus(trip, today = localDateKey()) {
  if (trip.endDate < today) return 'Past'
  return trip.startDate > today ? 'Upcoming' : 'In progress'
}

export function visibleTrips(trips, category, query, today = localDateKey()) {
  const search = query.trim().toLocaleLowerCase()
  return trips.filter((trip) => {
    const past = tripStatus(trip, today) === 'Past'
    return (category === 'past' ? past : !past) &&
      `${trip.name ?? ''} ${trip.destination ?? ''}`.toLocaleLowerCase().includes(search)
  }).sort((a, b) => category === 'past'
    ? b.endDate.localeCompare(a.endDate) || b.startDate.localeCompare(a.startDate)
    : a.startDate.localeCompare(b.startDate))
}
