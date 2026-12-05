#!/usr/bin/env node
// Generate the llms.txt suite for the Kapper documentation site.
//
// Reads:
//   docs/api/<module>/**/index.md   - Dokka-generated API pages (./gradlew generateApiDocs)
//   docs/guide/*.md                 - guide pages
//   docs/_generated/snippets/*.md  - compiled snippets (npm run generate:snippets)
//   docs/changelog.md               - the static changelog
//
// Writes:
//   docs/public/llms.txt            - the index, in the llmstxt.org layout
//   docs/public/llms-full.txt       - the complete documentation and API in one file
//   docs/public/llms/<page>.md      - a markdown variant of each page, for agents
//
// Run it after `./gradlew generateApiDocs` and `npm run generate:snippets`.
// The drift gate in CI runs this, then `git diff --exit-code`.

import { existsSync, readFileSync, readdirSync, rmSync, writeFileSync, mkdirSync } from 'node:fs'
import { dirname, join, relative, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const ROOT = resolve(fileURLToPath(new URL('../..', import.meta.url)))
const SITE = 'https://driessamyn.github.io/kapper'
const API_DIR = join(ROOT, 'docs/api')
const GUIDE_DIR = join(ROOT, 'docs/guide')
const SNIPPETS_DIR = join(ROOT, 'docs/_generated/snippets')
const PUBLIC_DIR = join(ROOT, 'docs/public')
const VARIANTS_DIR = join(PUBLIC_DIR, 'llms')

if (!existsSync(API_DIR)) {
  console.error('docs/api is missing. Run `./gradlew generateApiDocs` first.')
  process.exit(1)
}
if (!existsSync(SNIPPETS_DIR)) {
  console.error('docs/_generated/snippets is missing. Run `npm run generate:snippets` first.')
  process.exit(1)
}

/** The pages the index links to, with curated one-line descriptions. */
const PAGES = [
  { file: 'guide/index.md', title: 'Introduction', description: 'What Kapper is and the philosophy behind it.' },
  { file: 'guide/installation.md', title: 'Installation', description: 'Gradle and Maven coordinates for every module.' },
  { file: 'guide/quick-start.md', title: 'Quick Start', description: 'From a DataSource to your first mapped query.' },
  { file: 'guide/philosophy.md', title: 'Philosophy', description: 'SQL first, minimal abstraction, transparency, performance, Kotlin-first.' },
  { file: 'guide/framework-comparisons.md', title: 'Framework Comparisons', description: 'Compare Kapper with other JVM database libraries.' },
  { file: 'guide/basic-usage.md', title: 'Basic Usage', description: 'Queries, statements and named parameters.' },
  { file: 'guide/queries.md', title: 'Queries', description: 'query, querySingle, custom mappers and error handling.' },
  { file: 'guide/mapping.md', title: 'Mapping', description: 'Auto-mapping to data classes and records, arrays and custom types.' },
  { file: 'guide/transactions.md', title: 'Transactions', description: 'withTransaction on Connection and DataSource.' },
  { file: 'guide/snippets.md', title: 'Snippets', description: 'One blessed, compiled example per common task.' },
  { file: 'guide/coroutines.md', title: 'Coroutines', description: 'Suspending calls, Flow streaming and the threading contract.' },
  { file: 'guide/performance-tuning.md', title: 'Performance Tuning', description: 'Fetch sizes, mappers and benchmark guidance.' },
  { file: 'guide/database-support.md', title: 'Database Support', description: 'The tiered support matrix and connection setup.' },
  { file: 'changelog.md', title: 'Changelog', description: 'Notable changes per release.' },
]

// The generated module index lists the modules included by generateApiDocs.
const MODULES = Array.from(
  readFileSync(join(API_DIR, 'index.md'), 'utf8').matchAll(/^- \[\*\*(.+?)\*\*\]\(\.\/(.+?)\/\) - (.+)$/gm),
  ([, name, dir, description]) => ({ name, dir, description }),
)
if (MODULES.length === 0) throw new Error('No modules found in the generated API index')

function stripFrontmatter(md) {
  return md.replace(/^---\n[\s\S]*?\n---\n/, '')
}

function decodeEntities(text) {
  return text
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&amp;/g, '&')
}

function stripTags(html) {
  // Only strip strings that look like tags, so Kotlin generics (`<T>`) survive.
  return decodeEntities(html.replace(/<\/?[a-zA-Z][^>]*>/g, ''))
}

/** Convert a Dokka mkdocs page to plain markdown: signature blocks become kotlin fences. */
function cleanApiPage(md, title, path) {
  let text = stripFrontmatter(md)
  // Pull the signature blocks out first: their content contains `<T>`, which looks like a tag
  // to the chrome-stripping pass below.
  const signatures = []
  text = text.replace(
    /<div class="highlight"><pre><code class="md-code__content"><span markdown>([\s\S]*?)<\/span><\/code><\/pre><\/div>/g,
    (_, code) => {
      signatures.push('```kotlin\n' + stripTags(code).trim() + '\n```')
      return `\u0000${signatures.length - 1}\u0000`
    },
  )
  // Breadcrumbs ("a • b • c"), search markers and containers are site chrome.
  text = text.replace(/<div markdown>/g, '').replace(/<\/div>/g, '')
  text = text.replace(/^[^\n]*\u2022[^\n]*$/gm, '')
  text = text.replace(/\{ data-search-exclude \}/g, '')
  text = text.replace(/<[^>]*>/g, '')
  // Heading links to other pages do not resolve in a flat text file.
  text = text.replace(/^### \[`(.*)`\]\([^)]*\)$/gm, '### $1')
  // Resolve member links relative to their original Dokka page before flattening it.
  const base = new URL(relative(join(ROOT, 'docs'), path), SITE + '/')
  text = text.replace(/\]\((?![a-z]+:|#)([^)]+)\)/gi, (_, href) => '](' + new URL(href, base).href + ')')
  // "Package-level declarations" says nothing; the package name does.
  text = text.replace(/^# Package-level declarations$/m, `# ${title}`)
  text = text.replace(/\n{3,}/g, '\n\n').trim()
  text = text.replace(/\u0000(\d+)\u0000/g, (_, i) => signatures[Number(i)] + '\n')
  return text
}

/** Every Dokka index page for a module: package indexes and class pages. */
function apiPages(module) {
  const pages = []
  const walk = (dir) => {
    for (const entry of readdirSync(dir, { withFileTypes: true })) {
      const path = join(dir, entry.name)
      if (entry.isDirectory()) walk(path)
      // Per-member pages duplicate what their owner's index page already shows.
      else if (entry.name === 'index.md' && join(dir) !== join(API_DIR, module)) pages.push(path)
    }
  }
  walk(join(API_DIR, module))
  return pages.sort()
}

/** The package a Dokka page belongs to, from its path: <package>/[-class]/index.md. */
function packageName(module, path) {
  return relative(join(API_DIR, module), path).split('/')[0]
}

function readPage(file) {
  const path = join(ROOT, 'docs', file)
  if (!existsSync(path)) throw new Error(`page '${file}' listed in the llms index does not exist`)
  return stripFrontmatter(readFileSync(path, 'utf8')).trim().replace(
    /<!--@include:\s*(\.\.\/_generated\/[\w./-]+\.md)\s*-->/g,
    (_, include) => readFileSync(resolve(dirname(path), include), 'utf8').trim(),
  )
}

// --- markdown variants: one plain .md per page, served from /llms/ -------------------------

rmSync(VARIANTS_DIR, { recursive: true, force: true })
mkdirSync(VARIANTS_DIR, { recursive: true })
for (const page of PAGES) {
  const target = join(VARIANTS_DIR, page.file)
  mkdirSync(dirname(target), { recursive: true })
  writeFileSync(target, readPage(page.file) + '\n')
}

// The API reference variants are written alongside the page variants, one file per module,
// so the index can link agents straight to the full API surface.
mkdirSync(join(VARIANTS_DIR, 'api'), { recursive: true })
for (const module of MODULES) {
  const sections = []
  for (const path of apiPages(module.dir)) {
    sections.push(cleanApiPage(readFileSync(path, 'utf8'), packageName(module.dir, path), path))
  }
  writeFileSync(join(VARIANTS_DIR, 'api', `${module.name}.md`), sections.join('\n\n') + '\n')
}

// --- llms.txt: the index -------------------------------------------------------------------

const index = []
index.push('# Kapper', '')
index.push(
  '> Lightweight, Dapper-inspired ORM for Kotlin and the JVM. SQL-first, zero magic: extension ' +
    'functions on java.sql.Connection that map result sets to data classes and records.',
  '',
)
index.push('## Docs', '')
for (const page of PAGES) {
  index.push(`- [${page.title}](${SITE}/llms/${page.file}): ${page.description}`)
}
index.push('', '## API', '')
for (const module of MODULES) {
  index.push(`- [${module.name} API reference](${SITE}/llms/api/${module.name}.md): ${module.description}`)
}
index.push('', '## Optional', '')
index.push(`- [llms-full.txt](${SITE}/llms-full.txt): the complete documentation and API in one file.`)
writeFileSync(join(PUBLIC_DIR, 'llms.txt'), index.join('\n') + '\n')

// --- llms-full.txt: everything in one file ---------------------------------------------------

const full = []
full.push('# Kapper', '')
full.push(
  '> Lightweight, Dapper-inspired ORM for Kotlin and the JVM. SQL-first, zero magic: extension ' +
    'functions on java.sql.Connection that map result sets to data classes and records.',
  '',
)
for (const page of PAGES) {
  full.push(`## ${page.title}`, '', readPage(page.file), '')
}
for (const module of MODULES) {
  full.push(`## API Reference — ${module.name}`, '')
  for (const path of apiPages(module.dir)) {
    full.push(cleanApiPage(readFileSync(path, 'utf8'), packageName(module.dir, path), path), '')
  }
}
writeFileSync(join(PUBLIC_DIR, 'llms-full.txt'), full.join('\n'))

console.log(`wrote ${join(PUBLIC_DIR, 'llms.txt')}`)
console.log(`wrote ${join(PUBLIC_DIR, 'llms-full.txt')}`)
console.log(`wrote ${PAGES.length} page variants -> ${VARIANTS_DIR}`)
