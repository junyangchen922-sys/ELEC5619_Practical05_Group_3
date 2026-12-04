import { describeSettledPortion } from '../pages/settlementFormat'
import { Fragment, useState } from 'react'
import { MemberAvatar } from './MemberAvatar'
import { Bed, Train, ForkKnife, Ticket, ShoppingBag, MagnifyingGlass, ArrowLeft, ArrowRight } from '@phosphor-icons/react'
import { EXPENSE_CATEGORIES, describeBalance, formatCurrency, memberLabel } from '../pages/expenseForm'

const categories = {
  Accommodation: [Bed, '#b8c9ad'], Transport: [Train, '#d7a384'],
  'Food & Dining': [ForkKnife, '#e0c899'], Activities: [Ticket, '#90aaa7'], Shopping: [ShoppingBag, '#b7adc6'],
}
export function MemberIdentity({ name, tripId, member }) {
  return <span className="ledger-member"><MemberAvatar tripId={tripId} member={member} name={name} className="ledger-avatar" /><span>{name}</span></span>
}
export function ExpenseHistory({ expenses, members, activityName, tripId }) {
  const [query, setQuery] = useState('')
  const [category, setCategory] = useState('')
  const [payer, setPayer] = useState('')
  const [page, setPage] = useState(1)
  const filtered = expenses.filter(item => (item.description || '').toLowerCase().includes(query.toLowerCase()) && (!category || item.category === category) && (!payer || String(item.payerId) === payer)).sort((a, b) => new Date(b.createdAt) - new Date(a.createdAt))
  const pages = Math.max(1, Math.ceil(filtered.length / 5))
  const current = Math.min(page, pages)
  const shown = filtered.slice((current - 1) * 5, current * 5)
  const dateLabel = value => value ? new Date(value).toLocaleDateString('en-AU', { day: 'numeric', month: 'short', year: 'numeric' }) : 'Date unavailable'
  return <section className="ledger-history" aria-label="Expense history">
    <div className="ledger-filter-row"><label className="ledger-search"><MagnifyingGlass size={20} /><input aria-label="Search expenses" placeholder="Search expenses" value={query} onChange={e => { setQuery(e.target.value); setPage(1) }} /></label><select aria-label="Filter category" value={category} onChange={e => { setCategory(e.target.value); setPage(1) }}><option value="">All categories</option>{EXPENSE_CATEGORIES.map(item => <option key={item}>{item}</option>)}</select><select aria-label="Filter payer" value={payer} onChange={e => { setPayer(e.target.value); setPage(1) }}><option value="">Everyone</option>{[...new Set(expenses.map(item => item.payerId))].map(id => <option key={id} value={id}>{memberLabel(members, id)}</option>)}</select><span>{filtered.length} expenses · {formatCurrency(filtered.reduce((sum, item) => sum + Number(item.amount), 0))}</span></div>
    <div className="ledger-table-card"><div className="design-table-scroll"><table className="design-table"><thead><tr><th>Expense</th><th>Category</th><th>Paid by</th><th>Split</th><th>Amount</th></tr></thead><tbody>{shown.map((item, index) => {
      const [Icon, color] = categories[item.category] || [Ticket, '#94adb9']
      const date = dateLabel(item.createdAt)
      return <Fragment key={item.id}>{(index === 0 || date !== dateLabel(shown[index - 1].createdAt)) && <tr className="ledger-date"><th colSpan="5" scope="rowgroup">{date}</th></tr>}<tr><td><strong>{item.description}</strong>{item.activityId != null && <small>{activityName(item.activityId)}</small>}</td><td><span className="ledger-category"><i style={{ backgroundColor: color }} /><Icon size={24} />{item.category}</span></td><td><MemberIdentity tripId={tripId} member={members.find(member => member.userId === item.payerId)} name={memberLabel(members, item.payerId)} /></td><td><details><summary>{item.shares.length} people · Equal</summary>{item.shares.map(share => <p key={share.userId}>{memberLabel(members, share.userId)}: {formatCurrency(share.shareAmount)}</p>)}</details></td><td className="ledger-amount">{formatCurrency(item.amount)}</td></tr></Fragment>
    })}</tbody></table></div>{!filtered.length && <p className="ledger-empty">{expenses.length ? 'No expenses match these filters.' : 'No expenses yet. Add the first shared expense.'}</p>}<footer className="ledger-pagination"><span>{filtered.length ? `Showing ${(current - 1) * 5 + 1}–${Math.min(current * 5, filtered.length)} of ${filtered.length}` : '0 expenses'}</span><div><button type="button" aria-label="Previous page" disabled={current === 1} onClick={() => setPage(current - 1)}><ArrowLeft size={18} /></button><span>{current} / {pages}</span><button type="button" aria-label="Next page" disabled={current === pages} onClick={() => setPage(current + 1)}><ArrowRight size={18} /></button></div></footer></div>
  </section>
}
export function MemberBalances({ balances, members, expenses, tripId }) {
  const totalPaid = balances.reduce((sum, item) => sum + Number(item.totalPaid), 0)
  const totalShare = balances.reduce((sum, item) => sum + Number(item.totalShare), 0)
  return <section className="ledger-balances"><header><h2>Group balances</h2><span>All amounts in AUD</span></header><div className="ledger-balance-columns"><section className="ledger-table-card"><h2>Everyone’s share</h2><p>{expenses.length} shared expenses · {formatCurrency(totalPaid)} total</p><div className="design-table-scroll"><table className="design-table"><thead><tr><th>Member</th><th>Paid</th><th>Share</th><th>Ledger balance</th><th>Outstanding</th></tr></thead><tbody>{balances.map(item => { const status = describeBalance(item.outstandingBalance); return <tr key={item.userId}><td><MemberIdentity tripId={tripId} member={members.find(member => member.userId === item.userId)} name={memberLabel(members, item.userId)} /></td><td>{formatCurrency(item.totalPaid)}</td><td>{formatCurrency(item.totalShare)}</td><td>{formatCurrency(item.netBalance)}{describeSettledPortion(item) && <small>{describeSettledPortion(item)}</small>}</td><td className={`balance-${status.tone}`}>{status.label}</td></tr> })}</tbody></table></div>{!balances.length && <p>No balances yet.</p>}<footer className="ledger-balance-totals"><span>Total paid <strong>{formatCurrency(totalPaid)}</strong></span><span>Total shares <strong>{formatCurrency(totalShare)}</strong></span></footer></section><aside className="ledger-table-card ledger-balance-guide"><h2>Balance summary</h2><p>Recorded expenses adjusted for confirmed settlements.</p><dl><dt>Members owed money</dt><dd>{balances.filter(item => Number(item.outstandingBalance) > 0).length}</dd><dt>Members who owe</dt><dd>{balances.filter(item => Number(item.outstandingBalance) < 0).length}</dd><dt>Settled balances</dt><dd>{balances.filter(item => Number(item.outstandingBalance) === 0).length}</dd></dl><p>“Is owed” and “Owes” show what remains after confirmed repayments.</p><small>Paid and Share retain the original expense ledger; Outstanding includes confirmed repayments.</small></aside></div></section>
}
