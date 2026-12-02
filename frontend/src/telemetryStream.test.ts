import { readFileSync } from 'node:fs'
import { afterEach, expect, test, vi } from 'vitest'
const native = vi.hoisted(() => ({ active: false, handlers: new Map<string, (event: object) => void>(), started: vi.fn() }))
vi.mock('@capacitor/core', () => ({ Capacitor: { isNativePlatform: () => native.active } }))
vi.mock('./features/connectivity/transport', () => ({
  currentNativeRoute: () => 'usb', useConnection: { getState: () => ({ generation: 7 }) },
  nativeConnection: {
    addListener: async (name: string, handler: (event: object) => void) => {
      native.handlers.set(name, handler)
      return { remove: vi.fn() }
    }, startTelemetry: async () => { native.started() }, stopTelemetry: async () => undefined,
  },
}))
import { streamTelemetry } from './api'
const fixture = JSON.parse(readFileSync(new URL('../../contracts/telemetry-metrics-v1.json', import.meta.url), 'utf8'))
afterEach(() => { vi.unstubAllGlobals(); native.active = false; native.handlers.clear(); native.started.mockClear() })

test('browser production parser delivers shared Java contract and rejects nested audit payload', async () => {
  const controller = new AbortController(), received = vi.fn(() => controller.abort()), stale = vi.fn()
  vi.stubGlobal('fetch', vi.fn(async () => new Response(
    `event: telemetry\ndata: ${JSON.stringify({ info: null, metrics: fixture })}\n\nid: 2\nevent: telemetry\ndata: ${JSON.stringify(fixture)}\n\n`)))
  await streamTelemetry('noncredential-test', controller.signal, received, stale)
  expect(stale).toHaveBeenCalledOnce()
  expect(received).toHaveBeenCalledExactlyOnceWith(fixture, '2')
})
test('native forwarding validates the same schema and ignores obsolete generations', async () => {
  native.active = true
  const controller = new AbortController(), received = vi.fn(), stale = vi.fn()
  const stream = streamTelemetry('', controller.signal, received, stale, 7)
  await vi.waitFor(() => expect(native.started).toHaveBeenCalledOnce())
  native.handlers.get('telemetry')!({ snapshot: fixture, eventId: '1', generation: 6 })
  expect(received).not.toHaveBeenCalled()
  native.handlers.get('telemetry')!({ snapshot: { info: null, metrics: fixture }, generation: 7 })
  expect(stale).toHaveBeenCalledOnce()
  native.handlers.get('telemetry')!({ snapshot: fixture, eventId: '2', generation: 7 })
  expect(received).toHaveBeenCalledExactlyOnceWith(fixture, '2')
  controller.abort()
  await stream
  native.handlers.get('telemetry')!({ snapshot: fixture, generation: 7 })
  expect(received).toHaveBeenCalledOnce()
})
