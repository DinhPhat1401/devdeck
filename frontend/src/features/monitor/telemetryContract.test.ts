import { readFileSync } from 'node:fs'
import { expect, test } from 'vitest'
import { parseTelemetryMetrics } from './telemetryContract'
import { history } from './readings'

const fixture: unknown = JSON.parse(readFileSync(new URL('../../../../contracts/telemetry-metrics-v1.json', import.meta.url), 'utf8'))

test('shared Java/TypeScript v1 metrics contract produces a real chart sample', () => {
  const metrics = parseTelemetryMetrics(fixture)
  expect(metrics).not.toBeNull()
  expect(history([], metrics!)).toEqual([expect.objectContaining({ cpu: 23, ram: 75 })])
})
test('rejects the old nested Snapshot, invalid timestamps and nonfinite or malformed readings', () => {
  expect(parseTelemetryMetrics({ info: null, metrics: fixture })).toBeNull()
  expect(parseTelemetryMetrics({ ...fixture as object, sampledAt: 'invalid' })).toBeNull()
  expect(parseTelemetryMetrics({ ...fixture as object, cpuPercent: { status: 'available', value: Infinity } })).toBeNull()
  expect(parseTelemetryMetrics({ ...fixture as object, memory: null })).toBeNull()
})
