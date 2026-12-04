// Display order only: never rewrite saved dates, times, or versions.
// Untimed activities follow scheduled stops; ties retain their stored order.
export function chronologicalActivities(activities = []) {
  return [...activities].sort((left, right) => {
    const day = (left.activityDate ?? '').localeCompare(right.activityDate ?? '')
    if (day) return day
    const leftTime = left.startTime || null
    const rightTime = right.startTime || null
    if (leftTime === null && rightTime !== null) return 1
    if (leftTime !== null && rightTime === null) return -1
    const time = (leftTime ?? '').localeCompare(rightTime ?? '')
    if (time) return time
    return (left.sortOrder ?? 0) - (right.sortOrder ?? 0) ||
      String(left.id ?? '').localeCompare(String(right.id ?? ''), undefined, { numeric: true })
  })
}
