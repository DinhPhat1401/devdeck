import { randomUUID } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { expect, test, type Page } from '@playwright/test'

const credential = randomUUID()
const ok = <T>(value: T) => ({ status: 'available', value })
const unavailable = { status: 'unavailable', value: null }
const metricsContract = JSON.parse(readFileSync(new URL('../../contracts/telemetry-metrics-v1.json', import.meta.url), 'utf8'))

async function navigate(page: Page, label: string) {
  const menu = page.getByRole('button', { name: 'Navigation menu' })
  if (await menu.isVisible()) await menu.click()
  await page.getByRole('navigation', { name: 'Main navigation' }).getByRole('link', { name: label, exact: true }).click()
}

test('all ten pages fit the viewport and unavailable controls stay disabled', async ({ page }) => {
  await page.goto('/')
  for (const [label, heading] of [
    ['Overview', 'Home Dashboard'], ['Dashboard', 'Custom dashboard'], ['Applications', 'Application Launcher'], ['System monitor', 'System Monitor'],
    ['System control', 'System Control'], ['Coding workspace', 'Coding Workspace'],
    ['Media controller', 'Media Controller'], ['Settings', 'Settings'], ['Connection', 'Connection Settings'], ['Macros', 'Macros'],
  ]) {
    await navigate(page, label)
    await expect(page.getByRole('heading', { name: heading, exact: true })).toBeVisible()
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    if (label === 'System control') await expect(page.getByRole('button', { name: /Master volume/ })).toBeDisabled()
    if (label === 'Media controller') await expect(page.getByRole('button', { name: 'Play / pause', exact: true })).toBeDisabled()
  }
})

test('gates controls on Agent capabilities and labels media actions as unconfirmed', async ({ page }) => {
  const token = randomUUID()
  let mediaCommands = 0
  await page.route('**/api/v1/**', async route => {
    const req = route.request()
    const path = new URL(req.url()).pathname.replace('/api/v1/', '')
    const reply = (data: unknown) => route.fulfill({ json: { success: true, data } })
    if (path === 'health') return reply({ status: 'UP' })
    if (req.headers().authorization !== 'Bearer ' + token) return route.fulfill({ status: 401 })
    if (path === 'apps') return reply([])
    if (path === 'audio') return reply({ devices: [], defaultId: null, volume: null, muted: null })
    if (path === 'displays') return reply([])
    if (path === 'audio/sessions') return reply({ capability: { available: true, reason: null }, deviceId: 'device',
      sessions: [{ id: 'ABCDEF0123456789ABCDEF01', processId: 15, processName: 'code', displayName: 'Code Editor', volume: 44, muted: false }] })
    if (path === 'microphone') return reply({ capability: { available: false, reason: 'No supported default microphone.' }, defaultDevice: null, muted: null })
    if (path === 'system/capability-registry') return reply({ version: 1, capabilities: [{ id: 'telemetry.battery', status: 'UNSUPPORTED', hardwareStatus: 'UNSUPPORTED', reason: 'No system battery was detected.', checkedAt: new Date().toISOString() }] })
    if (path === 'performance') return reply({ capability: { available: false, status: 'UNSUPPORTED', reason: 'Vendor-specific profiles do not apply.' }, installedVersion: null, activeProfile: null, supportedProfiles: [] })
    if (path === 'media') return reply({ capability: { available: true, reason: 'Player response cannot be verified.' } })
    if (path === 'media/next' && req.method() === 'POST') {
      mediaCommands++
      expect(req.postData()).toBeNull()
      return reply({ command: 'next', status: 'sent', confirmed: false, message: 'Command sent; player state is not confirmed.' })
    }
    return route.abort()
  })
  await page.goto('/settings')
  await page.getByLabel('Device token').fill(token)
  await page.getByRole('button', { name: 'Connect device' }).click()
  await navigate(page, 'System control')
  await expect(page.getByRole('slider', { name: 'Volume · Code Editor' })).toBeVisible()
  await expect(page.getByRole('button', { name: /Microphone mute/ })).toBeDisabled()
  await expect(page.getByRole('button', { name: 'Turbo', exact: true })).toHaveCount(0)
  await page.getByText('Hardware compatibility and permissions', { exact: true }).click()
  await expect(page.getByText('No system battery was detected.', { exact: true })).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  await navigate(page, 'Media controller')
  const next = page.getByRole('button', { name: 'Next', exact: true })
  await expect(next).toBeEnabled()
  await next.click()
  await expect(page.getByRole('status').filter({ hasText: 'Command sent' })).toContainText('not confirmed')
  expect(mediaCommands).toBe(1)
})

test('authenticates, polls, launches by ID and clears session data', async ({ page }) => {
  let launches = 0
  let volume = 35
  let writes = 0
  let samples = 0
  let streams = 0
  await page.route('**/api/v1/**', async route => {
    const req = route.request()
    const path = new URL(req.url()).pathname.replace('/api/v1/', '')
    const reply = (data: unknown) => route.fulfill({ json: { success: true, data } })
    if (path === 'health') return reply({ status: 'UP' })
    if (req.headers().authorization !== 'Bearer ' + credential) return route.fulfill({ status: 401 })
    const audio = () => ({ devices: [{ id: 'speaker', name: 'Test speaker' }], defaultId: 'speaker', volume, muted: false })
    if (path === 'audio') return reply(audio())
    if (path === 'displays') return reply([])
    if (path === 'audio/volume' && req.method() === 'PUT') {
      writes++
      volume = req.postDataJSON().volume
      return reply(audio())
    }
    if (path === 'apps') return reply([
      { id: 'editor', name: 'Editor', icon: 'code', enabled: true },
      { id: 'disabled', name: 'Unavailable app', icon: 'book', enabled: false },
    ])
    if (path === 'system/info') return reply({ hostname: ok('Test workstation'), operatingSystem: ok('Test OS') })
    if (path === 'system/capabilities') return reply({ cpuPercent: 'available', memory: 'available' })
    const metricSample = () => ({
      ...metricsContract,
      sampledAt: new Date(Date.UTC(2026, 0, 1) + 1000 * ++samples).toISOString(),
      cpuPercent: ok(23), memory: ok({ totalBytes: 400, availableBytes: 100 }), batteries: unavailable,
      disks: unavailable, networks: unavailable, uptimeSeconds: ok(123), hardwareSensors: unavailable,
    })
    if (path === 'system/metrics') return reply(metricSample())
    if (path === 'system/events') {
      streams++
      const data = metricSample()
      return route.fulfill({ status: 200, contentType: 'text/event-stream',
        body: `id: ${streams}\nevent: telemetry\nretry: 1000\ndata: ${JSON.stringify(data)}\n\n` })
    }
    if (path === 'apps/editor/launch') {
      expect(req.method()).toBe('POST')
      expect(req.postData()).toBeNull()
      launches++
      return reply(null)
    }
    return route.abort()
  })
  await page.goto('/settings')
  await page.getByLabel('Device token').fill(randomUUID())
  await page.getByRole('button', { name: 'Connect device' }).click()
  await expect(page.getByRole('alert')).toContainText('rejected')
  await page.getByLabel('Device token').fill(credential)
  await page.getByRole('button', { name: 'Connect device' }).click()
  await expect(page.getByText('Device authenticated')).toBeVisible()
  await navigate(page, 'Overview')
  await expect(page.getByRole('heading', { name: 'Test workstation' })).toBeVisible()
  await expect(page.getByText('23%', { exact: true })).toBeVisible()
  await expect.poll(() => streams).toBeGreaterThan(0)
  await page.getByRole('button', { name: /Editor/ }).click()
  await expect(page.getByText('Launch dispatched for Editor.')).toBeVisible()
  expect(launches).toBe(1)
  const slider = page.getByRole('slider', { name: 'Master volume' })
  await slider.focus()
  await slider.press('ArrowRight')
  await slider.press('ArrowRight')
  await expect.poll(() => volume).toBe(37)
  expect(writes).toBe(1)
  await expect(slider).toHaveValue('37')
  await navigate(page, 'Applications')
  await expect(page.getByRole('button', { name: /Unavailable app/ })).toBeDisabled()
  await navigate(page, 'System monitor')
  await expect(page.getByRole('img', { name: /CPU and memory/ })).toBeVisible()
  await expect(page.getByText('Latest sample', { exact: false })).toBeVisible()
  await navigate(page, 'Settings')
  await page.getByRole('button', { name: 'Disconnect' }).click()
  await navigate(page, 'Overview')
  await expect(page.getByRole('heading', { name: 'Local workstation' })).toBeVisible()
  await expect(page.getByText('23%', { exact: true })).toHaveCount(0)
})


test('recovers an accepted macro by execution ID after the response is lost', async ({ page }) => {
  let executionId = ''
  let submissions = 0
  let online = true
  let state = 'RUNNING'
  const macro = { id: 'sample', name: 'Sample workflow', timeoutMs: 5000, steps: [
    { id: 'wait', type: 'DELAY', parameters: { milliseconds: 200 }, timeoutMs: 1000, continueOnError: false },
  ] }
  const run = () => ({ id: executionId, targetId: 'sample', currentStep: 1, totalSteps: 1, state,
    progress: state === 'COMPLETED' ? 100 : 0, results: [], message: 'Execution status' })
  await page.route('**/api/v1/**', async route => {
    const req = route.request()
    const path = new URL(req.url()).pathname
    const reply = (data: unknown) => route.fulfill({ json: { success: true, data } })
    if (path === '/api/v1/health') return online ? reply({ status: 'UP' }) : route.fulfill({ status: 503 })
    if (path === '/api/v1/apps') return reply([])
    if (path === '/api/v1/macros') return reply([macro])
    if (path === '/api/v1/macros/sample/execute') {
      submissions++
      executionId = req.headers()['idempotency-key'] ?? ''
      online = false
      return route.abort()
    }
    if (!online) return route.abort()
    if (path === '/api/v1/executions') return reply(executionId ? [run()] : [])
    if (path === '/api/v1/executions/' + executionId) return reply(run())
    return route.fulfill({ status: 404 })
  })
  await page.goto('/settings')
  await page.getByLabel('Device token').fill(randomUUID())
  await page.getByRole('button', { name: 'Connect device' }).click()
  await expect(page.getByText('Device authenticated')).toBeVisible()
  await navigate(page, 'Macros')
  page.on('dialog', dialog => { void dialog.accept() })
  await page.getByRole('button', { name: 'Run', exact: true }).click()
  await expect(page.getByText('The server may have accepted', { exact: false })).toBeVisible()
  await page.getByRole('button', { name: 'Check again' }).click()
  await expect(page.getByRole('button', { name: 'Run', exact: true })).toBeDisabled()
  expect(executionId).toMatch(/^[0-9a-f-]{36}$/)
  online = true
  state = 'COMPLETED'
  await page.getByRole('button', { name: 'Check again' }).click()
  await expect(page.getByRole('progressbar')).toHaveAttribute('value', '100')
  expect(submissions).toBe(1)
})

test('edits, resizes, persists and restores dashboard selection after reconnect and rotation', async ({ page }) => {
  let online = true
  let writes = 0
  let layout = { version: 2, revision: 0, workspaces: [{ id: 'desk', name: 'Desk', pages: [
    { id: 'first', name: 'First', widgets: [{ id: 'clock', type: 'clock', title: 'Desk clock', width: 1, height: 1 }] },
    { id: 'second', name: 'Second', widgets: [{ id: 'gpu', type: 'gpu', title: 'GPU usage', width: 1, height: 1 },
      { id: 'clock', type: 'clock', title: 'Second clock', width: 1, height: 1 }] },
  ] }] }
  await page.route('**/api/v1/**', async route => {
    const req = route.request()
    const path = new URL(req.url()).pathname
    const reply = (data: unknown) => route.fulfill({ json: { success: true, data } })
    if (path === '/api/v1/health') return online ? reply({ status: 'UP' }) : route.fulfill({ status: 503 })
    if (!online) return route.abort()
    if (path === '/api/v1/apps') return reply([])
    if (path === '/api/v1/dashboard') {
      if (req.method() === 'PUT') {
        writes++
        layout = { ...req.postDataJSON(), revision: layout.revision + 1 }
      }
      return reply(layout)
    }
    if (path === '/api/v1/system/metrics') return reply({
      sampledAt: new Date().toISOString(), cpuPercent: unavailable, memory: unavailable, hardwareSensors: unavailable,
    })
    if (path === '/api/v1/system/events') return route.fulfill({ contentType: 'text/event-stream', body: '' })
    return route.fulfill({ status: 404 })
  })
  await page.goto('/settings')
  await page.getByLabel('Device token').fill(randomUUID())
  await page.getByRole('button', { name: 'Connect device' }).click()
  await expect(page.getByText('Device authenticated')).toBeVisible()
  await navigate(page, 'Dashboard')
  await page.getByLabel('Dashboard page').selectOption('second')
  const gpu = page.locator('article').filter({ hasText: 'GPU usage' })
  await expect(gpu.getByText('Unavailable', { exact: true })).toBeVisible()
  await page.getByRole('button', { name: 'Edit layout' }).tap()
  await page.setViewportSize({ width: 800, height: 640 })
  const handle = gpu.getByRole('button', { name: 'Drag GPU usage' })
  await handle.scrollIntoViewIfNeeded()
  const start = (await handle.boundingBox())!
  const end = (await page.locator('article').filter({ hasText: 'Second clock' }).boundingBox())!
  const touch = await page.context().newCDPSession(page)
  const x = start.x + start.width / 2, y = start.y + start.height / 2
  const dx = end.x + end.width / 2 - x, dy = end.y + 40 - y
  await touch.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x, y }] })
  for (const fraction of [0.15, 0.4, 0.75, 1]) {
    await touch.send('Input.dispatchTouchEvent', { type: 'touchMove', touchPoints: [{ x: x + dx * fraction, y: y + dy * fraction }] })
  }
  await touch.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] })
  await touch.detach()
  await expect(page.locator('article').first().getByRole('heading')).toHaveText('Second clock')
  const settings = gpu.getByRole('button', { name: 'Widget settings' })
  await expect(async () => {
    if (await settings.getAttribute('aria-expanded') === 'false') await settings.tap()
    await expect(settings).toHaveAttribute('aria-expanded', 'true', { timeout: 350 })
  }).toPass({ timeout: 5000 })
  await gpu.getByLabel('Width in columns').selectOption('2')
  await gpu.getByLabel('Title').fill('Graphics')
  await page.getByLabel('Import layout').setInputFiles({ name: 'invalid.json', mimeType: 'application/json', buffer: Buffer.from('{"version":99}') })
  await expect(page.getByRole('alert')).toHaveText('Invalid dashboard layout.')
  await page.getByRole('button', { name: 'Save layout' }).tap()
  await expect(page.getByRole('heading', { name: 'Graphics' })).toBeVisible()
  expect(layout.workspaces[0]!.pages[1]!.widgets[1]).toMatchObject({ title: 'Graphics', width: 2 })
  online = false
  await page.getByRole('button', { name: 'Check again' }).tap()
  await expect(page.locator('header').getByRole('status')).toHaveText('Offline')
  await expect(page.getByLabel('Dashboard page')).toHaveValue('second')
  for (const viewport of [{ width: 360, height: 640 }, { width: 640, height: 360 }, { width: 360, height: 640 }]) {
    await page.setViewportSize(viewport)
    await expect(page.getByRole('heading', { name: 'Graphics' })).toBeVisible()
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  }
  online = true
  await page.getByRole('button', { name: 'Check again' }).tap()
  await expect(page.locator('header').getByRole('status')).toHaveText('Connected')
  await expect(page.getByLabel('Dashboard page')).toHaveValue('second')
  expect(writes).toBe(1)
})
