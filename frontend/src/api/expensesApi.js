import { apiClient } from './httpClient'

export function getTrip(tripId) {
  return apiClient.get(`/trips/${tripId}`)
}

export function getExpenses(tripId) {
  return apiClient.get(`/trips/${tripId}/expenses`)
}

export function getBalances(tripId) {
  return apiClient.get(`/trips/${tripId}/balances`)
}

export function getActivities(tripId) {
  return apiClient.get(`/trips/${tripId}/activities`)
}

export function recordExpense(tripId, payload) {
  return apiClient.post(`/trips/${tripId}/expenses`, payload)
}

export function getMembers(tripId) {
  return apiClient.get(`/trips/${tripId}/members`)
}
