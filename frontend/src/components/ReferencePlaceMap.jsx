import { useEffect, useRef, useState } from 'react'
import Map from 'ol/Map.js'
import View from 'ol/View.js'
import Feature from 'ol/Feature.js'
import Point from 'ol/geom/Point.js'
import VectorSource from 'ol/source/Vector.js'
import VectorLayer from 'ol/layer/Vector.js'
import LayerGroup from 'ol/layer/Group.js'
import { Style, Circle, Fill, Stroke, Text } from 'ol/style.js'
import { fromLonLat } from 'ol/proj.js'
import { defaults } from 'ol/control.js'
import { apply } from 'ol-mapbox-style'
import 'ol/ol.css'
export const hasMapCoordinates = a => a?.latitude != null && a?.longitude != null && Number.isFinite(Number(a.latitude)) && Number.isFinite(Number(a.longitude)) && Math.abs(Number(a.latitude))<=90 && Math.abs(Number(a.longitude))<=180
export function ReferencePlaceMap({ activities, active, onSelect, center, className='' }) {
  const target=useRef(null), map=useRef(null), source=useRef(null), select=useRef(onSelect)
  select.current=onSelect
  const [failed,setFailed]=useState(false)
  useEffect(()=>{
    let disposed=false
    const points=new VectorSource();source.current=points
    const pins=new VectorLayer({source:points,zIndex:100,style:feature=>{
      const chosen=feature.get('selected')
      return new Style({image:new Circle({radius:chosen?11:8,fill:new Fill({color:chosen?'#ad8152':'#285a62'}),stroke:new Stroke({color:'#fff',width:2})}),text:new Text({text:chosen?feature.get('name'):String(feature.get('number')),font:chosen?'11px Manrope,sans-serif':'10px Manrope,sans-serif',offsetY:chosen?-27:0,fill:new Fill({color:chosen?'#23474a':'#fff'}),backgroundFill:chosen?new Fill({color:'#f1eee3'}):undefined,padding:[6,8,6,8]})})
    }})
    const base=new LayerGroup()
    const instance=new Map({target:target.current,controls:defaults({rotate:false,attributionOptions:{collapsible:false}}),view:new View({center:fromLonLat([0,0]),zoom:2}),layers:[base,pins]});map.current=instance
    apply(base,'https://tiles.openfreemap.org/styles/positron').catch(()=>{if(!disposed)setFailed(true)})
    instance.on('singleclick',event=>instance.forEachFeatureAtPixel(event.pixel,feature=>{if(feature.get('stop')){select.current?.(feature.get('id'));return feature}}))
    const resize=new ResizeObserver(()=>instance.updateSize());resize.observe(target.current)
    return()=>{disposed=true;resize.disconnect();instance.setTarget(undefined);instance.dispose();map.current=null;source.current=null}
  },[])
  useEffect(()=>{
    const instance=map.current, points=source.current;if(!instance||!points)return
    points.clear();const features=activities.filter(hasMapCoordinates).map((a,i)=>new Feature({geometry:new Point(fromLonLat([Number(a.longitude),Number(a.latitude)])),id:a.id,name:a.name,number:i+1,stop:true,selected:a.id===active}));points.addFeatures(features)
    if(features.length>1)instance.getView().fit(points.getExtent(),{padding:[55,50,50,50],maxZoom:15,duration:0})
    else if(features.length){instance.getView().setCenter(features[0].getGeometry().getCoordinates());instance.getView().setZoom(14)}
    else if(hasMapCoordinates(center)){instance.getView().setCenter(fromLonLat([Number(center.longitude),Number(center.latitude)]));instance.getView().setZoom(13)}
  },[activities,center])
  useEffect(()=>{source.current?.getFeatures().forEach(feature=>{const selected=feature.get('id')===active;feature.set('selected',selected);if(selected)map.current?.getView().animate({center:feature.getGeometry().getCoordinates(),duration:window.matchMedia('(prefers-reduced-motion: reduce)').matches?0:250})})},[active,activities])
  return <div className={`reference-place-map ${className}`}><div ref={target} className="reference-map-canvas" tabIndex={0} role="region" aria-label="Map of planned places"/>{failed&&<p className="map-tile-warning" role="alert">Map unavailable. The place list remains available.</p>}</div>
}
