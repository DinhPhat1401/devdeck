import { Capacitor, registerPlugin, type PluginListenerHandle } from '@capacitor/core'
import { create } from 'zustand'
import { useSession } from '../session'
import { assessRoute, SingleFlight, transitionState } from './transportLogic'

export type PermissionProfile = 'MONITOR_ONLY' | 'BASIC_CONTROL' | 'FULL_CONTROL'
export type DiscoveredHost = { serverId: string; name: string; hostname: string; address: string; port: number; trusted: false }
export type Preference = 'AUTO_USB_FIRST' | 'USB_ONLY' | 'WIFI_ONLY'
export type Route = 'usb' | 'wifi'
export type ActiveTransport = Route | 'browser' | null
export type ConnectionState = 'DISCONNECTED' | 'CONNECTING' | 'AUTHENTICATING' | 'CONNECTED_USB' |
  'CONNECTED_WIFI' | 'CONNECTED_BROWSER' | 'SWITCHING' | 'RECONNECTING' | 'UNAUTHORIZED' | 'ERROR'
export type ServerConnection = {
  serverId: string; serverName: string; serverVersion: string; connectionState: string; transport: string
  authenticated: boolean; usbTunnelAvailable: boolean; timestamp: string; backendStatus: string
  windowsAgentStatus: string; certificateSha256: string; permissionProfile?: PermissionProfile; usbClientAttribution?: string
}
export type NativeConfiguration = {
  paused?: boolean; paired: boolean; serverId: string | null; serverName: string | null; wifiBaseUrl: string | null
  usbBaseUrl: string | null; permissionProfile?: PermissionProfile; preference: Preference; wifiAvailable: boolean
}
export type NativeEnvelope<T = unknown> = { success: boolean; data?: T; message?: string; state?: string; verification?: string }
export type TelemetryEvent = { eventId: string; snapshot: unknown; generation: number }
export type NativePluginEvent = { eventId?: string; snapshot?: unknown; generation?: number; connected?: boolean; authorized?: boolean; message?: string; state?: string; verification?: string }
export interface DevDeckConnectionPlugin {
  setPaused(options: { paused: boolean }): Promise<void>
  inspect(): Promise<NativeConfiguration>
  setPreference(options: { preference: Preference }): Promise<{ preference: Preference }>
  activate(options: { generation: number; route: Route | null }): Promise<void>
  discover(): Promise<{ hosts: DiscoveredHost[] }>
  scanQr(): Promise<{ payload: string }>
  pair(options: { payload: string; route: Route; requestedProfile: PermissionProfile; address?: string }): Promise<{ serverId: string; serverName: string }>
  unpair(): Promise<{ serverRevoked: boolean }>
  request(options: { route: Route; path: string; method: string; body?: object; idempotencyKey?: string; generation?: number }): Promise<NativeEnvelope>
  startTelemetry(options: { route: Route; generation: number; demand?: "active" | "eco"; subscription?: number }): Promise<void>
  stopTelemetry(options?: { subscription: number }): Promise<void>
  addListener(eventName: 'telemetry' | 'telemetryStale' | 'streamStatus' | 'streamError' | 'authentication' | 'networkStatus' | 'pairingProgress', listener: (event: NativePluginEvent) => void): Promise<PluginListenerHandle>
}

export const nativeConnection = registerPlugin<DevDeckConnectionPlugin>('DevDeckConnection')
type ConnectionSnapshot = {
  initialized: boolean; paused: boolean; state: ConnectionState; activeTransport: ActiveTransport; preference: Preference; authenticated: boolean
  serverId: string | null; serverName: string | null; address: string | null; wifiAvailable: boolean
  usbTunnelAvailable: boolean; rttMs: number | null; lastSuccessAt: string | null; lastTelemetryAt: string | null
  connectedSince: number | null; reconnectCount: number; lastSwitchReason: string | null
  usbReady: boolean; wifiReady: boolean
  permissionProfile: PermissionProfile | null; error: string | null; paired: boolean; generation: number; suspended: boolean
}
type RouteProbe = { ready: boolean; unauthorized: boolean; error: string | null; data?: ServerConnection; rttMs?: number }
const initial: ConnectionSnapshot = {
  initialized: false, paused: false, state: 'DISCONNECTED', activeTransport: Capacitor.isNativePlatform() ? null : 'browser',
  preference: 'AUTO_USB_FIRST', authenticated: false, serverId: null, serverName: null, address: null,
  wifiAvailable: false, usbTunnelAvailable: false, rttMs: null, lastSuccessAt: null,
  lastTelemetryAt: null, connectedSince: null, reconnectCount: 0, lastSwitchReason: null,
  usbReady: false, wifiReady: false, permissionProfile: null, error: null, paired: false, generation: 0, suspended: false,
}

export const useConnection = create<ConnectionSnapshot & {
  update: (value: Partial<ConnectionSnapshot>) => void
  setPreference: (value: Preference) => void
}>((set) => ({ ...initial, update: value => set(state => ({ ...state, ...value })),
  setPreference: preference => set(state => ({ ...state, preference })) }))

export function selectRoute(preference: Preference, current: Route | null, usbReady: boolean,
                            wifiReady: boolean, stableUsbSuccesses: number): Route | null {
  if (preference === 'USB_ONLY') return usbReady ? 'usb' : null
  if (preference === 'WIFI_ONLY') return wifiReady ? 'wifi' : null
  if (current === 'wifi' && usbReady && stableUsbSuccesses < 3) return wifiReady ? 'wifi' : 'usb'
  if (usbReady) return 'usb'
  if (wifiReady) return 'wifi'
  return null
}

export function reconnectDelay(attempt: number): number {
  return Math.min(30_000, 1_000 * (2 ** Math.max(0, attempt)))
}

class ConnectionManager {
  private timer: ReturnType<typeof setTimeout> | undefined
  private started = false
  private lifecycleEpoch = 0
  private sampledEpoch = -1
  private failures = 0
  private usbSuccesses = 0
  private abort = new AbortController()
  private networkListener: PluginListenerHandle | undefined
  private readonly update = useConnection.getState().update
  private readonly probeFlight = new SingleFlight()

  start() {
    if (this.started) return
    this.started = true
    if (!Capacitor.isNativePlatform()) return
    window.addEventListener('devdeck:resume', this.onResume)
    this.abort = new AbortController()
    void nativeConnection.addListener('networkStatus', () => { void this.reconnect() })
      .then(listener => { if (this.started) this.networkListener = listener; else void listener.remove() })
    window.addEventListener('devdeck:suspend', this.onSuspend)
    void this.probe()
  }

  stop() {
    if (!this.started) return
    this.started = false
    this.lifecycleEpoch++
    if (this.timer) clearTimeout(this.timer)
    this.abort.abort()
    window.removeEventListener('devdeck:resume', this.onResume)
    window.removeEventListener('devdeck:suspend', this.onSuspend)
    void this.networkListener?.remove()
    this.networkListener = undefined
  }

  async reconnect() {
    const epoch = ++this.lifecycleEpoch
    if (this.timer) clearTimeout(this.timer)
    this.failures = 0
    await this.probe()
    if (epoch === this.lifecycleEpoch && this.sampledEpoch !== epoch) await this.probe()
  }

  async disconnect() {
    this.lifecycleEpoch++
    if (this.timer) clearTimeout(this.timer)
    this.update({ paused: true, authenticated: false, activeTransport: null, state: 'DISCONNECTED' })
    await nativeConnection.setPaused({ paused: true })
    const generation = useConnection.getState().generation + 1
    this.update({ paused: true, authenticated: false, activeTransport: null, state: 'DISCONNECTED', generation, usbReady: false, wifiReady: false })
    await nativeConnection.activate({ generation, route: null })
    await nativeConnection.stopTelemetry()
  }

  async resumeConnection() {
    await nativeConnection.setPaused({ paused: false })
    this.update({ paused: false })
    await this.reconnect()
  }

  async setPreference(preference: Preference) {
    await nativeConnection.setPreference({ preference })
    useConnection.getState().setPreference(preference)
    this.usbSuccesses = 0
    await this.reconnect()
  }

  private onResume = () => {
    this.update({ suspended: false, generation: useConnection.getState().generation + 1 })
    void this.reconnect()
  }

  private onSuspend = () => {
    this.lifecycleEpoch++
    if (this.timer) clearTimeout(this.timer)
    this.timer = undefined
    this.update({ suspended: true, generation: useConnection.getState().generation + 1 })
    void nativeConnection.activate({ generation: useConnection.getState().generation, route: null })
    void nativeConnection.stopTelemetry()
  }

  private probe(): Promise<void> {
    if (!this.started || this.abort.signal.aborted || useConnection.getState().suspended) return Promise.resolve()
    return this.probeFlight.run(() => this.performProbe())
  }

  private async performProbe() {
    const before = useConnection.getState()
    const epoch = this.lifecycleEpoch
    this.sampledEpoch = epoch
    const valid = () => epoch === this.lifecycleEpoch && this.started && !useConnection.getState().suspended && !this.abort.signal.aborted
    const oldRoute = before.activeTransport === 'usb' || before.activeTransport === 'wifi' ? before.activeTransport : null
    try {
      const config = await nativeConnection.inspect()
      if (!valid()) return
      this.update({ initialized: true, paused: !!config.paused, paired: config.paired, serverId: config.serverId, serverName: config.serverName,
        wifiAvailable: config.wifiAvailable, preference: config.preference,
        address: oldRoute === 'usb' ? config.usbBaseUrl : oldRoute === 'wifi' ? config.wifiBaseUrl : null,
        state: config.paired ? (oldRoute ? before.state : 'CONNECTING') : 'DISCONNECTED',
        authenticated: oldRoute ? before.authenticated : false,
        error: config.paired ? before.error : 'Pair this phone with the computer to connect.' })
      useConnection.getState().setPreference(config.preference)
      if (config.paused) {
        this.update({ state: 'DISCONNECTED', activeTransport: null, authenticated: false, connectedSince: null, usbReady: false, wifiReady: false, error: 'Disconnected by you. Reconnect explicitly to resume.' })
        return
      }
      if (!config.paired || !config.serverId) {
        await nativeConnection.activate({ generation: before.generation + 1, route: null })
        this.update({ activeTransport: null, authenticated: false, connectedSince: null, rttMs: null,
          usbReady: false, wifiReady: false, lastSuccessAt: null, reconnectCount: 0, lastSwitchReason: null })
        if (useSession.getState().token) useSession.getState().replace('')
        this.failures++
        return
      }
      if (useSession.getState().token !== '__native_device__') useSession.getState().replace('__native_device__')
      const [usb, wifi] = await Promise.all([
        config.usbBaseUrl ? this.checkRoute('usb', config.serverId) : Promise.resolve(null),
        config.wifiAvailable && config.wifiBaseUrl ? this.checkRoute('wifi', config.serverId) : Promise.resolve(null),
      ])
      if (!valid()) return
      this.update({ usbReady: !!usb?.ready, wifiReady: !!wifi?.ready })
      if (usb?.ready) this.usbSuccesses++
      else this.usbSuccesses = 0
      const next = selectRoute(config.preference, oldRoute, !!usb?.ready, !!wifi?.ready, this.usbSuccesses)
      const selected = next === 'usb' ? usb : next === 'wifi' ? wifi : null
      if (!next || !selected?.ready || !selected.data) {
        await nativeConnection.activate({ generation: before.generation + 1, route: null })
        this.update({ state: usb?.unauthorized || wifi?.unauthorized ? 'UNAUTHORIZED' : 'DISCONNECTED',
          activeTransport: null, authenticated: false, connectedSince: null, rttMs: null, usbTunnelAvailable: !!usb?.data?.usbTunnelAvailable,
          error: wifi?.error ?? usb?.error ?? 'No approved USB or Wi-Fi connection is available.', generation: before.generation + 1 })
        this.failures++
        return
      }
      const changed = next !== oldRoute
      const connectedState = transitionState(null, next)
      this.update({ state: changed && oldRoute ? transitionState(oldRoute, next) : connectedState,
        activeTransport: changed && oldRoute ? null : next, authenticated: changed && oldRoute ? false : true, serverId: selected.data.serverId,
        serverName: selected.data.serverName, permissionProfile: selected.data.permissionProfile ?? null, address: next === 'usb' ? config.usbBaseUrl : config.wifiBaseUrl,
        usbTunnelAvailable: !!usb?.data?.usbTunnelAvailable, rttMs: selected.rttMs,
        connectedSince: changed ? Date.now() : before.connectedSince,
        reconnectCount: before.reconnectCount + (changed && before.lastSuccessAt && !oldRoute ? 1 : 0),
        lastSwitchReason: changed ? (oldRoute ? config.preference !== "AUTO_USB_FIRST" ? "Connection preference changed" :
          next === "wifi" ? "USB became unavailable" : "USB restored" : before.lastSuccessAt ? "Connection restored" : "Initial connection") : before.lastSwitchReason,
        lastSuccessAt: new Date().toISOString(), error: null, generation: before.generation + (changed ? 1 : 0) })
      this.failures = 0
      if (changed && oldRoute) {
        await nativeConnection.stopTelemetry().catch(() => undefined)
        if (valid()) {
          await nativeConnection.activate({ generation: useConnection.getState().generation, route: next })
          this.update({ state: connectedState, activeTransport: next, authenticated: true })
        }
      }
    } catch (error) {
      this.failures++
      if (valid()) this.update({ activeTransport: null, authenticated: false, connectedSince: null, rttMs: null, state: 'ERROR',
        error: error instanceof Error ? error.message : 'Connection check failed.' })
    } finally {
      if (epoch === this.lifecycleEpoch && this.started && !this.abort.signal.aborted && !useConnection.getState().suspended && !useConnection.getState().paused) {
        const delay = this.failures > 0 ? Math.round(reconnectDelay(Math.min(this.failures - 1, 5)) * (.85 + Math.random() * .15)) : 2_000
        if (this.timer) clearTimeout(this.timer)
        this.timer = setTimeout(() => { void this.probe() }, delay)
      }
    }
  }

  private async checkRoute(route: Route, pairedServerId: string): Promise<RouteProbe> {
    const start = performance.now()
    try {
      const envelope = await nativeConnection.request({ route, path: '/api/v1/connection/status', method: 'GET' })
      if (!envelope.success || !envelope.data) return { ready: false, unauthorized: false, error: 'Server returned an invalid response.' }
      const data = envelope.data as ServerConnection
      const assessment = assessRoute(route, data, pairedServerId)
      return { ...assessment, data, rttMs: Math.round(performance.now() - start) }
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Route unavailable.'
      return { ready: false, unauthorized: /401|unauthorized|credential/i.test(message), error: message }
    }
  }
}

export const connectionManager = new ConnectionManager()
export function currentNativeRoute(): Route | null {
  const route = useConnection.getState().activeTransport
  const state = useConnection.getState().state
  if (state !== 'CONNECTED_USB' && state !== 'CONNECTED_WIFI') return null
  return route === 'usb' || route === 'wifi' ? route : null
}
