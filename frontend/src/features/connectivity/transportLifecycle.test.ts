// @vitest-environment jsdom
import { afterEach, expect, test, vi } from 'vitest'
import { waitFor } from '@testing-library/react'
const fixture = vi.hoisted(() => ({ paused: true, paired: true, host: 'trusted-a', plugin: { inspect: vi.fn(), setPaused: vi.fn(), activate: vi.fn().mockResolvedValue(undefined), stopTelemetry: vi.fn().mockResolvedValue(undefined), request: vi.fn(), addListener: vi.fn().mockResolvedValue({ remove: vi.fn() }) } }))
vi.mock('@capacitor/core', () => ({ Capacitor: { isNativePlatform: () => true }, registerPlugin: () => fixture.plugin }))
import { connectionManager, useConnection } from './transport'
function configure() {
  fixture.paired = true; fixture.host = 'trusted-a'
  fixture.plugin.inspect.mockImplementation(async () => ({ paused: fixture.paused, paired: fixture.paired, serverId: fixture.host, serverName: fixture.host, wifiBaseUrl: null, usbBaseUrl: 'https://127.0.0.1:8444', preference: 'AUTO_USB_FIRST', wifiAvailable: false }))
  fixture.plugin.setPaused.mockImplementation(async ({ paused }: { paused: boolean }) => { fixture.paused = paused })
  fixture.plugin.request.mockResolvedValue({ success: false })
  useConnection.getState().update({ paused: false, initialized: false, paired: false, suspended: false, authenticated: false, activeTransport: null, generation: 0 })
}
afterEach(() => { connectionManager.stop(); vi.clearAllMocks() })
test('restores a manually disconnected Host without probing it on resume', async () => {
  fixture.paused = true; configure(); connectionManager.start()
  await waitFor(() => expect(useConnection.getState().initialized).toBe(true))
  expect(useConnection.getState().paired).toBe(true)
  expect(useConnection.getState().paused).toBe(true)
  window.dispatchEvent(new Event('devdeck:resume'))
  await Promise.resolve(); await Promise.resolve()
  expect(fixture.plugin.request).not.toHaveBeenCalled()
  await connectionManager.resumeConnection()
  expect(fixture.plugin.setPaused).toHaveBeenCalledWith({ paused: false })
  expect(fixture.plugin.request).toHaveBeenCalled()
})
test('an in-flight probe cannot reactivate a Host after explicit disconnect', async () => {
  fixture.paused = false; configure()
  let complete!: (value: unknown) => void
  fixture.plugin.request.mockImplementation(() => new Promise(resolve => { complete = resolve }))
  connectionManager.start()
  await waitFor(() => expect(fixture.plugin.request).toHaveBeenCalled())
  await connectionManager.disconnect()
  complete({ success: true, data: { serverId: 'trusted-a', authenticated: true, usbTunnelAvailable: true, transport: 'USB' } })
  await Promise.resolve(); await Promise.resolve()
  expect(useConnection.getState().authenticated).toBe(false)
  expect(useConnection.getState().activeTransport).toBeNull()
  expect(useConnection.getState().paused).toBe(true)
})

test('refreshes a replacement identity and local forgetting even from a paused profile', async () => {
  fixture.paused = true; configure(); connectionManager.start()
  await waitFor(() => expect(useConnection.getState().paused).toBe(true))
  fixture.paused = false; fixture.host = 'trusted-b'
  await connectionManager.reconnect()
  expect(useConnection.getState().serverId).toBe('trusted-b')
  await connectionManager.disconnect()
  fixture.paired = false
  await connectionManager.reconnect()
  expect(useConnection.getState().paired).toBe(false)
  expect(useConnection.getState().authenticated).toBe(false)
})
