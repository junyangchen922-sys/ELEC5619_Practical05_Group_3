import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'

export function DayTabs({ trip, value, onChange }) {
  const track = useRef(null)
  const [edges, setEdges] = useState({ before: false, after: false })
  const first = Date.parse(`${trip?.startDate}T00:00:00Z`)
  const count = Math.round((Date.parse(`${trip?.endDate}T00:00:00Z`) - first) / 86400000) + 1

  useEffect(() => {
    const node = track.current
    if (!node) return
    const update = () => setEdges({
      before: node.scrollLeft > 2,
      after: node.scrollLeft + node.clientWidth < node.scrollWidth - 2,
    })
    const observer = new ResizeObserver(update)
    observer.observe(node)
    node.addEventListener('scroll', update, { passive: true })
    update()
    return () => { observer.disconnect(); node.removeEventListener('scroll', update) }
  }, [trip?.startDate, count])

  useEffect(() => {
    const node = track.current
    const selected = node?.querySelector('[aria-pressed="true"]')
    if (!selected) return
    // Scroll only the date strip, never the page or the itinerary below it.
    const left = selected.offsetLeft
    if (left < node.scrollLeft) node.scrollTo({ left })
    else if (left + selected.offsetWidth > node.scrollLeft + node.clientWidth) {
      node.scrollTo({ left: left + selected.offsetWidth - node.clientWidth })
    }
  }, [value, trip?.startDate, count])

  if (!trip) return null
  if (count > 366) return <label>Day <input type="date" min={trip.startDate} max={trip.endDate} value={value} onChange={e => onChange(e.target.value)} /></label>
  const scroll = direction => track.current?.scrollBy({ left: direction * track.current.clientWidth * 0.75, behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'instant' : 'smooth' })
  const navigate = (event, index) => {
    const keys = { ArrowLeft: index - 1, ArrowRight: index + 1, Home: 0, End: count - 1 }
    if (!(event.key in keys)) return
    event.preventDefault()
    const next = Math.max(0, Math.min(count - 1, keys[event.key]))
    track.current.children[next]?.focus({ preventScroll: true })
    onChange(new Date(first + next * 86400000).toISOString().slice(0, 10))
  }
  return <div className="day-navigation"><p className="day-month">{new Date(`${value || trip.startDate}T12:00:00`).toLocaleDateString('en-AU', { month: 'long' })}<span>{(value || trip.startDate).slice(0,4)}</span></p>
    <button type="button" className="day-scroll" aria-label="Show earlier days" disabled={!edges.before} onClick={() => scroll(-1)}>‹</button>
    <div ref={track} className="design-day-tabs" role="group" aria-label="Choose trip day">{Array.from({ length: Math.max(0, count || 0) }, (_, i) => {
      const date = new Date(first + i * 86400000).toISOString().slice(0, 10)
      return <button type="button" key={date} aria-label={`Day ${i + 1}, ${date}`} aria-pressed={date === value} onKeyDown={event => navigate(event, i)} onClick={() => onChange(date)}><strong>{new Date(`${date}T00:00:00`).getDate().toString().padStart(2, '0')}</strong><span>{new Date(`${date}T00:00:00`).toLocaleDateString('en-AU', { weekday: 'short' })}</span></button>
    })}</div>
    <button type="button" className="day-scroll" aria-label="Show later days" disabled={!edges.after} onClick={() => scroll(1)}>›</button>
  </div>
}

export function Breadcrumb({ trip, label }) {
  return <div className="design-breadcrumb"><Link to="/trips">My trips</Link><span>/</span>{trip && <><Link to={`/trips/${trip.id}`}>{trip.name}</Link><span>/</span></>}<span>{label}</span></div>
}

export function DesignDialog({ title, onClose, children, closeDisabled = false }) {
  const ref = useRef(null)
  useEffect(() => { const dialog=ref.current,previous=document.activeElement,overflow=document.body.style.overflow;dialog.showModal();document.body.style.overflow='hidden';return()=>{dialog.close();document.body.style.overflow=overflow;if(previous?.isConnected)previous.focus()} }, [])
  return <dialog ref={ref} className="design-dialog" onCancel={event => { event.preventDefault(); if (!closeDisabled) onClose() }} aria-label={title}><header><h2>{title}</h2><button type="button" onClick={onClose} disabled={closeDisabled} aria-label="Close dialog">×</button></header>{children}</dialog>
}
