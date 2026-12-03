import { Capacitor } from '@capacitor/core'
import { currentNativeRoute, nativeConnection, useConnection } from './features/connectivity/transport'
import { acceptsTelemetryEvent } from './features/connectivity/transportLogic'
import { parseTelemetryMetrics } from './features/monitor/telemetryContract'

export type Metric<T> = { status: 'available' | 'unavailable'; value: T | null }
export type Info = {
  hostname: Metric<string>; operatingSystem: Metric<string>; cpuModel: Metric<string>
  logicalCores: Metric<number>; physicalCores: Metric<number>
}
type Ram = { totalBytes: number; availableBytes: number }
export type Metrics = {
  sampledAt: string; cpuPercent: Metric<number>; memory: Metric<Ram>; uptimeSeconds: Metric<number>
  disks: Metric<{ mount: string; totalBytes: number; usedBytes: number }[]>
  batteries: Metric<{ name: string; percentage: Metric<number>; charging: boolean }[]>
  networks: Metric<{ name: string; receiveBytesPerSecond: Metric<number>; sendBytesPerSecond: Metric<number> }[]>
  hardwareSensors: Metric<HardwareSensors>
}
export type HardwareSensor = {
  id: string; hardwareId: string; hardwareName: string; hardwareType: string; name: string
  category: string; unit: string; value: number | null; availability: 'available' | 'unavailable'
  sampledAt: string; reason: string | null
}
export type SensorAvailability = { status: 'available' | 'unavailable'; reason: string | null; sampledAt: string }
export type HardwareSensors = {
  sampledAt: string; sensors: HardwareSensor[]; capabilities: Record<string, SensorAvailability>
}
export type Application = { id: string; name: string; icon: string; enabled: boolean; kind?: "application" | "website" }
export type Playback = { id: string; name: string }
export type AudioState = {
  devices: Playback[]; defaultId: string | null; volume: number | null; muted: boolean | null
}
export type Display = { id: string; brightness: number | null; minimum: number; writable: boolean; kind: 'internal' | 'external'; name: string | null; reason: string | null }
export type CapabilityState = 'SUPPORTED' | 'UNSUPPORTED' | 'TEMPORARILY_UNAVAILABLE' | 'PERMISSION_REQUIRED' | 'DISABLED_BY_CONFIGURATION' | 'UNKNOWN'
export type ControlCapability = { available: boolean; reason: string | null; checkedAt: string; status?: CapabilityState }
export type AudioSession = { id: string; processId: number; processName: string; displayName: string; volume: number; muted: boolean }
export type AudioSessions = { capability: ControlCapability; deviceId: string | null; sessions: AudioSession[] }
export type MicrophoneState = { capability: ControlCapability; defaultDevice: Playback | null; muted: boolean | null }
export type PerformanceState = { capability: ControlCapability; installedVersion: string | null; activeProfile: string | null; supportedProfiles: string[] }
export type ProfileCommandResult = { requestedProfile: string; status: string; confirmed: boolean; activeProfile: string | null; installedVersion: string | null; message: string }
export type MediaCommandResult = { command: string; status: string; confirmed: boolean; message: string }
export type ControlCapabilities = { audioSessions: ControlCapability; microphoneMute: ControlCapability; mediaControls: ControlCapability; performanceProfiles: ControlCapability; externalDisplayBrightness: ControlCapability }

export class ApiError extends Error {
  constructor(public readonly status: number) {
    super(status === 401 ? 'Device token rejected. Update it in Settings.' :
      status === 503 ? 'Service temporarily unavailable.' : `Request failed (HTTP ${status}).`)
  }
}
export class CommandOutcomeUnknownError extends Error {
  constructor(public readonly commandId: string, public readonly operation: 'app.launch' | 'media.command') {
    const label = operation === 'app.launch' ? 'application launch' : 'media command'
    super(`The ${label} result is unknown. Check command ${commandId} before retrying.`)
  }
}
function commandOperation(path: string): CommandOutcomeUnknownError['operation'] | undefined {
  if (/^apps\/[^/]+\/launch$/.test(path)) return 'app.launch'
  if (/^media\/(next|previous|play-pause)$/.test(path)) return 'media.command'
  return undefined
}
export async function request<T>(path: string, token: string, signal?: AbortSignal, method = 'GET', body?: object, idempotencyKey?: string): Promise<T> {
  const timeout = new AbortController()
  const abort = () => timeout.abort()
  if (signal?.aborted) abort()
  signal?.addEventListener('abort', abort, { once: true })
  const timer = setTimeout(abort, 5000)
  const operation = method === 'POST' ? commandOperation(path) : undefined
  const commandId = operation ? crypto.randomUUID() : undefined
  try {
    let envelope: { success?: boolean; data?: unknown }
    if (Capacitor.isNativePlatform()) {
      const route = currentNativeRoute()
      if (!route || !useConnection.getState().authenticated) throw new Error('No authenticated DEVDECK connection is ready.')
      try {
        const nativeRequest = nativeConnection.request({ route, path: '/api/v1/' + path, method, body, generation: useConnection.getState().generation,
          ...(method === 'POST' && { idempotencyKey: idempotencyKey ?? commandId ?? crypto.randomUUID() }) })
        const aborted = new Promise<never>((_, reject) => timeout.signal.addEventListener('abort', () => reject(new DOMException('Request timed out.', 'AbortError')), { once: true }))
        envelope = await Promise.race([nativeRequest, aborted])
      } catch (error) {
        const status = typeof error === 'object' && error !== null && 'code' in error ? Number(error.code) : 0
        if (status === 401) throw new ApiError(401)
        if (commandId && status >= 500) throw new CommandOutcomeUnknownError(commandId, operation!)
        if (status >= 400) throw new ApiError(status)
        if (commandId) throw new CommandOutcomeUnknownError(commandId, operation!)
        throw error
      }
    } else {
      const response = await fetch('/api/v1/' + path, {
        method, signal: timeout.signal, cache: 'no-store', redirect: 'error', credentials: 'omit',
        headers: { Authorization: 'Bearer ' + token, ...(body && { 'Content-Type': 'application/json' }),
          ...(method === 'POST' && { 'Idempotency-Key': idempotencyKey ?? commandId ?? crypto.randomUUID() }) },
        body: body && JSON.stringify(body),
      })
      if (!response.ok) {
        if (commandId && response.status >= 500) throw new CommandOutcomeUnknownError(commandId, operation!)
        throw new ApiError(response.status)
      }
      envelope = await response.json()
    }
    if (envelope.success !== true || !('data' in envelope)) throw new Error('Unexpected API response.')
    return envelope.data as T
  } catch (error) {
    if (commandId && (timeout.signal.aborted || error instanceof TypeError))
      throw new CommandOutcomeUnknownError(commandId, operation!)
    throw error
  } finally {
    clearTimeout(timer)
    signal?.removeEventListener('abort', abort)
  }
}

let nextSubscription = 0
export async function streamTelemetry(
  token: string,
  signal: AbortSignal,
  onTelemetry: (snapshot: Metrics, eventId: string) => void,
  onStale: () => void,
  clientGeneration = useConnection.getState().generation,
  demand: "active" | "eco" = "active",
): Promise<void> {
  if (Capacitor.isNativePlatform()) {
    const route = currentNativeRoute()
    const subscription = ++nextSubscription
    if (!route) throw new Error('No authenticated DEVDECK connection is ready.')
    const telemetry = await nativeConnection.addListener('telemetry', event => {
      if (acceptsTelemetryEvent(signal.aborted, event.generation ?? -1, clientGeneration)) {
        const metrics = parseTelemetryMetrics(event.snapshot)
        if (metrics) onTelemetry(metrics, event.eventId ?? '')
        else onStale()
      }
    })
    const stale = await nativeConnection.addListener('telemetryStale', event => {
      if (acceptsTelemetryEvent(signal.aborted, event.generation ?? -1, clientGeneration)) onStale()
    })
    const authentication = await nativeConnection.addListener('authentication', event => {
      if (event.authorized === false && !signal.aborted) onStale()
    })
    const stop = () => {
      void telemetry.remove(); void stale.remove(); void authentication.remove()
      void nativeConnection.stopTelemetry({ subscription })
    }
    signal.addEventListener('abort', stop, { once: true })
    if (signal.aborted) { stop(); return }
    try { await nativeConnection.startTelemetry({ route, generation: clientGeneration, demand, subscription }) }
    catch (error) { stop(); throw error }
    if (!signal.aborted) await new Promise<void>(resolve => signal.addEventListener('abort', () => resolve(), { once: true }))
    signal.removeEventListener('abort', stop)
    stop()
    return
  }
  let retryMs = 1000
  let lastEventId = ''
  const delay = () => new Promise<void>(resolve => {
    if (signal.aborted) return resolve()
    const finish = () => { signal.removeEventListener('abort', cancel); resolve() }
    const timer = setTimeout(finish, retryMs)
    const cancel = () => { clearTimeout(timer); finish() }
    signal.addEventListener('abort', cancel, { once: true })
  })
  while (!signal.aborted) {
    try {
      const response = await fetch('/api/v1/system/events' + (demand === 'eco' ? '?demand=eco' : ''), {
        headers: { Authorization: 'Bearer ' + token, ...(lastEventId && { 'Last-Event-ID': lastEventId }) },
        signal, cache: 'no-store', redirect: 'error', credentials: 'omit',
      })
      if (!response.ok) throw new ApiError(response.status)
      if (!response.body) throw new Error('Streaming response body unavailable.')
      retryMs = 1000
      const reader = response.body.getReader()
      const decoder = new TextDecoder()
      let buffer = ''
      while (!signal.aborted) {
        const { done, value } = await reader.read()
        if (done) break
        buffer += decoder.decode(value, { stream: true })
        let split = buffer.search(/\r?\n\r?\n/)
        while (split >= 0) {
          const frame = buffer.slice(0, split)
          const separator = buffer.slice(split).match(/^\r?\n\r?\n/)?.[0].length ?? 2
          buffer = buffer.slice(split + separator)
          let event = 'message'
          let data = ''
          for (const line of frame.split(/\r?\n/)) {
            if (line.startsWith('event:')) event = line.slice(6).trim()
            else if (line.startsWith('id:')) lastEventId = line.slice(3).trim()
            else if (line.startsWith('retry:')) {
              const parsed = Number(line.slice(6).trim())
              if (Number.isFinite(parsed)) retryMs = Math.max(1000, Math.min(30_000, parsed))
            } else if (line.startsWith('data:')) data += (data ? '\n' : '') + line.slice(5).replace(/^ /, '')
          }
          if (event === 'telemetry' && data) {
            let payload: unknown
            try { payload = JSON.parse(data) } catch { payload = null }
            const metrics = parseTelemetryMetrics(payload)
            if (metrics) onTelemetry(metrics, lastEventId)
            else onStale()
          }
          if (event === 'stale') onStale()
          split = buffer.search(/\r?\n\r?\n/)
        }
      }
      try { await reader.cancel() } catch { /* the server may already have closed the stream */ }
      if (!signal.aborted) await delay()
    } catch (error) {
      if (signal.aborted) return
      if (error instanceof ApiError && error.status === 401) throw error
      await delay()
      retryMs = Math.min(30_000, retryMs * 2)
    }
  }
}

export const api = {
  capabilityRegistry: (token: string, signal?: AbortSignal) => request<{ version: number; capabilities: { id: string; status: CapabilityState; hardwareStatus: CapabilityState; reason: string; checkedAt: string }[] }>('system/capability-registry', token, signal),
  capabilities: (t: string, s: AbortSignal) => request<Record<string, 'available' | 'unavailable'>>('system/capabilities', t, s),
  info: (t: string, s: AbortSignal) => request<Info>('system/info', t, s),
  metrics: (t: string, s: AbortSignal) => request<Metrics>('system/metrics', t, s),
  streamTelemetry,
  apps: (t: string, s: AbortSignal) => request<Application[]>('apps', t, s),
  launch: (id: string, t: string) => request<null>(`apps/${encodeURIComponent(id)}/launch`, t, undefined, 'POST'),
  audio: (t: string, s: AbortSignal) => request<AudioState>('audio', t, s),
  setVolume: (volume: number, t: string) => request<AudioState>('audio/volume', t, undefined, 'PUT', { volume }),
  setMute: (muted: boolean, t: string) => request<AudioState>('audio/mute', t, undefined, 'PUT', { muted }),
  displays: (t: string, s: AbortSignal) => request<Display[]>('displays', t, s),
  setBrightness: (id: string, brightness: number, t: string) =>
    request<Display[]>(`displays/${encodeURIComponent(id)}/brightness`, t, undefined, 'PUT', { brightness }),
  audioSessions: (t: string, s: AbortSignal) => request<AudioSessions>('audio/sessions', t, s),
  setSessionVolume: (id: string, volume: number, t: string) => request<AudioSessions>(`audio/sessions/${encodeURIComponent(id)}/volume`, t, undefined, 'PUT', { volume }),
  microphone: (t: string, s: AbortSignal) => request<MicrophoneState>('microphone', t, s),
  setMicrophoneMute: (muted: boolean, t: string) => request<MicrophoneState>('microphone/mute', t, undefined, 'PUT', { muted }),
  performance: (t: string, s: AbortSignal) => request<PerformanceState>('performance', t, s),
  setPerformance: (profile: string, t: string) => request<ProfileCommandResult>('performance/profile', t, undefined, 'POST', { profile }),
  media: (t: string, s: AbortSignal) => request<{ capability: ControlCapability }>('media', t, s),
  mediaCommand: (command: 'play-pause' | 'next' | 'previous', t: string) => request<MediaCommandResult>(`media/${command}`, t, undefined, 'POST'),
  controlCapabilities: (t: string, s: AbortSignal) => request<ControlCapabilities>('controls/capabilities', t, s),
  commandStatus: (id: string, operation: string, t: string, s: AbortSignal) => request<{ id: string; operation: string; state: 'pending' | 'completed' | 'unknown'; updatedAt: string | null }>(`commands/${encodeURIComponent(id)}?operation=${encodeURIComponent(operation)}`, t, s),
}
