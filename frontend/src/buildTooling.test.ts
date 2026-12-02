import { mkdtemp, readdir, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join, dirname } from 'node:path'
import { createRequire } from 'node:module'
import { expect, test } from 'vitest'

test('patched tar remains compatible with actual Capacitor Android template extraction', async () => {
  const require = createRequire(import.meta.url)
  const root = dirname(require.resolve('@capacitor/cli/package.json'))
  const { extractTemplate } = require(join(root, 'dist/util/template.js')) as {
    extractTemplate: (archive: string, output: string) => Promise<void>
  }
  const output = await mkdtemp(join(tmpdir(), 'devdeck-cap-template-'))
  try {
    await extractTemplate(join(root, 'assets/android-template.tar.gz'), output)
    expect(await readdir(output)).toContain('app')
  } finally { await rm(output, { recursive: true, force: true }) }
})
