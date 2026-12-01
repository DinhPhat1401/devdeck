import { expect, it } from 'vitest'
import type { Metrics } from '../../api'
import { display, history, memoryPercent, reading } from './readings'

function snapshot(time: number): Metrics {
  return { sampledAt: new Date(time).toISOString(), cpuPercent: { status: 'available', value: 0 },
    memory: { status: 'available', value: { totalBytes: 100, availableBytes: 25 } },
    disks: { status: 'unavailable', value: null }, networks: { status: 'unavailable', value: null },
    batteries: { status: 'unavailable', value: null }, uptimeSeconds: { status: 'unavailable', value: null },
    hardwareSensors: { status: 'available', value: { sampledAt: new Date(time).toISOString(), sensors: [], capabilities: {} } } }
}
it('distinguishes genuine zero utilization from an unavailable sensor', () => {
  expect(display(reading(snapshot(0).cpuPercent))).toBe('0%')
  expect(display(reading({ status: 'unavailable', value: 95 }))).toBe('—')
  expect(memoryPercent(snapshot(0))).toBe(75)
})
it('deduplicates backend samples and bounds history by timestamp', () => {
  const first = history([], snapshot(0))
  expect(history(first, snapshot(0))).toBe(first)
  expect(history(first, snapshot(61_000))).toEqual([{ time: 61_000, cpu: 0, ram: 75, sensors: {} }])
})
it('preserves missing points as gaps', () => {
  expect(history([], { ...snapshot(0), cpuPercent: { status: 'unavailable', value: null } })[0].cpu).toBeNull()
})
it('keeps the sensor history bounded to the last 61 samples and 64 sensors per sample', () => {
  const sensors = Array.from({ length: 100 }, (_, i) => ({ id: String(i), hardwareId: 'gpu', hardwareName: 'GPU',
    hardwareType: 'GpuNvidia', name: `Sensor ${i}`, category: 'gpuTemperature', unit: '°C', value: i,
    availability: 'available' as const, sampledAt: new Date(0).toISOString(), reason: null }))
  const point = history([], { ...snapshot(0), hardwareSensors: { status: 'available', value: {
    sampledAt: new Date(0).toISOString(), sensors, capabilities: {} } } })[0]
  expect(Object.keys(point.sensors)).toHaveLength(64)
  let points = [point]
  for (let i = 1; i < 100; i++) points = history(points, snapshot(i * 1000))
  expect(points).toHaveLength(61)
})
