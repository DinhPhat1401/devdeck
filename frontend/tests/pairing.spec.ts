import { expect, test } from '@playwright/test'

test('native onboarding fits and discovery cannot grant trust without Windows provisioning', async ({ page }) => {
  await page.addInitScript(() => {
    type NativeCapacitor = { PluginHeaders: unknown[]; nativePromise: (plugin: string, method: string) => Promise<unknown>; nativeCallback: () => string }
    const native = window as unknown as { androidBridge: object; Capacitor: NativeCapacitor }
    native.androidBridge = {}
    native.Capacitor = {
      PluginHeaders: ['DevDeckConnection', 'DevDeckDisplay', 'App'].map(name => ({ name, methods: [
        ...['inspect', 'activate', 'setPreference', 'discover', 'scanQr', 'pair', 'stopTelemetry', 'getState', 'configure', 'apply', 'removeListener'].map(name => ({ name, rtype: 'promise' })),
        { name: 'addListener', rtype: 'callback' },
      ] })),
      nativeCallback: () => 'isolated-listener',
      nativePromise: async (plugin, method) => {
        if (plugin !== 'DevDeckConnection') return {}
        if (method === 'inspect') return { paired: false, serverId: null, serverName: null, usbBaseUrl: null, wifiBaseUrl: null, preference: 'AUTO_USB_FIRST', wifiAvailable: true }
        if (method === 'discover') return { hosts: [{ serverId: 'untrusted-fixture', name: 'Nearby computer', address: '192.168.1.2', hostname: 'fixture.local', port: 8443, trusted: false }] }
        if (method === 'scanQr') return { payload: 'trusted-visual-fixture' }
        if (method === 'pair') throw new Error('Windows owner rejected the isolated test request')
        return {}
      },
    }
  })
  await page.goto('/connection')
  await expect(page.getByRole('heading', { name: 'Connect your computer' })).toBeVisible()
  const request = page.getByRole('button', { name: 'Verify Host and request pairing' })
  await expect(request).toBeDisabled()
  await page.getByRole('button', { name: 'Discover hosts' }).click()
  await page.getByRole('button', { name: /Nearby computer.*Unverified/ }).click()
  await expect(request).toBeDisabled()
  await page.getByRole('button', { name: 'Scan Windows QR' }).click()
  await expect(request).toBeEnabled()
  await request.click()
  await expect(page.getByText('Windows owner rejected the isolated test request')).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
})
