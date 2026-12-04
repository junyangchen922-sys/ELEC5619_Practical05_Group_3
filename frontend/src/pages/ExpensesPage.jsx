import { BudgetNavigation } from '../components/BudgetNavigation'
import { ExpenseHistory, MemberBalances, MemberIdentity } from '../components/BudgetLedgerViews'
import { BudgetOverview } from '../components/BudgetOverview'
import { Breadcrumb } from '../components/DesignFlow'
import { useCallback, useEffect, useRef, useState } from 'react'
import { subscribeTripRefresh } from '../trips/tripRefresh'
import { Link, useNavigate, useParams, useLocation } from 'react-router-dom'
import {
  getActivities,
  getBalances,
  getExpenses,
  getMembers,
  getTrip,
  recordExpense,
} from '../api/expensesApi'
import {
  EXPENSE_CATEGORIES,
  buildRecordExpensePayload,
  formatCurrency,
  initialExpenseForm,
  memberLabel,
  recordSuccessMessage,
  toggleParticipant,
  validateExpenseForm,
  previewEqualShares,
} from './expenseForm'

export function ExpensesPage() {
  const { tripId } = useParams()
  const navigate = useNavigate()
  const location = useLocation()
  const section = ['overview', 'expenses', 'balances', 'add'].includes(location.hash.slice(1)) ? location.hash.slice(1) : 'expenses'

  const [trip, setTrip] = useState(null)
  const [expenses, setExpenses] = useState([])
  const [balances, setBalances] = useState([])
  const [activities, setActivities] = useState([])
  const [members, setMembers] = useState([])

  const [loading, setLoading] = useState(true)
  const [pageError, setPageError] = useState(null)

  const [form, setForm] = useState(initialExpenseForm)
  const [fieldErrors, setFieldErrors] = useState({})
  const [submitting, setSubmitting] = useState(false)
  const [feedback, setFeedback] = useState(null)
  const [refreshError, setRefreshError] = useState('')
  const [refreshing, setRefreshing] = useState(false)
  const scope = useRef(null)
  const request = useRef(0)
  const mutationPending = useRef(false)


  const handleRequestError = useCallback(
    (error) => {
      if (error.status === 401) {
        navigate('/login', { replace: true })
        return true
      }

      if (error.status === 403) {
        setPageError({
          title: 'Access denied',
          message: 'You do not have access to this trip.',
        })
        return true
      }

      if (error.status === 404) {
        setPageError({
          title: 'Trip not found',
          message: 'This trip does not exist or may have been removed.',
        })
        return true
      }

      return false
    },
    [navigate],
  )

  const loadLedger = useCallback(async (force = false) => {
    const owner = scope.current
    if (!owner?.active || (mutationPending.current && !force)) return false
    const version = ++request.current
    const current = () => owner.active && scope.current === owner && version === request.current
    setRefreshing(true)
    try {
      const [tripResponse, activitiesResponse, memberList, expensesResponse, balancesResponse] = await Promise.all([
        getTrip(tripId), getActivities(tripId), getMembers(tripId), getExpenses(tripId), getBalances(tripId),
      ])
      if (!current()) return false
      setTrip(tripResponse.data)
      setActivities(activitiesResponse.data ?? [])
      setMembers(memberList.data ?? [])
      setExpenses(expensesResponse.data ?? [])
      setBalances(balancesResponse.data ?? [])
      owner.loaded = true
      setPageError(null)
      setRefreshError('')
      setLoading(false)
      return true
    } catch (error) {
      if (current()) throw error
      return false
    } finally {
      if (current()) setRefreshing(false)
    }
  }, [tripId])

  const refreshLedger = useCallback(async () => {
    const owner = scope.current
    try { await loadLedger() }
    catch (error) {
      if (!owner?.active || scope.current !== owner) return
      setLoading(false)
      if (handleRequestError(error)) return
      if (owner.loaded) setRefreshError('The latest expenses and balances could not be loaded. Your entries are unchanged.')
      else setPageError({ title: 'Unable to load expenses', message: error.message || 'Please try again later.' })
      setLoading(false)
    }
  }, [handleRequestError, loadLedger])

  useEffect(() => {
    const owner = { active: true, loaded: false }
    scope.current = owner
    mutationPending.current = false
    setLoading(true)
    setPageError(null)
    setRefreshError('')
    setFeedback(null)
    setSubmitting(false)
    setForm(initialExpenseForm)
    setFieldErrors({})
    const stop = subscribeTripRefresh(refreshLedger, { tripId, immediate: true })
    return () => { owner.active = false; stop() }
  }, [refreshLedger, tripId])

  function handleChange(event) {
    const { name, value } = event.target

    setForm((current) => ({ ...current, [name]: value }))
    setFieldErrors((current) => ({ ...current, [name]: undefined }))
  }

  function handleParticipantToggle(userId) {
    setForm((current) => ({
      ...current,
      participantIds: toggleParticipant(current.participantIds, userId),
    }))
    setFieldErrors((current) => ({ ...current, participantIds: undefined }))
  }

  function selectAllParticipants() {
    setForm((current) => ({
      ...current,
      participantIds: members.map((member) => member.userId),
    }))
    setFieldErrors((current) => ({ ...current, participantIds: undefined }))
  }

  async function handleSubmit(event) {
    event.preventDefault()
    if (mutationPending.current) return
    setFeedback(null)
    const errors = validateExpenseForm(form)
    setFieldErrors(errors)
    if (Object.keys(errors).length > 0) return

    const owner = scope.current
    const current = () => owner?.active && scope.current === owner
    mutationPending.current = true
    ++request.current // A read started before this save must not overwrite it.
    setSubmitting(true)
    setRefreshing(false)
    try {
      let response
      try {
        response = await recordExpense(tripId, buildRecordExpensePayload(form))
      } catch (error) {
        if (!current()) return
        if (error.status === 401) { navigate('/login', { replace: true }); return }
        setFeedback({ tone: 'error', message: error.message || 'The expense could not be recorded.' })
        return
      }
      if (!current()) return
      setFeedback({ tone: response.data?.budgetExceeded ? 'warning' : 'success', message: recordSuccessMessage(response.data) })
      setForm(initialExpenseForm)
      // The POST has succeeded. Retrying the read must never record it again.
      try { await loadLedger(true) }
      catch (error) {
        if (!current()) return
        if (error.status === 401) { navigate('/login', { replace: true }); return }
        setRefreshError('Your expense was saved, but the latest expenses and balances could not be loaded. Retry refresh to update the figures.')
      }
    } finally {
      if (current()) { mutationPending.current = false; setSubmitting(false) }
    }
  }

  if (loading) {
    return (
      <div className={`expenses-page design-expenses view-${section}`}>
        <p className="status-message">Loading expenses...</p>
      </div>
    )
  }

  if (pageError) {
    return (
      <section className="trip-workspace money-page-error">
        <div className="trip-detail-error">
          <span className="trip-detail-error-icon" aria-hidden="true">
            !
          </span>
          <h1>{pageError.title}</h1>
          <p>{pageError.message}</p>
          <Link className="trip-back-button" to="/trips">
            Back to My Trips
          </Link>
        </div>
      </section>
    )
  }

  const activityName = (activityId) =>
    activities.find((activity) => activity.id === activityId)?.name ??
    `Activity #${activityId}`
  const membersAvailable = members.length > 0
  const previewShares = previewEqualShares(form.amount, form.participantIds)

  return (
    <div className={`expenses-page design-expenses view-${section}`}>
      <Breadcrumb trip={trip} label="Budget" /><section className="expenses-header">
        <p className="eyebrow">Expenses</p>
        <h1>{section === 'add' ? 'Add expense' : 'Budget'}</h1><div className="design-header-actions"><Link className={section === 'add' ? 'design-outline-action' : 'primary-button'} to={section === 'add' ? '#expenses' : '#add'}>{section === 'add' ? 'Back to Budget' : '+ Add expense'}</Link></div>
        <p>
          {section === 'add' ? 'Keep the details clear and choose who shares the cost.' : 'Keep the numbers clear for everyone.'}
        </p>
      </section>

      {section !== 'add' && <BudgetNavigation tripId={tripId} section={section} />}
      {section === 'overview' && <BudgetOverview key={`${tripId}-${expenses.length}`} tripId={tripId} members={members} />}
      {feedback && (
        <div
          className={`page-feedback expenses-feedback-${feedback.tone}`}
          role={feedback.tone === 'error' ? 'alert' : 'status'}
        >
          {feedback.message}
        </div>
      )}

      {section !== 'overview' && <div className="money-refresh-row">
        {refreshError && <p role="alert">{refreshError}</p>}
        <button type="button" className="design-outline-action" onClick={refreshLedger} disabled={refreshing || submitting}>
          {refreshing ? 'Refreshing…' : refreshError ? 'Retry refresh' : 'Refresh figures'}
        </button>
      </div>}

      <section className="expenses-grid">
        {section === 'expenses' && <ExpenseHistory tripId={tripId} expenses={expenses} members={members} activityName={activityName} />}
        {section === 'balances' && <MemberBalances tripId={tripId} balances={balances} members={members} expenses={expenses} />}

        <aside className="expenses-panel expense-form-panel" hidden={section !== 'add'}>
          <form className="expense-form" onSubmit={handleSubmit} noValidate>
            <section className="expense-details-card"><h2>Expense details</h2>
            <label>
              Description
              <input
                name="description"
                value={form.description}
                onChange={handleChange}
                maxLength={255}
                placeholder="Group dinner at The Rocks"
                aria-invalid={Boolean(fieldErrors.description)}
              />
              {fieldErrors.description && (
                <span className="field-error">{fieldErrors.description}</span>
              )}
            </label>

            <label>
              Amount (AUD)
              <input
                name="amount"
                inputMode="decimal"
                value={form.amount}
                onChange={handleChange}
                placeholder="120.00"
                aria-invalid={Boolean(fieldErrors.amount)}
              />
              {fieldErrors.amount && (
                <span className="field-error">{fieldErrors.amount}</span>
              )}
            </label>

            <label>
              Category
              <select
                name="category"
                value={form.category}
                onChange={handleChange}
                aria-invalid={Boolean(fieldErrors.category)}
              >
                <option value="">Choose a category</option>
                {EXPENSE_CATEGORIES.map((category) => (
                  <option key={category} value={category}>
                    {category}
                  </option>
                ))}
              </select>
              {fieldErrors.category && (
                <span className="field-error">{fieldErrors.category}</span>
              )}
            </label>

            {!membersAvailable && (
              <p className="expense-pending-note">
                No trip members could be loaded, so the payer and
                participants cannot be chosen.
              </p>
            )}

            <label>
              Paid by
              <select
                name="payerId"
                value={form.payerId}
                onChange={handleChange}
                disabled={!membersAvailable}
                aria-invalid={Boolean(fieldErrors.payerId)}
              >
                <option value="">Choose who paid</option>
                {members.map((member) => (
                  <option key={member.userId} value={member.userId}>
                    {memberLabel(members, member.userId)}
                    {member.isOwner ? ' (owner)' : ''}
                  </option>
                ))}
              </select>
              {fieldErrors.payerId && (
                <span className="field-error">{fieldErrors.payerId}</span>
              )}
            </label>

            <label>
              Linked activity
              <select
                name="activityId"
                value={form.activityId}
                onChange={handleChange}
              >
                <option value="">None</option>
                {activities.map((activity) => (
                  <option key={activity.id} value={activity.id}>
                    {activity.activityDate} · {activity.name}
                  </option>
                ))}
              </select>
              <span className="field-hint">Optional.</span>
            </label>
            </section>
            <fieldset className="participant-fieldset expense-split-card" disabled={!membersAvailable}>
              <legend>
                Split between
                {membersAvailable && (
                  <button
                    type="button"
                    className="participant-select-all"
                    onClick={selectAllParticipants}
                  >
                    Select all
                  </button>
                )}
              </legend>

              <p className="expense-split-mode">Split equally</p>
              <p className="field-hint">Choose the members sharing this expense.</p>
              {members.map((member) => (
                <label className="participant-option" key={member.userId}>
                  <input
                    type="checkbox"
                    checked={form.participantIds.includes(member.userId)}
                    onChange={() => handleParticipantToggle(member.userId)}
                  />
                  <MemberIdentity tripId={tripId} member={member} name={memberLabel(members, member.userId)} />
                  <span className="participant-share">{form.participantIds.includes(member.userId) && previewShares ? formatCurrency(previewShares.get(member.userId)) : '—'}</span>
                </label>
              ))}

              {fieldErrors.participantIds && (
                <span className="field-error">{fieldErrors.participantIds}</span>
              )}
              <div className="expense-split-total"><span>{form.participantIds.length} participants</span><strong>{previewShares ? formatCurrency(form.amount) : '—'}</strong></div>
              <p className="field-hint">Amounts are in AUD. Rounding is included so the shares add up to the total.</p>
            </fieldset>



            <footer className="expense-form-actions"><Link className="design-outline-action" to="#expenses">Cancel</Link><button
              className="primary-button"
              type="submit"
              disabled={submitting || !membersAvailable}
            >
              {submitting ? 'Adding...' : 'Add expense'}
            </button></footer>
          </form>
        </aside>
      </section>
    </div>
  )
}
