import { useAutomaticTripCover, coverThemeStyle, coverFields } from '../covers/useAutomaticTripCover'
import { useEffect, useRef, useState } from 'react'
import { Link, NavLink, Navigate, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { Plus, SuitcaseRolling, SignOut, List, X, House, Compass, CalendarBlank, MapTrifold, Wallet, Users, SquaresFour, Images, ArrowUpRight } from '@phosphor-icons/react'
import { apiClient } from '../api/httpClient'
import { useSession } from '../auth/useSession'
import { sessionStore } from '../auth/sessionStore'
import { AccountAvatar } from '../account/AccountAvatar'
import { subscribeTripRefresh } from '../trips/tripRefresh'
import './AppLayoutAccessibility.css'
const sections=[['','Overview',SquaresFour],['itinerary','Itinerary',CalendarBlank],['map','Map',MapTrifold],['budget','Budget',Wallet],['members','Members',Users],['album','Shared album',Images]]
export function AppLayout(){
 const session=useSession(),location=useLocation(),navigate=useNavigate()
 const [busy,setBusy]=useState(false),[error,setError]=useState(''),[open,setOpen]=useState(false),[trip,setTrip]=useState(null)
 const [themePreview,setThemePreview]=useState(null)
 const [mobile,setMobile]=useState(()=>window.matchMedia?.('(max-width: 900px)').matches ?? false)
 const sidebarRef=useRef(null),menuButtonRef=useRef(null),closeButtonRef=useRef(null)
 const tripRequest=useRef(0)
 const automaticCover=useAutomaticTripCover(trip)
 const id=location.pathname.match(/^\/trips\/(\d+)(?:\/|$)/)?.[1],home=location.pathname==='/'
 const protectedPage=/^\/trips(?:\/|$)/.test(location.pathname)||['/','/explore','/account'].includes(location.pathname)
 useEffect(()=>{
  let active=true
  setTrip(null)
  if(!id||session.status!=='authenticated')return
  const refresh=()=>{
   const request=++tripRequest.current
   return apiClient.get(`/trips/${id}`).then(r=>{
    if(active&&request===tripRequest.current)setTrip(r.data)
   }).catch(cause=>{
    if(!active||request!==tripRequest.current||![403,404].includes(cause.status))return
    setTrip(null)
    navigate('/trips',{replace:true,state:{tripUnavailableMessage:cause.status===403?'You no longer have access to this trip. Your membership may have changed.':'This trip is no longer available. It may have been deleted by its owner.'}})
   })
  }
  const stop=subscribeTripRefresh(refresh,{tripId:id,immediate:true})
  return()=>{active=false;stop()}
 },[id,session.status,session.user?.id,navigate])
 useEffect(()=>{
  setThemePreview(null)
  const preview=event=>{
   if(!id||session.status!=='authenticated'||String(event.detail?.tripId)!==id)return
   const saved=event.detail?.savedTrip
   if(saved&&String(saved.id)===id){tripRequest.current++;setTrip(previous=>previous&&String(previous.id)===id?{...previous,...coverFields(saved)}:saved)}
   setThemePreview(event.detail?.theme?{tripId:id,theme:event.detail.theme}:null)
  }
  window.addEventListener('trip-theme-preview',preview)
  return()=>window.removeEventListener('trip-theme-preview',preview)
 },[id,session.status,session.user?.id])
 useEffect(()=>{setOpen(false);if(location.hash!=='#explore')window.scrollTo({top:0,behavior:'instant'})},[location.pathname,location.hash])
 useEffect(()=>{
  const query=window.matchMedia?.('(max-width: 900px)')
  if(!query)return
  const update=()=>{setMobile(query.matches);if(!query.matches)setOpen(false)}
  query.addEventListener('change',update)
  return()=>query.removeEventListener('change',update)
 },[])
 useEffect(()=>{
  if(!open||!mobile)return
  const sidebar=sidebarRef.current,trigger=menuButtonRef.current,overflow=document.body.style.overflow
  document.body.style.overflow='hidden'
  closeButtonRef.current?.focus()
  const focusable=()=>[...sidebar.querySelectorAll('a[href], button:not(:disabled), [tabindex="0"]')].filter(node=>!node.hidden)
  const keydown=event=>{
   if(event.key==='Escape'){event.preventDefault();setOpen(false);return}
   if(event.key!=='Tab')return
   const nodes=focusable(),first=nodes[0],last=nodes.at(-1)
   if(event.shiftKey&&(document.activeElement===first||!sidebar.contains(document.activeElement))){event.preventDefault();last?.focus()}
   else if(!event.shiftKey&&(document.activeElement===last||!sidebar.contains(document.activeElement))){event.preventDefault();first?.focus()}
  }
  const containFocus=event=>{if(!sidebar.contains(event.target))closeButtonRef.current?.focus()}
  document.addEventListener('keydown',keydown)
  document.addEventListener('focusin',containFocus)
  return()=>{document.removeEventListener('keydown',keydown);document.removeEventListener('focusin',containFocus);document.body.style.overflow=overflow;if(trigger?.isConnected)trigger.focus()}
 },[open,mobile])
 async function logout(){if(busy)return;setBusy(true);setError('');try{await sessionStore.logout();navigate('/login',{replace:true,state:{message:'You have signed out.'}})}catch(e){setError(e.message)}finally{setBusy(false)}}
 if(protectedPage&&session.status==='anonymous')return <Navigate to="/login" replace state={{redirectTo:location.pathname+location.search+location.hash}}/>
 const styles=id&&String(automaticCover.trip?.id)===id?{...coverThemeStyle(automaticCover.trip),...(themePreview?.tripId===id?coverThemeStyle({coverTheme:themePreview.theme}):{})}:undefined
 const page=id?(sections.find(([p])=>p&&location.pathname.endsWith('/'+p))?.[1]||(/expenses\/settlement/.test(location.pathname)?'Settle up':/expenses/.test(location.pathname)?(location.hash==='#add'?'Add expense':location.hash==='#expenses'?'Expenses':location.hash==='#balances'?'Balances':'Budget'):/draft/.test(location.pathname)?'AI draft':/review/.test(location.pathname)?'Review the plan':'Overview')):home?'Home':location.pathname==='/account'?'Account':location.pathname==='/trips/new'?'Create a trip':'My trips'
 const navClass=({isActive})=>isActive?'current':''
 return <div className={`app ${home?'home-route':''} ${id&&page==='Overview'?'overview-route':''}`} style={styles}>
  <a className="skip-link" href="#main-content" inert={mobile&&open}>Skip to content</a>
  {open&&mobile&&<button className="nav-scrim" tabIndex={-1} aria-hidden="true" onClick={()=>setOpen(false)}/>}
  <aside id="app-navigation" ref={sidebarRef} className={`sidebar ${open?'open':''}`} role={mobile&&open?'dialog':undefined} aria-modal={mobile&&open?true:undefined} aria-label="Navigation" inert={mobile&&!open}><Link className="brand" to="/">Trip<br/><em>Planner.</em></Link><button ref={closeButtonRef} className="nav-close icon-btn" aria-label="Close navigation" onClick={()=>setOpen(false)}><X size={22}/></button>
   <Link className="sidebar-create" to="/trips/new"><Plus size={16}/>Create a trip</Link>
   <nav className="global-nav" aria-label="Main navigation"><Link className={home&&location.hash!=='#explore'?'current':''} to="/"><House size={18}/>Home<ArrowUpRight size={12}/></Link><Link className={home&&location.hash==='#explore'?'current':''} to="/#explore" onClick={()=>document.getElementById('home-explore')?.scrollIntoView({behavior:'smooth'})}><Compass size={18}/>Explore<ArrowUpRight size={12}/></Link><NavLink end className={navClass} to="/trips"><SuitcaseRolling size={18}/>My trips<ArrowUpRight size={12}/></NavLink></nav>
   {id&&<><div className="sidebar-trip"><Link to={`/trips/${id}`}>{trip?.name||'Your journey'}</Link><small>{trip?.destination}</small></div><nav className="trip-nav" aria-label="Current trip">{sections.map(([path,label,Icon])=><NavLink end={path===''} key={path} className={({isActive})=>{const active=path==='budget'?/\/(budget|expenses)(?:\/|$)/.test(location.pathname):path==='itinerary'?/\/(itinerary|draft|review)(?:\/|$)/.test(location.pathname):isActive;return `session-nav-button ${active?'current active':''}`}} to={`/trips/${id}${path?'/'+path:''}`}><Icon size={18}/>{label}</NavLink>)}</nav></>}
   <div className="sidebar-bottom">{session.status==='authenticated'?<><Link to="/account"><AccountAvatar user={session.user}/><span>{session.user.displayName||session.user.email}<small>Account & preferences</small></span></Link><button className="logout-link" disabled={busy} onClick={logout}><SignOut size={15}/>{busy?'Signing out…':'Log out'}</button></>:session.status==='anonymous'&&<Link to="/login">Log in</Link>}</div>
  </aside><div className="main-area" inert={mobile&&open}><header className="topbar"><button ref={menuButtonRef} className="mobile-menu icon-btn" aria-label="Open navigation" aria-expanded={open} aria-controls="app-navigation" onClick={()=>setOpen(true)}><List size={23}/></button><nav aria-label="Breadcrumb">{id&&<><Link to="/trips">My trips</Link><span>/</span><Link to={`/trips/${id}`}>{trip?.name||'Trip'}</Link><span>/</span></>}<strong>{page}</strong></nav>{id&&<Link className="invite-link" aria-label={trip?.owner?'Invite a friend':'Your group'} to={`/trips/${id}/members${trip?.owner?'?invite=1':''}`}><Users size={16}/><span>{trip?.owner?'Invite a friend':'Your group'}</span></Link>}</header>
   <main className={`main-content ${id&&page==='Overview'?'hero-page':''}`} id="main-content" tabIndex={-1}>{automaticCover.status==='error'&&<div className="notice error" role="alert">{automaticCover.error} <button type="button" className="text-link" onClick={automaticCover.retry}>Retry destination cover</button></div>}{error&&<p role="alert" className="notice error">{error}</p>}{session.status==='error'?<div role="alert" className="empty-state"><p>{session.error}</p><button onClick={()=>sessionStore.refresh()}>Retry</button></div>:protectedPage&&session.status==='loading'?<p role="status" className="empty-state">Checking your session…</p>:<Outlet key={`${session.user?.id??'anonymous'}-${id||'global'}`}/>}</main>
   <footer className="site-footer"><span>Trip Planner</span><Link to="/trips/new">Make room for another journey ↗</Link></footer></div>
 </div>
}
