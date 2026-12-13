#!/usr/bin/env node
// Validate the generated llms.txt suite against the llmstxt.org layout and Kapper's own rules.
//
// Checks:
//   llms.txt        - H1 title, blockquote summary, at least one H2 section, well-formed
//                     "- [title](url): description" links, and every /llms/ link resolves to
//                     a generated file.
//   llms-full.txt   - H1 title, contains every required public API symbol, and stays within the
//                     size budget (roughly 4 characters per token, target < 100k tokens).
//
// Run after `npm run generate:llms`. CI runs this on every docs build.

import { existsSync, readFileSync } from 'node:fs'
import { join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const ROOT = resolve(fileURLToPath(new URL('../..', import.meta.url)))
const PUBLIC_DIR = join(ROOT, 'docs/public')
const VARIANTS_DIR = join(PUBLIC_DIR, 'llms')

// A floor, not a ceiling: every public API symbol an agent must find in llms-full.txt.
// Extend this list when new public API lands.
const REQUIRED_FUNCTIONS = [
  'queryScalar',
  'executeGeneratedKeys',
  'withQuerySequence',
  'queryRows',
  'query',
  'querySingle',
  'querySingleValue',
  'execute',
  'executeAll',
  'executeReturning',
  'withTransaction',
  'queryAsFlow',
  'withConnection',
]
const REQUIRED_TYPES = [
  'InMemoryDatabase',
  'ConverterRegistry',
  'Kapper',
  'Mapper',
  'MapperRegistry',
  'Field',
  'DbFlavour',
  'Args',
  'ArgMapper',
  'KapperMappingException',
  'KapperParseException',
  'KapperQueryException',
  'KapperResultException',
  'KapperUnsupportedOperationException',
]

// Roughly 4 characters per token; the budget for llms-full.txt is 100k tokens.
const MAX_CHARACTERS = 400_000

const failures = []
const fail = (message) => failures.push(message)

function validateIndex() {
  const path = join(PUBLIC_DIR, 'llms.txt')
  if (!existsSync(path)) {
    fail('docs/public/llms.txt is missing. Run `npm run generate:llms`.')
    return
  }
  const lines = readFileSync(path, 'utf8').split('\n')

  if (!lines[0].startsWith('# ')) fail('llms.txt must start with an H1 title.')
  if (!lines.slice(1, 4).some((line) => line.startsWith('> '))) {
    fail('llms.txt must have a blockquote summary right after the H1.')
  }
  if (!lines.some((line) => line.startsWith('## '))) fail('llms.txt must have at least one H2 section.')

  const link = /^- \[([^\]]+)\]\(([^)]+)\)(: (.*))?$/
  for (const line of lines) {
    if (!line.startsWith('- [')) continue
    const match = line.match(link)
    if (!match) {
      fail(`llms.txt link is malformed: ${line}`)
      continue
    }
    const [, title, url, , description] = match
    if (!description) fail(`llms.txt link '${title}' has no description.`)
    if (!/^https?:\/\//.test(url)) fail(`llms.txt link '${title}' is not an absolute URL: ${url}`)
    const variant = url.match(/^https?:\/\/[^/]+\/kapper\/llms\/(.+)$/)
    if (variant && !existsSync(join(VARIANTS_DIR, variant[1]))) {
      fail(`llms.txt links to '${url}' but docs/public/llms/${variant[1]} does not exist.`)
    }
  }
}

function validateFull() {
  const path = join(PUBLIC_DIR, 'llms-full.txt')
  if (!existsSync(path)) {
    fail('docs/public/llms-full.txt is missing. Run `npm run generate:llms`.')
    return
  }
  const text = readFileSync(path, 'utf8')
  if (!text.startsWith('# ')) fail('llms-full.txt must start with an H1 title.')
  const api = text.split(/^## API Reference — /m).slice(1).join('')
  const signatures = [...api.matchAll(/^```kotlin\r?\n([\s\S]*?)\r?\n```[ \t]*$/gm)]
    .map(([, signature]) => signature.replace(/^\s*@[^\n]+\r?\n/gm, '').replace(/\s+/g, ' ').trim())
  for (const [symbols, declaration] of [
    [REQUIRED_FUNCTIONS, name => new RegExp(`^(?:[a-z]+\\s+)*fun\\s+[^({=]*\\b${name}\\s*\\(`)],
    [REQUIRED_TYPES, name => new RegExp(`\\b(?:class|enum|interface|typealias)\\s+${name}\\b`)],
  ]) {
    for (const symbol of symbols) {
      const pattern = declaration(symbol)
      if (!signatures.some(signature => pattern.test(signature))) {
        fail(`llms-full.txt is missing an API signature for '${symbol}'.`)
      }
    }
  }
  if (text.includes('%kapper_version%')) fail('llms-full.txt contains an unresolved version placeholder.')
  if (text.length > MAX_CHARACTERS) {
    fail(
      `llms-full.txt is ${text.length} characters (over the ${MAX_CHARACTERS}-character, ` +
        `~100k-token budget). Trim it or split the API reference out.`,
    )
  } else {
    console.log(`llms-full.txt is ${text.length} characters (~${Math.round(text.length / 4000)}k tokens).`)
  }
}

validateIndex()
validateFull()

if (failures.length > 0) {
  for (const failure of failures) console.error(`FAIL: ${failure}`)
  process.exit(1)
}
console.log('llms.txt suite is valid.')
