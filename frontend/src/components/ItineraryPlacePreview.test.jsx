import { act } from 'react'
import { createRoot } from 'react-dom/client'
import { afterEach, expect, test, vi } from 'vitest'
import { ItineraryPlacePreview } from './ItineraryPlacePreview'
vi.mock('./ReferencePlaceMap', async importOriginal => ({
  ...await importOriginal(),
  ReferencePlaceMap: ({active}) => <div data-testid="map" data-active={active}/>,
}))
let root, container
afterEach(async () => { await act(async () => root?.unmount()); container?.remove() })
test('preview always shows the saved map even when a photo exists; navigation and missing-location state remain', async () => {
  globalThis.IS_REACT_ACT_ENVIRONMENT = true
  container = document.createElement('div'); document.body.append(container)
  const activities = [{ id: 1, name: 'Museum', hasPhoto: true, latitude:-37.8,longitude:144.9 }, { id: 2, name: 'Garden', hasPhoto: false }]
  const onSelect = vi.fn()
  await act(async () => { root=createRoot(container);root.render(<ItineraryPlacePreview activities={activities} activity={activities[0]} onSelect={onSelect}/>) })
  expect(container.querySelector('[data-testid="map"]').getAttribute('data-active')).toBe('1')
  expect(container.querySelector('img')).toBeNull()
  expect(container.textContent).not.toMatch(/Photo|Retry photo|photograph/)
  expect(container.querySelector('[aria-label="Previous place preview"]').disabled).toBe(true)
  await act(async () => container.querySelector('[aria-label="Next place preview"]').click())
  expect(onSelect).toHaveBeenCalledWith(2)
  await act(async () => root.render(<ItineraryPlacePreview activities={activities} activity={activities[1]} onSelect={onSelect}/>))
  expect(container.textContent).toContain('No location pin yet.')
  expect(container.querySelector('[data-testid="map"]')).toBeNull()
})
