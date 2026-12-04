import { travellerLabel } from '../trips/memberCount'
import { subscribeTripRefresh } from '../trips/tripRefresh'
import { Bed, Train, ForkKnife, Ticket, ShoppingBag, DotsThree, ArrowRight } from '@phosphor-icons/react'
import { useEffect, useRef, useState } from 'react'
import { apiClient } from '../api/httpClient'
import { useSession } from '../auth/useSession'
import { formatCurrency } from '../pages/expenseForm'
import { personalBudgetError } from '../pages/budgetAllocations'
import { MemberIdentity } from './BudgetLedgerViews'

const categoryStyles = [
  { match: /accommodation|stay/i, icon: Bed },
  { match: /transport/i, icon: Train },
  { match: /food|dining/i, icon: ForkKnife },
  { match: /activit|ticket/i, icon: Ticket },
  { match: /shopping/i, icon: ShoppingBag },
]
const categoryStyle = label => categoryStyles.find(item => item.match.test(label)) || { icon: DotsThree }
const money = value => value == null ? 'Not set' : formatCurrency(value)

function memberBudgetStatus(member) {
  if (member.personalBudget == null) return 'No personal budget set'
  return member.exceeded ? 'Over budget' : 'Within budget'
}

/**
 * Your own personal budget, editable in place. It is the one figure on this
 * page you can change, because it is the one that is yours: it says what you
 * meant to spend, and nothing is calculated from it except the two lines
 * beside it. Saving returns the whole summary, so the lines around it cannot
 * be left answering the previous number.
 */
function PersonalBudgetField({ tripId, value, onSaved }) {
  const [editing, setEditing] = useState(false)
  const [draft, setDraft] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  function open() { setDraft(value == null ? '' : String(value)); setError(''); setEditing(true) }

  async function save(event) {
    event.preventDefault()
    const invalid = personalBudgetError(draft)
    if (invalid) { setError(invalid); return }
    setBusy(true)
    setError('')
    try {
      const response = await apiClient.put(`/trips/${tripId}/budget/personal`, { personalBudget: Number(draft) })
      onSaved(response.data)
      setEditing(false)
    } catch (err) {
      setError(err.message || 'Unable to save your budget. Please try again.')
    } finally {
      setBusy(false)
    }
  }

  if (!editing) {
    return <dd className="personal-budget-value">{money(value)}<button type="button" className="personal-budget-edit" onClick={open}>Edit</button></dd>
  }

  return <dd className="personal-budget-value">
    <form className="personal-budget-form" onSubmit={save}>
      <label htmlFor="personal-budget-input">Your personal budget · AUD</label>
      <input id="personal-budget-input" name="personalBudget" type="number" min="0" step="0.01" value={draft} disabled={busy} autoFocus
        onChange={event => setDraft(event.target.value)} aria-invalid={Boolean(error)} aria-describedby={error ? 'personal-budget-error' : undefined} />
      <div className="personal-budget-actions">
        <button type="button" className="design-outline-action" disabled={busy} onClick={() => setEditing(false)}>Cancel</button>
        <button type="submit" className="design-outline-action" disabled={busy}>{busy ? 'Saving…' : 'Save'}</button>
      </div>
      {error && <p id="personal-budget-error" role="alert" className="personal-budget-error">{error}</p>}
      <p className="personal-budget-note">Only changes what is left of your own budget. Your expense share and what you owe stay as they are.</p>
    </form>
  </dd>
}

export function BudgetOverview({ tripId, members = [] }) {
  const session = useSession()
  const [data, setData] = useState(null)
  const [balances, setBalances] = useState([])
  const [error, setError] = useState('')
  const [refreshing, setRefreshing] = useState(false)
  const refreshRef = useRef(null)
  const applyRef = useRef(null)
  useEffect(() => {
    let active = true
    let version = 0
    setData(null)
    setError('')
    const refresh = async () => {
      const request = ++version
      setRefreshing(true)
      try {
        const [response, balanceResponse] = await Promise.all([
          apiClient.get(`/trips/${tripId}/budget`), apiClient.get(`/trips/${tripId}/balances`),
        ])
        if (!active || version !== request) return
        setData(response.data)
        setBalances(balanceResponse.data || [])
        setError('')
      } catch (err) {
        if (active && version === request) setError(err.message || 'Unable to load budget.')
      } finally {
        if (active && version === request) setRefreshing(false)
      }
    }
    refreshRef.current = refresh
    // A write answers with the whole summary, which is newer than anything a
    // read already in flight can return. Counting it as a request of its own
    // is what makes those earlier replies stale, so a reply that arrives
    // after the save cannot paint the previous figures back.
    applyRef.current = summary => { version++; setData(summary); setError('') }
    const stop = subscribeTripRefresh(refresh, { tripId, immediate: true })
    return () => { active = false; refreshRef.current = null; applyRef.current = null; stop() }
  }, [tripId])
  const retryButton = <button type="button" className="design-outline-action" disabled={refreshing} onClick={() => refreshRef.current?.()}>{refreshing ? 'Refreshing…' : 'Retry'}</button>
  if (error && !data) return <div role="alert">{error}{retryButton}</div>
  if (!data) return <p role="status">Loading budget…</p>
  const mine = data.members.find(member => member.userId === session.user?.id)
  const outstanding = balances.find(member => member.userId === session.user?.id)?.outstandingBalance
  const used = data.groupBudget > 0 ? Math.max(0, Math.min(100, Number(data.totalSpent) / Number(data.groupBudget) * 100)) : 0
  const groupOver = data.remainingBudget != null && Number(data.remainingBudget) < 0

  return <div className="reference-budget">
    {error && <div className="money-refresh-row" role="alert"><p>The latest budget could not be loaded. The figures below are from the last successful refresh.</p>{retryButton}</div>}
    <section className="budget-spread">
      <div>
        <span className="eyebrow">GROUP BUDGET</span>
        <h2><small>AUD</small>{money(data.groupBudget)}</h2>
        <p>For {travellerLabel(data.members.length)} · the whole journey</p>
        {data.groupBudget != null && <div className="budget-track" role="progressbar" aria-label="Group budget used" aria-valuemin={0} aria-valuemax={100} aria-valuenow={used}><span style={{ width: `${used}%` }} /></div>}
        <div className="budget-track-label">
          <span>{money(data.totalSpent)} spent</span>
          <strong className={groupOver ? 'budget-over' : undefined}>{data.remainingBudget == null ? 'No group budget set' : groupOver ? `Over budget by ${money(Math.abs(Number(data.remainingBudget)))}` : `${money(data.remainingBudget)} remaining`}</strong>
        </div>
      </div>
      <aside className="personal-budget">
        <span className="eyebrow">PERSONAL BUDGET</span><h3>Your budget</h3>
        {mine ? <><dl>
          <div><dt>Your personal budget</dt><PersonalBudgetField tripId={tripId} value={mine.personalBudget} onSaved={summary => applyRef.current?.(summary)} /></div>
          <div><dt>Your expense share</dt><dd>{money(mine.share)}</dd></div>
          <div><dt>{mine.exceeded ? 'Over budget by' : 'Still in your budget'}</dt><dd className={mine.exceeded ? 'budget-over' : undefined}>{mine.exceeded ? money(Math.abs(Number(mine.remaining))) : money(mine.remaining)}</dd></div>
        </dl><p>{memberBudgetStatus(mine)}. Your personal limit is separate from the group budget.</p></> : <p>Your personal summary is unavailable.</p>}
      </aside>
    </section>
    <section className="member-budgets" aria-labelledby="member-budgets-title">
      <h2 id="member-budgets-title">Everyone’s budget</h2>
      <p>Each member’s personal limit and expense share. All amounts in AUD.</p>
      <div className="design-table-scroll"><table className="design-table">
        <thead><tr><th>Member</th><th>Personal budget</th><th>Expense share</th><th>Remaining / over budget</th><th>Status</th></tr></thead>
        <tbody>{data.members.map(member => <tr key={member.userId}>
          <td><MemberIdentity tripId={tripId} member={members.find(item => item.userId === member.userId) || member} name={member.displayName || `Member #${member.userId}`} /></td>
          <td>{money(member.personalBudget)}</td><td>{money(member.share)}</td>
          <td className={member.exceeded ? 'budget-over' : undefined}>{member.personalBudget == null ? 'Not set' : member.exceeded ? `Over by ${money(Math.abs(Number(member.remaining)))}` : `${money(member.remaining)} remaining`}</td>
          <td><span className={member.exceeded ? 'budget-status budget-over' : 'budget-status'}>{memberBudgetStatus(member)}</span></td>
        </tr>)}</tbody>
      </table></div>
    </section>
    <section className="category-ledger">
      <h2>Spending by category</h2>
      {[...data.categories].sort((a, b) => categoryStyles.findIndex(x => x.match.test(a.category)) - categoryStyles.findIndex(x => x.match.test(b.category))).map(category => {
        const { icon: Icon } = categoryStyle(category.category)
        const progress = category.allocatedAmount > 0 ? Math.min(100, Number(category.spent) / Number(category.allocatedAmount) * 100) : 0
        return <div key={category.category}>
          <Icon size={22} /><div><h3>{category.category.replaceAll('_', ' ')}{category.overAllocation && <small> · Over allocation</small>}</h3><div className="budget-track"><span style={{ width: `${progress}%` }} /></div></div>
          <div className="category-amount"><strong>{money(category.spent)}</strong><small>{category.allocatedAmount == null ? 'No category allocation' : `of ${money(category.allocatedAmount)} planned`}</small></div>
        </div>
      })}
    </section>
    <a className="ledger-next" href="#balances"><span>Group balances</span><strong>{outstanding == null ? 'Outstanding balance unavailable' : Number(outstanding) === 0 ? 'Settled' : `${Number(outstanding) > 0 ? 'Owed to you' : 'You owe'} ${money(Math.abs(Number(outstanding)))}`} <ArrowRight size={18} /></strong></a>
  </div>
}
