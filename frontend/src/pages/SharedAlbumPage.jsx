import { MemberAvatar } from '../components/MemberAvatar'
import { useEffect, useRef, useState, useSyncExternalStore } from 'react'
import { useParams } from 'react-router-dom'
import { Plus, Images, DotsThree, ArrowLeft, ArrowRight, ArrowClockwise, ArrowUpRight } from '@phosphor-icons/react'
import { apiClient, apiUrl } from '../api/httpClient'
import { Breadcrumb } from '../components/DesignFlow'
import { AlbumDialog } from '../album/AlbumDialog'
import { AlbumUploadDialog } from '../album/AlbumUploadDialog'
import { createAlbumStore, dayLabel, filterPhotos, tripDays } from '../album/albumState'

function AlbumPhoto({ tripId, photo, full = false }) {
  const [failed, setFailed] = useState(false)
  const [revision, setRevision] = useState(0)
  if (failed) return <div className="album-image-error"><Images size={30} /><span>Photo could not be loaded.</span><button type="button" className="album-text-button" onClick={event => { event.stopPropagation(); setFailed(false); setRevision(value => value + 1) }}>Retry image</button></div>
  return <img src={`${apiUrl(`/trips/${tripId}/album/${photo.id}`)}${revision ? `?retry=${revision}` : ''}`} alt={photo.caption || 'Trip photo'} loading={full ? 'eager' : 'lazy'} onError={() => setFailed(true)} />
}

export function SharedAlbumPage() {
  const { tripId } = useParams()
  return <AlbumContent key={tripId} tripId={tripId} />
}

function AlbumContent({ tripId }) {
  const [store] = useState(() => createAlbumStore(apiClient, tripId))
  const { photos, loading, loaded, error } = useSyncExternalStore(store.subscribe, store.getSnapshot)
  const [trip, setTrip] = useState(null)
  const [tripError, setTripError] = useState('')
  const [members, setMembers] = useState([])
  const [membersError, setMembersError] = useState(false)
  const [reload, setReload] = useState(0)
  const [day, setDay] = useState('all')
  const [author, setAuthor] = useState('all')
  const [uploadOpen, setUploadOpen] = useState(false)
  const [previewId, setPreviewId] = useState(null)
  const [deletePhoto, setDeletePhoto] = useState(null)
  const [deleting, setDeleting] = useState(false)
  const deletingRef = useRef(false)
  const [deleteError, setDeleteError] = useState('')
  const [notice, setNotice] = useState('')
  useEffect(() => { void store.load(); return () => store.invalidate() }, [store])
  useEffect(() => {
    let active = true
    apiClient.get(`/trips/${tripId}`).then(result => { if (active) setTrip(result.data) }).catch(err => { if (active) setTripError(err.message || 'Unable to load this trip.') })
    apiClient.get(`/trips/${tripId}/members`).then(result => { if (active) setMembers(result.data || []) }).catch(() => { if (active) setMembersError(true) })
    return () => { active = false }
  }, [tripId, reload])
  const days = tripDays(trip)
  const visible = filterPhotos(photos, day, author)
  const preview = photos.find(photo => photo.id === previewId)
  const previewIndex = visible.findIndex(photo => photo.id === previewId)
  const contributors = [...new Map([...members.map(m => [String(m.userId), m.displayName]), ...photos.filter(p => !members.some(m => m.userId === p.uploadedBy)).map(p => [String(p.uploadedBy), `Contributor ${p.uploadedBy}`])]).entries()]
  const uploader = photo => members.find(member => member.userId === photo.uploadedBy)?.displayName || `Contributor ${photo.uploadedBy}`
  async function confirmDelete() {
    if (deletingRef.current || !deletePhoto?.canDelete) return
    deletingRef.current = true; setDeleting(true); setDeleteError('')
    try {
      await apiClient.delete(`/trips/${tripId}/album/${deletePhoto.id}`)
      store.remove(deletePhoto.id); setDeletePhoto(null); setNotice('Photo deleted.')
    } catch (err) { setDeleteError(err.message || 'Unable to delete this photo.') }
    finally { deletingRef.current = false; setDeleting(false) }
  }
  if (tripError) return <section className="shared-album"><h1>Shared Album</h1><div className="album-state" role="alert"><p>{tripError}</p><button className="album-secondary" onClick={() => { setTripError(''); setMembersError(false); setReload(n => n + 1) }}>Retry</button></div></section>
  if (!trip) return <section className="shared-album" aria-busy="true"><h1>Shared Album</h1><p role="status">Loading trip…</p></section>
  return <section className="shared-album">
    <Breadcrumb trip={trip} label="Shared Album" />
    <div className="album-heading"><div><h1>Shared Album</h1><p>The places. The people. The little moments.</p></div>
      <div className="album-heading-actions"><div className="album-sharing">{!membersError && <div className="album-avatar-stack" aria-hidden="true">{members.slice(0, 5).map(m => <MemberAvatar key={m.userId} tripId={tripId} member={m} />)}</div>}<small>{membersError ? 'Shared with trip members' : `Shared with ${members.length} ${members.length === 1 ? 'traveller' : 'travellers'}`}</small></div>
        <button type="button" className="album-secondary" disabled={!loaded || loading} onClick={() => { setNotice(''); setUploadOpen(true) }}><Plus size={22} />Upload photos</button></div>
    </div>
    <div className="album-toolbar"><div className="album-tabs" role="group" aria-label="Filter by trip day"><button aria-pressed={day === 'all'} onClick={() => setDay('all')}>All photos</button>{days.map(d => <button key={d.date} aria-pressed={day === d.date} onClick={() => setDay(d.date)}>{d.label}</button>)}{photos.some(p => !p.photoDate) && <button aria-pressed={day === 'undated'} onClick={() => setDay('undated')}>No day</button>}{!days.length && <input aria-label="Filter by photo date" type="date" min={trip.startDate} max={trip.endDate} value={day === 'all' || day === 'undated' ? '' : day} onChange={e => setDay(e.target.value || 'all')} />}</div>
      <div className="album-filters"><select aria-label="Filter by uploader" value={author} onChange={e => setAuthor(e.target.value)}><option value="all">Everyone</option>{contributors.map(([id, name]) => <option key={id} value={id}>{name}</option>)}</select><span>{visible.length} {visible.length === 1 ? 'photo' : 'photos'}</span><button className="album-icon-button" aria-label="Refresh album" disabled={loading} onClick={() => store.load()}><ArrowClockwise size={19} /></button></div>
    </div>
    {notice && <p className="album-notice" role="status">{notice}</p>}
    {error && <div className="album-error" role="alert"><p>{error}</p><button className="album-secondary" onClick={() => store.load()}>Retry loading album</button></div>}
    {membersError && <p className="album-notice">Member names could not be loaded. <button className="album-text-button" onClick={() => { setTripError(''); setMembersError(false); setReload(n => n + 1) }}>Retry names</button></p>}
    {loading && <p role="status">{loaded ? 'Refreshing photos…' : 'Loading photos…'}</p>}
    {loaded && !loading && !error && !visible.length && <div className="album-state"><Images size={46} weight="light" /><h2>{photos.length ? 'No photos match these filters' : 'Your shared story starts here'}</h2><p>{photos.length ? 'Choose another day or traveller to see more moments.' : 'Add your first photo and share a little of the trip.'}</p>{photos.length ? <button className="album-secondary" onClick={() => { setDay('all'); setAuthor('all') }}>Show all photos</button> : <button className="album-primary" onClick={() => setUploadOpen(true)}><Plus size={20} />Upload photos</button>}</div>}
    <div className="album-grid" aria-busy={loading}>{visible.map(photo => <article className="album-card" key={photo.id}>
      <div className="album-thumbnail"><AlbumPhoto tripId={tripId} photo={photo} /><button type="button" className="album-open-photo" aria-label={`View ${photo.caption || 'photo'} in full`} onClick={() => setPreviewId(photo.id)}><span aria-hidden="true"><ArrowUpRight size={20} /></span></button></div>
      <div className="album-card-caption"><div><h2>{photo.caption || 'A trip moment'}</h2><p>{uploader(photo)} · {dayLabel(trip, photo.photoDate)}</p></div><details className="album-photo-menu"><summary aria-label={`Actions for ${photo.caption || 'photo'}`}><DotsThree size={24} weight="bold" /></summary><div><button onClick={e => { e.currentTarget.closest('details').open = false; setPreviewId(photo.id) }}>View photo</button>{photo.canDelete && <button className="album-delete-action" onClick={e => { e.currentTarget.closest('details').open = false; setDeleteError(''); setDeletePhoto(photo) }}>Delete photo</button>}</div></details></div>
    </article>)}</div>
    {uploadOpen && <AlbumUploadDialog trip={trip} initialDay={day} onUploaded={photo => { store.add(photo); setDay('all'); setAuthor('all') }} onClose={count => { setUploadOpen(false); if (count) setNotice(`${count} ${count === 1 ? 'photo' : 'photos'} uploaded.`) }} />}
    {preview && <AlbumDialog title={preview.caption || 'A trip moment'} className="album-preview-dialog" onClose={() => setPreviewId(null)}><div className="album-full-image"><AlbumPhoto key={preview.id} tripId={tripId} photo={preview} full /></div><footer><p>{uploader(preview)} · {dayLabel(trip, preview.photoDate)}</p><div><button className="album-icon-button" aria-label="Previous photo" disabled={previewIndex <= 0} onClick={() => setPreviewId(visible[previewIndex - 1].id)}><ArrowLeft size={24} /></button><span>{previewIndex + 1} / {visible.length}</span><button className="album-icon-button" aria-label="Next photo" disabled={previewIndex < 0 || previewIndex >= visible.length - 1} onClick={() => setPreviewId(visible[previewIndex + 1].id)}><ArrowRight size={24} /></button></div></footer></AlbumDialog>}
    {deletePhoto && <AlbumDialog title="Delete photo?" busy={deleting} className="album-delete-dialog" onClose={() => setDeletePhoto(null)}><p>“{deletePhoto.caption || 'This photo'}” will be removed from the shared album for everyone. This cannot be undone.</p>{deleteError && <p role="alert" className="album-error">{deleteError}</p>}<footer><button className="album-secondary" disabled={deleting} onClick={() => setDeletePhoto(null)}>Cancel</button><button className="album-danger" disabled={deleting} onClick={confirmDelete}>{deleting ? 'Deleting…' : 'Delete photo'}</button></footer></AlbumDialog>}
  </section>
}
