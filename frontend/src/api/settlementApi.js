import { apiClient } from './httpClient'

export function getSettlement(tripId) {
  return apiClient.get(`/trips/${tripId}/settlement`)
}

export function markTransferSent(tripId, transferId) {
  return apiClient.post(`/trips/${tripId}/settlement/transfers/${transferId}/sent`)
}

export function confirmTransferReceived(tripId, transferId) {
  return apiClient.post(`/trips/${tripId}/settlement/transfers/${transferId}/confirm`)
}

export function disputeTransfer(tripId, transferId) {
  return apiClient.post(`/trips/${tripId}/settlement/transfers/${transferId}/dispute`)
}

export function withdrawTransfer(tripId, transferId) {
  return apiClient.post(`/trips/${tripId}/settlement/transfers/${transferId}/withdraw`)
}
