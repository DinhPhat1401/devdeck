import { describe, expect, it } from 'vitest'
import { reconnectDelay, selectRoute } from './transport'
import { acceptsTelemetryEvent, assessRoute, SingleFlight, transitionState } from './transportLogic'

describe('USB-first route selection', () => {
  it('prefers a verified USB route at startup', () => {
    expect(selectRoute('AUTO_USB_FIRST', null, true, true, 1)).toBe('usb')
  })
  it('falls back to approved Wi-Fi when USB is unavailable', () => {
    expect(selectRoute('AUTO_USB_FIRST', 'usb', false, true, 0)).toBe('wifi')
  })
  it('waits for three stable USB checks before restoring from Wi-Fi', () => {
    expect(selectRoute('AUTO_USB_FIRST', 'wifi', true, true, 1)).toBe('wifi')
    expect(selectRoute('AUTO_USB_FIRST', 'wifi', true, true, 2)).toBe('wifi')
    expect(selectRoute('AUTO_USB_FIRST', 'wifi', true, true, 3)).toBe('usb')
  })
  it('respects USB-only and Wi-Fi-only preferences', () => {
    expect(selectRoute('USB_ONLY', null, false, true, 0)).toBeNull()
    expect(selectRoute('WIFI_ONLY', 'usb', true, false, 3)).toBeNull()
    expect(selectRoute('WIFI_ONLY', 'usb', true, true, 0)).toBe('wifi')
  })
})

describe('bounded reconnect backoff', () => {
  it('doubles from one second and caps at thirty seconds', () => {
    expect([0, 1, 2, 5, 9].map(reconnectDelay)).toEqual([1000, 2000, 4000, 30000, 30000])
  })
})

describe('connection transitions and server verification', () => {
  const pairedServer = { serverId: 'paired', serverName: 'Workstation', serverVersion: '0.1.0',
    connectionState: 'CONNECTED', transport: 'USB', authenticated: true, usbTunnelAvailable: true,
    timestamp: new Date().toISOString(), backendStatus: 'UP', windowsAgentStatus: 'Connected', certificateSha256: '' }

  it('marks transport changes as switching and settles on the selected route', () => {
    expect(transitionState(null, 'usb')).toBe('CONNECTED_USB')
    expect(transitionState('usb', 'wifi')).toBe('SWITCHING')
    expect(transitionState('wifi', null)).toBe('DISCONNECTED')
  })

  it('rejects an unpaired server identity and an unauthenticated USB response', () => {
    expect(assessRoute('usb', pairedServer, 'other').ready).toBe(false)
    expect(assessRoute('usb', { ...pairedServer, authenticated: false }, 'paired').unauthorized).toBe(true)
  })

  it('ignores stale or cancelled telemetry generations', () => {
    expect(acceptsTelemetryEvent(false, 3, 3)).toBe(true)
    expect(acceptsTelemetryEvent(false, 2, 3)).toBe(false)
    expect(acceptsTelemetryEvent(true, 3, 3)).toBe(false)
  })

  it('coalesces duplicate connection attempts into one operation', async () => {
    const gate = new SingleFlight()
    let calls = 0
    let finish!: (value: string) => void
    const operation = () => { calls++; return new Promise<string>(resolve => { finish = resolve }) }
    const first = gate.run(operation)
    const second = gate.run(operation)
    expect(first).toBe(second)
    await Promise.resolve()
    expect(calls).toBe(1)
    finish('connected')
    await expect(second).resolves.toBe('connected')
  })
})
