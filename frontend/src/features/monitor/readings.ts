import type { HardwareSensors, Metric, Metrics } from '../../api'

export function reading<T>(metric?: Metric<T>) {
  return metric?.status === 'available' ? metric.value : null
}
export function memoryPercent(snapshot?: Metrics) {
  const ram = reading(snapshot?.memory)
  return ram && ram.totalBytes > 0 ? 100 * (ram.totalBytes - ram.availableBytes) / ram.totalBytes : null
}
export type Sample = { time: number; cpu: number | null; ram: number | null; sensors: Record<string, number> }
export function sensorValue(snapshot: Metrics | undefined, category: string): number | null {
  const hardware = reading(snapshot?.hardwareSensors)
  return hardware?.sensors.find(sensor => sensor.category === category && sensor.availability === 'available' && sensor.value !== null)?.value ?? null
}
export function sensorStatus(snapshot: HardwareSensors | null | undefined, category: string): string {
  return snapshot?.capabilities[category]?.status ?? 'unavailable'
}
export function history(previous: Sample[], metrics: Metrics): Sample[] {
  const time = Date.parse(metrics.sampledAt)
  if (!Number.isFinite(time) || previous.at(-1)?.time === time) return previous
  const kept = previous.filter(p => p.time < time && time - p.time <= 60_000)
  const hardware = reading(metrics.hardwareSensors)
  const sensors = Object.fromEntries((hardware?.sensors ?? []).slice(0, 64)
    .filter(sensor => sensor.availability === 'available' && sensor.value !== null)
    .map(sensor => [sensor.id, sensor.value as number]))
  return [...kept, { time, cpu: reading(metrics.cpuPercent), ram: memoryPercent(metrics), sensors }].slice(-61)
}
export const gib = (n: number) => (n / 1024 ** 3).toFixed(1) + ' GiB'
export const display = (n: number | null, unit = '%') => n === null ? '—' : Math.round(n) + unit
