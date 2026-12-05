import { readFileSync, writeFileSync } from 'node:fs'

const root = new URL('../../', import.meta.url)
const fixture = new URL('core/src/integrationTest/resources/sqlite-type-mappings.tsv', root)
const rows = readFileSync(fixture, 'utf8').trim().split(/\r?\n/).slice(1).filter(row => row.trim())
const table = ['| SQLite column | Kotlin/JVM target | Notes |', '| --- | --- | --- |']
for (const row of rows) {
  const [column, target, , , note = ''] = row.split('\t')
  table.push(`| ${column} | \`${target}\` | ${note} |`)
}
writeFileSync(new URL('docs/_generated/type-matrix.md', root), table.join('\n') + '\n')
