import { afterEach, expect, test } from 'vitest'
import { BudgetNavigation } from './BudgetNavigation'
import { mountComponent } from '../testing/mountComponent'

let page

afterEach(async () => { await page?.unmount() })

function linkLabelled(label) {
  return [...page.container.querySelectorAll('a')].find(
    (link) => link.textContent.trim() === label,
  )
}

test('Settle Up reaches the settlement page, which has no other way in', async () => {
  page = mountComponent(<BudgetNavigation tripId="7" section="overview" />)
  await page.render()

  // The settlement page's only entry point. It was lost once already, when
  // the workspace was rebuilt around Budget, so it is asserted by where it
  // goes rather than by its position among the tabs.
  expect(linkLabelled('Settle up').getAttribute('href')).toBe(
    '/trips/7/expenses/settlement',
  )
})

test('the other sections stay on the expenses page as anchors', async () => {
  page = mountComponent(<BudgetNavigation tripId="7" section="overview" />)
  await page.render()

  // Overview, Expenses and Balances are sections of one page, not routes:
  // a path instead of an anchor here would navigate away and lose the tab.
  for (const [label, hash] of [['Budget overview', 'overview'], ['Expenses', 'expenses'], ['Balances', 'balances']]) {
    expect(linkLabelled(label).getAttribute('href')).toBe(`/trips/7/expenses#${hash}`)
  }
})

test('the section being viewed is the one marked current', async () => {
  page = mountComponent(<BudgetNavigation tripId="7" section="settlement" />)
  await page.render()

  const current = page.container.querySelectorAll('[aria-current="page"]')

  expect(current.length).toBe(1)
  expect(current[0].textContent.trim()).toBe('Settle up')
})

test.each([
  ['overview', 'Budget overview'], ['expenses', 'Expenses'], ['balances', 'Balances'], ['settlement', 'Settle up'],
])('all budget sections remain reachable from %s', async (section, currentLabel) => {
  page = mountComponent(<BudgetNavigation tripId="7" section={section} />)
  await page.render()
  for (const [label, destination] of [
    ['Budget overview', '/trips/7/expenses#overview'],
    ['Expenses', '/trips/7/expenses#expenses'],
    ['Balances', '/trips/7/expenses#balances'],
    ['Settle up', '/trips/7/expenses/settlement'],
  ]) {
    expect(linkLabelled(label).getAttribute('href')).toBe(destination)
  }
  const current = page.container.querySelectorAll('[aria-current="page"]')
  expect(current).toHaveLength(1)
  expect(current[0].textContent.trim()).toBe(currentLabel)
})
