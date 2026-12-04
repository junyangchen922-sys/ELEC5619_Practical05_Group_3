import { Bed, Train, ForkKnife, Ticket, ShoppingBag, DotsThree } from '@phosphor-icons/react'
import { useEffect, useRef } from 'react'
import { formatCurrency } from '../pages/expenseForm'
const categoryStyles = [
  { match: /accommodation|stay/i, icon: Bed, color: '#b8c9ad' },
  { match: /transport/i, icon: Train, color: '#d7a384' },
  { match: /food|dining/i, icon: ForkKnife, color: '#e0c899' },
  { match: /activit|ticket/i, icon: Ticket, color: '#90aaa7' },
  { match: /shopping/i, icon: ShoppingBag, color: '#b7adc6' },
]
function categoryStyle(label) { return categoryStyles.find(item => item.match.test(label)) || { icon: DotsThree, color: '#94adb9' } }
export function SpendingRing({ categories, total }) {
  const canvas = useRef(null)
  useEffect(() => {
    const ctx = canvas.current.getContext('2d')
    ctx.clearRect(0, 0, 560, 560)
    ctx.lineWidth = 90
    ctx.strokeStyle = '#ffffff18'
    ctx.beginPath(); ctx.arc(280, 280, 218, 0, Math.PI * 2); ctx.stroke()
    let start = -Math.PI / 2
    const sum = categories.reduce((value, item) => value + Math.max(0, Number(item.spent)), 0)
    if (sum > 0) categories.forEach(item => {
      const angle = Math.max(0, Number(item.spent)) / sum * Math.PI * 2
      if (!angle) return
      ctx.strokeStyle = categoryStyle(item.category).color
      ctx.beginPath(); ctx.arc(280, 280, 218, start + Math.min(.006, angle / 4), start + angle - Math.min(.006, angle / 4)); ctx.stroke()
      start += angle
    })
  }, [categories])
  return <div className="budget-ring"><canvas ref={canvas} width="560" height="560" role="img" aria-label={`Spending by category, total ${formatCurrency(total)}. Breakdown listed alongside.`} /><div><strong>{formatCurrency(total)}</strong><span>{Number(total) === 0 ? 'No expenses yet' : 'Total'}</span></div></div>
}
