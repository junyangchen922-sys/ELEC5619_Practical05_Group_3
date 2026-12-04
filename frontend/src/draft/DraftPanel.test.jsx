import { afterEach, expect, test, vi } from 'vitest'
import { mountComponent } from '../testing/mountComponent'
const mocks = vi.hoisted(() => ({generate:vi.fn(), proposal:null}))
vi.mock('./useTripSummary', () => ({useTripSummary:()=>({destination:'Melbourne',startDate:'2026-11-01',endDate:'2026-11-06'})}))
vi.mock('./useDraftItinerary', () => ({useDraftItinerary:()=>({generate:mocks.generate,proposal:mocks.proposal,selected:new Set(),generating:false,accepting:false})}))
import { DraftPanel } from './DraftPanel'
let page
afterEach(async()=>{await page?.unmount();vi.clearAllMocks()})
test('draft scope from main remains visible in the redesigned panel', async()=>{
 page=mountComponent(<DraftPanel tripId="5" onAccepted={()=>{}}/>);await page.render()
 expect(page.text()).toContain('Drafting for Melbourne')
 expect(page.text()).toContain('6 days')
 expect(page.container.querySelector('.draft-scope')).not.toBeNull()
 await page.click([...page.container.querySelectorAll('button')].find(b=>b.textContent==='Generate draft'))
 expect(mocks.generate).toHaveBeenCalledWith('',null)
})
