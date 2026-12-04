import { useEffect, useRef } from 'react'
import { X } from '@phosphor-icons/react'

export function AlbumDialog({ title, className = '', busy = false, onClose, children }) {
  const dialogRef = useRef(null)
  useEffect(() => {
    const previous = document.activeElement
    const dialog = dialogRef.current
    dialog.showModal()
    const overflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => { dialog.close(); document.body.style.overflow = overflow; previous?.focus?.() }
  }, [])
  return <dialog ref={dialogRef} className={`album-dialog ${className}`} aria-label={title}
    onCancel={event => { event.preventDefault(); if (!busy) onClose() }}>
    <header><h2>{title}</h2><button className="album-icon-button" type="button" aria-label="Close dialog" disabled={busy} onClick={onClose}><X size={24} /></button></header>
    {children}
  </dialog>
}
