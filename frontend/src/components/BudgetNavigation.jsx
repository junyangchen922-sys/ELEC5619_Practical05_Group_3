import { Link } from 'react-router-dom'

export function BudgetNavigation({ tripId, section }) {
  const tabs = [['overview', 'Budget overview'], ['expenses', 'Expenses'], ['balances', 'Balances'], ['settlement', 'Settle up']]
  return <nav className="section-tabs budget-navigation" aria-label="Budget sections">
    {tabs.map(([key, label]) => <Link key={key}
      className={section === key ? 'active' : ''}
      aria-current={section === key ? 'page' : undefined}
      to={key === 'settlement' ? `/trips/${tripId}/expenses/settlement` : `/trips/${tripId}/expenses#${key}`}>
      {label}
    </Link>)}
  </nav>
}
