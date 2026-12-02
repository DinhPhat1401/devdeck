// Audit-only reproduction. Copy to frontend/src/phase9-audit.test.ts in an isolated checkout.
import { afterEach, expect, test, vi } from 'vitest'
vi.mock('@capacitor/core', () => ({ Capacitor: { isNativePlatform: () => false } }))
vi.mock('./features/connectivity/transport', () => ({
  currentNativeRoute: () => null, nativeConnection: {},
  useConnection: { getState: () => ({ generation: 0 }) },
}))
import { streamTelemetry, type Metrics } from './api'
import { history } from './features/monitor/readings'

afterEach(() => vi.unstubAllGlobals())
test('real Spring Snapshot SSE payload must reach consumers as Metrics', async () => {
  const metrics = { sampledAt: '2026-12-03T00:00:00Z', cpuPercent: { status: 'available', value: 23 } }
  // TelemetryEvents.send serializes Telemetry.Snapshot(info, metrics), not metrics alone.
  const snapshot = { info: null, metrics }
  const controller = new AbortController()
  vi.stubGlobal('fetch', vi.fn(async () => new Response(
    `id: 1\nevent: telemetry\ndata: ${JSON.stringify(snapshot)}\n\n`,
    { headers: { 'Content-Type': 'text/event-stream' } },
  )))
  let received: Metrics | undefined
  await streamTelemetry('audit-noncredential', controller.signal, value => {
    received = value
    controller.abort()
  }, () => undefined)
  expect(received?.sampledAt).toBe(metrics.sampledAt)
})
test('wrong wire shape loses chart sample even when nested readings are valid', () => {
  const snapshot = { info: null, metrics: { sampledAt: '2026-12-03T00:00:00Z' } }
  expect(history([], snapshot as unknown as Metrics)).toHaveLength(1)
})
