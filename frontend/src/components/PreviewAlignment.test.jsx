import { act } from 'react'
import { createRoot } from 'react-dom/client'
import { afterEach, expect, test, vi } from 'vitest'
import { DayWeather } from '../weather/DayWeather'
import { hasMapCoordinates } from './ReferencePlaceMap'
import { BudgetOverview } from './BudgetOverview'
const mocks = vi.hoisted(() => ({panTo:vi.fn(), get:vi.fn()}))
vi.mock('../api/httpClient',()=>({apiClient:{get:mocks.get}}))
vi.mock('../auth/useSession',()=>({useSession:()=>({user:{id:1}})}))
vi.mock('react-leaflet',()=>({useMap:()=>({panTo:mocks.panTo}), Marker:({children,eventHandlers,icon})=><button data-marker={icon.options.className} onClick={eventHandlers.click}>{children}</button>, Tooltip:({children})=><span>{children}</span>}))
let root, node
async function mount(component){globalThis.IS_REACT_ACT_ENVIRONMENT=true;window.matchMedia=()=>({matches:false});node=document.createElement('div');document.body.append(node);root=createRoot(node);await act(async()=>root.render(component))}
afterEach(async()=>{await act(async()=>root?.unmount());node?.remove();vi.clearAllMocks()})
test('weather absence distinguishes an unavailable provider from an out-of-window day',async()=>{
 const retry=vi.fn();await mount(<DayWeather weather={{status:'REQUEST_FAILED',retry}}/>);
 expect(node.textContent).toContain('temporarily unavailable');await act(async()=>node.querySelector('button').click());expect(retry).toHaveBeenCalledOnce();
 await act(async()=>root.render(<DayWeather day={{available:false}} weather={{retry}}/>));expect(node.textContent).toContain('outside the forecast window');expect(node.querySelector('button')).toBeNull()
})
test('only real valid coordinates can become map pins',()=>{expect(hasMapCoordinates({latitude:0,longitude:0})).toBe(true);expect(hasMapCoordinates({latitude:null,longitude:1})).toBe(false);expect(hasMapCoordinates({latitude:91,longitude:1})).toBe(false)})
test('budget distinguishes group budget, personal remaining and settled balance using actual response fields',async()=>{
 mocks.get.mockImplementation(url=>Promise.resolve({data:url.endsWith('/budget')?{groupBudget:4200,totalSpent:702,remainingBudget:3498,categories:[{category:'Transport',allocatedAmount:650,spent:90}],members:[{userId:1,personalBudget:1500,share:256,remaining:1244}]}:[{userId:1,outstandingBalance:30}]}));
 await mount(<BudgetOverview tripId={2} trip={{groupSize:3}}/>);expect(node.textContent).toContain('4,200');expect(node.textContent).toContain('1,244.00');expect(node.textContent).toContain('650.00 planned');expect(node.querySelector('a[href="#balances"]')).not.toBeNull();expect(node.querySelector('.budget-spread')).not.toBeNull();expect(node.querySelector('.spending-ring')).toBeNull()
})
