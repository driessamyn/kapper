import { setTimeout as delay } from 'node:timers/promises'
import { pathToFileURL } from 'node:url'

const libraryName = '/driessamyn/kapper'

export async function refreshIndex({ apiKey, tag, request = fetch, wait = delay }) {
  if (!apiKey) throw new Error('Set CONTEXT7_API_KEY to refresh the index')
  const headers = { Authorization: `Bearer ${apiKey}`, 'Content-Type': 'application/json' }
  const started = Date.now()

  async function call(path, options = {}) {
    const response = await request(`https://context7.com/api/${path}`, { headers, ...options })
    if (!response.ok) throw new Error(`Context7 returned HTTP ${response.status} for ${path}`)
    return response
  }

  await call('v1/refresh', { method: 'POST', body: JSON.stringify({ libraryName }) })
  for (let attempt = 0; attempt < 60; attempt++) {
    const response = await call('v2/libs/search?libraryName=kapper&query=Kotlin%20JDBC%20queries')
    const { results } = await response.json()
    const entry = results.find(({ id }) => id === libraryName)
    if (entry?.state === 'finalized' && Date.parse(entry.lastUpdateDate) >= started &&
        (!tag || entry.versions?.includes(tag))) return entry
    if (attempt < 59) await wait(30_000)
  }
  throw new Error('Context7 did not report a fresh finalized index for the requested release within 30 minutes')
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const entry = await refreshIndex({ apiKey: process.env.CONTEXT7_API_KEY, tag: process.env.RELEASE_TAG })
  console.log(`Refreshed ${entry.id} at ${entry.lastUpdateDate}, ${entry.totalSnippets} snippets and ${entry.totalTokens} tokens.`)
}
