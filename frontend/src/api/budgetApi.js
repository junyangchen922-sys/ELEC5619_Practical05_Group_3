import { apiClient } from './httpClient'

export function getBudgetSummary(tripId) {
  return apiClient.get(`/trips/${tripId}/budget`)
}
