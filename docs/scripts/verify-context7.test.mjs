import assert from 'node:assert/strict'
import test from 'node:test'
import { refreshIndex } from './verify-context7.mjs'

test('refreshes the library and waits for a fresh finalized version', async () => {
  const tag = '2.2.0'
  let refreshes = 0
  let polls = 0
  const entry = await refreshIndex({
    tag, apiKey: 'fixture', wait: async () => {},
    request: async (url, options) => {
      if (url.endsWith('/refresh')) {
        refreshes++
        assert.equal(options.headers.Authorization, "Bearer fixture")
        assert.equal(options.method, 'POST')
        assert.deepEqual(JSON.parse(options.body), { libraryName: '/driessamyn/kapper' })
        return { ok: true }
      }
      polls++
      return { ok: true, json: async () => ({ results: [{
        id: '/driessamyn/kapper', state: 'finalized',
        versions: polls === 2 ? [] : [tag],
        lastUpdateDate: new Date(polls === 1 ? 0 : Date.now()).toISOString(),
      }] }) }
    },
  })
  assert.equal(refreshes, 1)
  assert.equal(polls, 3)
  assert.deepEqual(entry.versions, [tag])
})
