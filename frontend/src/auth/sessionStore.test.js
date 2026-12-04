import test from 'node:test'
import assert from 'node:assert/strict'
import { createSessionStore, safeRedirect } from './sessionStore.js'

test('redirect preserves internal paths but rejects external and authentication loops', () => {
  assert.equal(safeRedirect('/invitations/token?from=email#join'), '/invitations/token?from=email#join')
  for (const value of ['https://example.com', '//example.com', '/\\example.com', '/login', '/register?x=1', '/\n/example.com', null]) {
    assert.equal(safeRedirect(value), '/trips')
  }
})
test('session restoration uses server identity', async () => {
  const user = { id: 7, displayName: 'Test' }
  const store = createSessionStore({ get: async () => ({ data: user }) })
  await store.refresh()
  assert.equal(store.getSnapshot().status, 'authenticated')
  assert.deepEqual(store.getSnapshot().user, user)
})
test('401 expires session while network failure offers retry', async () => {
  for (const [status, expected] of [[401, 'anonymous'], [0, 'error'], [500, 'error']]) {
    const store = createSessionStore({ get: async () => { throw { status, message: 'Failure' } } })
    await store.refresh()
    assert.equal(store.getSnapshot().status, expected)
  }
})
test('old session lookup cannot overwrite a newer login or logout', async () => {
  let resolve
  const store = createSessionStore({ get: () => new Promise((done) => { resolve = done }) })
  const pending = store.refresh()
  store.accept({ id: 2 })
  resolve({ data: { id: 1 } })
  await pending
  assert.equal(store.getSnapshot().user.id, 2)
  const next = store.refresh()
  store.accept(null)
  resolve({ data: { id: 1 } })
  await next
  assert.equal(store.getSnapshot().status, 'anonymous')
})
test('logout clears user only on success or an already expired session', async () => {
  for (const status of [204, 401, 500]) {
    const store = createSessionStore({ post: async () => { if (status !== 204) throw { status } } })
    store.accept({ id: 1 })
    if (status === 500) {
      await assert.rejects(store.logout())
      assert.equal(store.getSnapshot().status, 'authenticated')
    } else {
      await store.logout()
      assert.equal(store.getSnapshot().status, 'anonymous')
    }
  }
})
