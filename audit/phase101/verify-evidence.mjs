import fs from 'node:fs'
import path from 'node:path'
import crypto from 'node:crypto'
import { execFileSync } from 'node:child_process'

const root = process.cwd()
const evidence = 'audit/phase101/evidence'
const read = file => JSON.parse(fs.readFileSync(path.join(evidence, file), 'utf8'))
const hash = file => crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex')
const errors = []
for (const artifact of read('artifacts.json')) {
  if (hash(path.join('dist/phase101', artifact.file)).toUpperCase() !== artifact.sha256) errors.push('Artifact hash mismatch: ' + artifact.file)
}
const manifest = read('source-manifest.json')
const source = manifest.files.filter(file => /^(backend|frontend|windows-agent|scripts|config)\//.test(file.path))
for (const file of source) {
  if (!fs.existsSync(file.path) || hash(file.path) !== file.sha256.toLowerCase()) errors.push('Product source differs from audited snapshot: ' + file.path)
}
const required = ['FINAL_REAUDIT', 'FINAL_ACCEPTANCE_REPORT', 'FINAL_SECURITY_VALIDATION', 'RELEASE_GATE_REPORT', 'PHYSICAL_TEST_GUIDE_VI'].map(name => 'docs/' + name + '.md')
for (const file of required) {
  const text = fs.readFileSync(file, 'utf8')
  for (const match of text.matchAll(/\[[^\]]+\]\(([^)]+)\)/g)) {
    const target = match[1].split('#')[0]
    if (!target || /^[a-z]+:/i.test(target)) continue
    if (!fs.existsSync(path.resolve(path.dirname(file), target))) errors.push('Missing report link: ' + file + ' -> ' + target)
  }
}
const changed = execFileSync('git', ['-c', 'core.safecrlf=false', 'diff', '--name-only'], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }).trim().split(/\r?\n/).filter(Boolean)
const untracked = execFileSync('git', ['ls-files', '--others', '--exclude-standard'], { encoding: 'utf8' }).trim().split(/\r?\n/).filter(Boolean)
if (changed.some(file => !/^docs\//.test(file) && file !== 'README.md')) errors.push('Unexpected tracked product modification')
const result = { status: errors.length ? 'FAIL' : 'PASS', auditedProductFilesCompared: source.length, artifactHashesChecked: read('artifacts.json').length, reportLinksChecked: required.length, productSourceUnchanged: !errors.some(x => x.includes('source') || x.includes('product')), errors }
fs.writeFileSync(path.join(evidence, 'consistency.json'), JSON.stringify(result, null, 2) + '\n')
fs.writeFileSync(path.join(evidence, 'changed-files.json'), JSON.stringify({ scope: 'Documentation and audit additions only; current product revision unchanged', modified: changed, created: [...new Set([...untracked, 'audit/phase101/evidence/consistency.json', 'audit/phase101/evidence/changed-files.json'])].sort() }, null, 2) + '\n')
console.log(JSON.stringify(result))
if (errors.length) process.exitCode = 1
