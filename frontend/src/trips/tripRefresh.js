export const TRIP_UPDATED = 'trip-updated'

export function notifyTripUpdated(tripId) {
  window.dispatchEvent(new CustomEvent(TRIP_UPDATED, { detail: { tripId } }))
}

// Other browsers cannot dispatch our local event. Refresh when returning to
// the page and while it remains visible so remote joins/removals are reflected.
// Coalesce event bursts and never overlap requests from one subscription.
export function subscribeTripRefresh(refresh, { tripId, pollInterval = 30000, immediate = false } = {}) {
  let stopped = false
  let running = false
  let queued = false
  async function run() {
    if (stopped) return
    if (running) { queued = true; return }
    running = true
    try { await refresh() }
    finally {
      running = false
      if (queued && !stopped) { queued = false; request() }
    }
  }
  // Views report request errors in their own UI. Event listeners must not leave
  // a rejected promise behind if a view is disposed during a failed request.
  function request() { void run().catch(() => {}) }
  function visible() { if (document.visibilityState !== 'hidden') request() }
  function updated(event) {
    const changedId = event.detail?.tripId ?? event.detail?.id
    if (tripId == null || changedId == null || String(changedId) === String(tripId)) request()
  }
  window.addEventListener(TRIP_UPDATED, updated)
  window.addEventListener('focus', visible)
  document.addEventListener('visibilitychange', visible)
  const timer = pollInterval > 0 ? window.setInterval(visible, pollInterval) : null
  if (immediate) request()
  return () => {
    stopped = true
    window.removeEventListener(TRIP_UPDATED, updated)
    window.removeEventListener('focus', visible)
    document.removeEventListener('visibilitychange', visible)
    if (timer !== null) window.clearInterval(timer)
  }
}
