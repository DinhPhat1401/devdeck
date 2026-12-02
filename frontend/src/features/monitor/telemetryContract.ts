import type { Metrics } from '../../api'

function record(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}
function metric(value: unknown, valid: (item: unknown) => boolean): boolean {
  return record(value) && (value.status === 'unavailable' ? value.value === null :
    value.status === 'available' && valid(value.value))
}
const finite = (value: unknown): value is number => typeof value === 'number' && Number.isFinite(value)
const timestamp = (value: unknown) => typeof value === 'string' && Number.isFinite(Date.parse(value))

// The /api/v1 telemetry event contains Metrics directly, matching REST response.data.
export function parseTelemetryMetrics(value: unknown): Metrics | null {
  if (!record(value) || !timestamp(value.sampledAt) ||
      !metric(value.cpuPercent, n => finite(n) && n >= 0 && n <= 100) ||
      !metric(value.memory, m => record(m) && finite(m.totalBytes) && finite(m.availableBytes) &&
        m.totalBytes >= 0 && m.availableBytes >= 0 && m.availableBytes <= m.totalBytes) ||
      !metric(value.disks, Array.isArray) || !metric(value.batteries, Array.isArray) ||
      !metric(value.networks, Array.isArray) || !metric(value.uptimeSeconds, n => finite(n) && n >= 0) ||
      !metric(value.hardwareSensors, h => record(h) && timestamp(h.sampledAt) &&
        Array.isArray(h.sensors) && record(h.capabilities))) return null
  return value as Metrics
}
