import { Navigate, useParams } from 'react-router-dom'

export function BudgetPage() {
  const { tripId } = useParams()
  return <Navigate to={`/trips/${tripId}/expenses#overview`} replace />
}