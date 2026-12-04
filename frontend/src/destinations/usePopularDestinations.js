import { useEffect, useState } from 'react'
import { apiClient } from '../api/httpClient'
import destinationPhotos from './destinationPhotos.json'
export function usePopularDestinations() {
  const [data, setData] = useState(null)
  const [error, setError] = useState('')
  const [retry, setRetry] = useState(0)
  useEffect(() => {
    const controller = new AbortController()
    apiClient.get('/destinations/popular', { signal: controller.signal }).then(response => {
      if (!controller.signal.aborted) { setData({...response.data, destinations:(response.data?.destinations||[]).map(city=>({...city,...(destinationPhotos[city.name]||{})}))}); setError('') }
    }).catch(err => { if (!controller.signal.aborted) setError(err.message || 'Destinations could not be loaded.') })
    return () => controller.abort()
  }, [retry])
  return { data, error, retry: () => { setError(''); setData(null); setRetry(value => value + 1) } }
}
