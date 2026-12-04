// Read-only review of reachable Git blobs. Findings contain paths/object IDs, never matched values.
import { execFileSync } from 'node:child_process'
import { mkdirSync, writeFileSync } from 'node:fs'
import path from 'node:path'
const output=process.argv[2]??'audit/phase10/evidence/history-review.json'
const git = args => execFileSync('git', args, { maxBuffer: 128 * 1024 * 1024 })
const rows = git(['rev-list', '--objects', '--all']).toString().trim().split('\n')
const objects = rows.map(row => ({ id: row.slice(0, 40), path: row.slice(41) }))
const stream = execFileSync('git', ['cat-file', '--batch'], { input: objects.map(row => row.id).join('\n') + '\n', maxBuffer: 128 * 1024 * 1024 })
const findings = []; let offset = 0, blobs = 0
for (const object of objects) {
  const end = stream.indexOf(10, offset); const header = stream.subarray(offset, end).toString().split(' ')
  const length = Number(header[2]); offset = end + 1
  const body = stream.subarray(offset, offset + length); offset += length + 1
  if (header[1] !== 'blob') continue
  blobs++
  const categories = []
  if (/(^|\/)\.env($|\.(?!example$))|\.(p12|pfx|jks|keystore)$/i.test(object.path)) categories.push('sensitive-file-type')
  if (!body.includes(0)) {
    const text = body.toString('utf8')
    if (/-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----/.test(text)) categories.push('private-key-header')
    if (/[A-Z]:[\\/]+Users[\\/]+(?!Public|Default|All Users|<)[^\\/"'\r\n ]+/i.test(text)) categories.push('personal-user-directory')
    if (/\b(?:hostname|computerName|userName|serial)\b["']?\s*[:=]\s*["'](?!unknown|unavailable|example|test|phone|redacted|isolated|fixture)[A-Za-z0-9_-]{8,}["']/i.test(text)
      && /audit|diagnostic/i.test(object.path)) categories.push('diagnostic-identifier-review')
    if (/(?:token|password|secret|api[_-]?key)["']?\s*[:=]\s*["'][A-Fa-f0-9]{48,}["']/.test(text)) categories.push('credential-literal-review')
  }
  if (categories.length) findings.push({ path: object.path, blob: object.id, categories })
}
const paths = [...new Set(findings.map(row => row.path))]
const affectedCommits = Object.fromEntries(paths.map(path => [path, git(['log', '--all', '--format=%H', '--', path]).toString().trim().split('\n').filter(Boolean)]))
const result = { reachableCommits: Number(git(['rev-list', '--all', '--count'])), scannedBlobs: blobs,
  status: findings.length ? 'REVIEW_REQUIRED' : 'NO_PATTERN_FINDINGS', findings, affectedCommits,
  scope: 'Reachable local refs only; pattern review is not proof of absence. No history rewritten and no secrets reproduced.' }
mkdirSync(path.dirname(output), { recursive: true })
writeFileSync(output, JSON.stringify(result, null, 2) + '\n')
console.log(JSON.stringify({ commits: result.reachableCommits, blobs, findingPaths: paths.length, sensitiveMaterialPaths: findings.filter(row => row.categories.some(value => /private-key|credential|sensitive-file/.test(value))).map(row => row.path) }))
