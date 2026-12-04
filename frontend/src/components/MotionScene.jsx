import {useEffect,useRef,useState} from 'react';

export function MotionScene({destination,paused=false,cover,onBlocked}){
  const video=useRef(null),host=useRef(null),[failed,setFailed]=useState(false);
  const source=!cover&&destination.video;
  useEffect(()=>setFailed(false),[source]);
  useEffect(()=>{
    const media=video.current;if(!media)return;
    let visible=true,disposed=false;
    const sync=()=>{if(disposed)return;if(paused||document.hidden||!visible)media.pause();else media.play().catch(()=>!disposed&&onBlocked?.());};
    const observer=new IntersectionObserver(([entry])=>{visible=entry.isIntersecting;sync();},{threshold:.05});
    observer.observe(host.current);document.addEventListener('visibilitychange',sync);sync();
    return()=>{disposed=true;observer.disconnect();document.removeEventListener('visibilitychange',sync);media.pause();};
  },[source,paused,failed]);
  return <div ref={host} className={`motion-scene ${paused?'motion-paused':''}`}>
    {source&&!failed?<video ref={video} muted loop playsInline autoPlay={!paused} preload="auto" poster={destination.poster||destination.cover} src={source} aria-label={`${destination.city} aerial video`} onError={()=>setFailed(true)}/>:<img src={cover||destination.cover} alt={`${destination.city}, ${destination.country}`}/>}
  </div>;
}
