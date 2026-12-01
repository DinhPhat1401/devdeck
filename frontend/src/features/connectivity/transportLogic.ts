import type { ConnectionState, Route, ServerConnection } from './transport'

export type RouteCheck = { ready: boolean; unauthorized: boolean; error: string | null }

export function assessRoute(route: Route, server: ServerConnection, pairedServerId: string): RouteCheck {
  if (server.serverId !== pairedServerId)
    return { ready: false, unauthorized: false, error: 'The server identity does not match the paired computer.' }
  if (!server.authenticated)
    return { ready: false, unauthorized: true, error: 'The paired server rejected this device credential.' }
  const ready = route === 'usb'
    ? server.transport === 'USB' && server.usbTunnelAvailable
    : server.transport === 'WIFI'
  return { ready, unauthorized: false, error: ready ? null : route === 'usb'
    ? 'The host has not confirmed the selected USB ADB tunnel.'
    : 'The paired server is not reachable over Wi-Fi.' }
}

export function transitionState(previous: Route | null, next: Route | null): ConnectionState {
  if (previous && next && previous !== next) return 'SWITCHING'
  if (next === 'usb') return 'CONNECTED_USB'
  if (next === 'wifi') return 'CONNECTED_WIFI'
  return 'DISCONNECTED'
}

export function acceptsTelemetryEvent(cancelled: boolean, eventGeneration: number, currentGeneration: number): boolean {
  return !cancelled && eventGeneration === currentGeneration
}

export class SingleFlight {
  private current: Promise<unknown> | undefined

  run<T>(operation: () => Promise<T>): Promise<T> {
    if (this.current) return this.current as Promise<T>
    const pending = Promise.resolve().then(operation)
    this.current = pending
    const clear = () => { if (this.current === pending) this.current = undefined }
    void pending.then(clear, clear)
    return pending
  }
}
