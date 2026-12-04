import { afterEach, beforeEach, expect, test } from 'vitest'
import { SpendingRing } from './SpendingRing'
import { mountComponent, stubCanvas } from '../testing/mountComponent'

let page

beforeEach(() => { stubCanvas() })
afterEach(async () => { await page?.unmount() })

const categories = [
  { category: 'Food & Dining', spent: '120.00' },
  { category: 'Transport', spent: '80.00' },
]

test('the chart is described for a reader who cannot see it', async () => {
  page = mountComponent(<SpendingRing categories={categories} total="200.00" />)
  await page.render()

  // A canvas is opaque to a screen reader, so the label carries the total and
  // points at the legend that carries the rest.
  const chart = page.container.querySelector('[role="img"]')

  expect(chart.getAttribute('aria-label')).toContain('$200.00')
  expect(chart.getAttribute('aria-label')).toContain('Breakdown listed alongside')
})

test('a trip with nothing spent says so rather than labelling a zero as a total', async () => {
  page = mountComponent(<SpendingRing categories={[]} total="0.00" />)
  await page.render()

  expect(page.text()).toContain('No expenses yet')
  expect(page.text()).not.toContain('Total')
})
