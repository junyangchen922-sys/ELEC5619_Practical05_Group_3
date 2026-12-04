import { travellerLabel } from '../trips/memberCount'
import { subscribeTripRefresh } from '../trips/tripRefresh'
import { useAutomaticTripCover, coverThemeStyle } from '../covers/useAutomaticTripCover'
import {useEffect,useState} from 'react'
import {Link,useLocation} from 'react-router-dom'
import {ArrowUpRight,ArrowLeft,ArrowRight,Pause,Play,MapPin} from '@phosphor-icons/react'
import {apiClient} from '../api/httpClient'
import {usePopularDestinations} from '../destinations/usePopularDestinations'
import {TripCover} from '../components/TripCover'
import {MotionScene} from '../components/MotionScene'
import {ExplorePage} from './ExplorePage'
import destinationPhotos from '../destinations/destinationPhotos.json'
const plan=city=>`/trips/new?destination=${encodeURIComponent(city.name+', '+city.country)}`
function Photo({city}){const [failed,setFailed]=useState(false);return city?.imageUrl&&!failed?<img src={city.imageUrl} alt={`${city.name}, ${city.country}`} loading="lazy" onError={()=>setFailed(true)}/>:<div className="destination-image-missing"><MapPin size={32}/><span>{city?.name||'A place to begin'}</span></div>}
export function HomePage(){
 const {data,error,retry}=usePopularDestinations(),location=useLocation()
 const [trip,setTrip]=useState(null),[tripError,setTripError]=useState(''),[selectedCity,setSelectedCity]=useState('Lisbon'),[paused,setPaused]=useState(()=>window.matchMedia('(prefers-reduced-motion: reduce)').matches)
 const automaticCover=useAutomaticTripCover(trip)
 const nextTrip=automaticCover.trip
 const nextTheme=coverThemeStyle(nextTrip)
 if(nextTheme['--bg']) nextTheme['--folio-dark']=nextTheme['--bg']
 const cities=data?.destinations||[],city=cities.find(item=>item.name===selectedCity)||cities[0]||{name:'Lisbon',country:'Portugal',theme:'Coast & culture',...destinationPhotos.Lisbon},hero=city&&{city:city.name,country:city.country,cover:city.imageUrl,video:city.name==='Lisbon'?'/assets/lisbon-film.mp4':undefined,poster:city.name==='Lisbon'?'/assets/lisbon-film-poster.jpg':undefined}
 function moveDestination(step){const current=cities.findIndex(item=>item.name===city.name);setSelectedCity(cities[(current+step+cities.length)%cities.length].name)}
 useEffect(() => {
  let active = true
  const refresh = async () => {
   try {
    const response = await apiClient.get('/trips')
    if (!active) return
    const now = new Date()
    const today = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
    setTrip((response.data || []).filter(item => item.endDate >= today).sort((a, b) => a.startDate.localeCompare(b.startDate))[0] || null)
    setTripError('')
   } catch (error) { if (active) setTripError(error.message || 'Unable to load your trips.') }
  }
  const stop = subscribeTripRefresh(refresh, { immediate: true })
  return () => { active = false; stop() }
 }, [])
 useEffect(()=>{if(location.hash==='#explore')document.getElementById('home-explore')?.scrollIntoView({behavior:window.matchMedia('(prefers-reduced-motion: reduce)').matches?'instant':'smooth'})},[location.hash])
 return <div className={`reference-home scene-${city.name.toLowerCase().replace(/[^a-z]/g,'')}`}>
  <section className="folio-hero" aria-label="Featured destination"><div className="folio-hero-scene" key={city?.name}>{hero&&(hero.cover||hero.video)?<MotionScene destination={hero} paused={paused} onBlocked={()=>setPaused(true)}/>:<div className="destination-image-missing"><MapPin size={46}/></div>}</div><div className="folio-hero-tint"/><h1>Find your<br/>next trip.</h1><div className="folio-hero-destination" key={`title-${city.name}`}><h2>{city?.name||'Somewhere new.'}</h2><p>{city?`${city.country} · ${city.theme}`:'Choose where your next chapter begins.'}</p><Link className="folio-outline light" to={city?plan(city):'/trips/new'}>Plan this trip <ArrowUpRight size={18}/></Link></div>{<div className="folio-hero-controls">{cities.length>1&&<><button aria-label="Previous destination" onClick={()=>moveDestination(-1)}><ArrowLeft size={21}/></button><button aria-label="Next destination" onClick={()=>moveDestination(1)}><ArrowRight size={21}/></button><span/></>}<button aria-label={paused?'Play background motion':'Pause background motion'} aria-pressed={!paused} onClick={()=>setPaused(!paused)}>{paused?<Play size={17} weight="fill"/>:<Pause size={17} weight="fill"/>}</button></div>}</section>
  <section className="folio-next-trip" style={nextTheme}><div className="folio-intro-copy"><p className="folio-label">Your next trip</p><h2>{trip?.name||'Start planning.'}</h2><p>{trip?`${trip.startDate} — ${trip.endDate} · ${travellerLabel(trip.memberCount)}`:'Choose a destination, dates and a budget.'}</p>{automaticCover.status==='error'&&<p role="alert">{automaticCover.error} <button type="button" className="text-link" onClick={automaticCover.retry}>Retry destination cover</button></p>}{tripError&&<p role="alert">Your trips could not be loaded. <Link to="/trips">Try My trips</Link></p>}<Link className="folio-outline light" to={trip?`/trips/${trip.id}`:'/trips/new'}>{trip?'Continue planning':'Create a trip'}<ArrowUpRight size={18}/></Link></div><Link className="folio-intro-image" to={trip?`/trips/${trip.id}`:'/trips/new'} aria-label={trip?`Open ${trip.name}`:'Create a trip'}>{trip?<TripCover trip={nextTrip}/>:<Photo city={city}/>}</Link></section>
  <section className="folio-destinations"><h2>Recommended destinations</h2>{error?<p role="alert">{error} <button onClick={retry}>Try again</button></p>:!data?<p role="status">Finding destinations…</p>:<><div className="folio-three">{cities.slice(0,3).map(c=><article key={c.name}><Link className="folio-photo-link" to={plan(c)}><Photo city={c}/><span>Plan this trip <ArrowUpRight size={19}/></span></Link><div className="folio-caption"><div><h3><Link to={plan(c)}>{c.name}</Link></h3><p>{c.country} · {c.theme}</p></div><Link aria-label={`Plan a trip to ${c.name}`} to={plan(c)}><ArrowUpRight size={21}/></Link></div></article>)}</div><details className="photo-credits"><summary>About these recommendations & photos</summary><p>{data.ranked?`${data.stale?'Last available ranking. ':''}Ranked by Wikipedia article views across six selected cities, ${data.fromDate}–${data.toDate}. This measures attention, not bookings.`:'Live popularity data is unavailable. These are curated suggestions, not a ranking.'}</p>{cities.map(c=>c.imageCreditUrl&&<a key={c.name} href={c.imageCreditUrl} target="_blank" rel="noreferrer">{c.name} photo & licence ↗ </a>)}{city?.name==='Lisbon'&&<p>Lisbon film by <a href="https://www.pexels.com/video/lisbon-aerial-19909760/" target="_blank" rel="noreferrer">Aaron Hairston / Pexels</a>.</p>}</details></>}</section>
  {cities.length>3&&<section className="folio-exhibit"><div className="folio-exhibit-heading"><h2>A little more to discover</h2><Link to="/#explore">Find your next destination <ArrowUpRight size={17}/></Link></div><div className="folio-pair">{cities.slice(3,5).map(c=><figure key={c.name}><Link to={plan(c)}><Photo city={c}/></Link><figcaption><h3>{c.name}</h3><p>{c.country} · {c.theme}</p></figcaption></figure>)}</div>{cities[5]&&<figure className="folio-wide"><Link to={plan(cities[5])}><Photo city={cities[5]}/></Link><figcaption><h3>{cities[5].name}</h3><p>{cities[5].country} · {cities[5].theme}</p></figcaption></figure>}</section>}
  <ExplorePage embedded photo={city}/>
 </div>
}
