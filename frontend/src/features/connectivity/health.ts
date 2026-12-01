import { Capacitor } from '@capacitor/core'
import { useConnection } from './transport'

export async function backendOnline(signal: AbortSignal): Promise<boolean> {
  if (Capacitor.isNativePlatform()) {
    const connection = useConnection.getState()
    return connection.authenticated && (connection.state === 'CONNECTED_USB' || connection.state === 'CONNECTED_WIFI')
  }
  const controller = new AbortController()
  const abort = () => controller.abort()
  if (signal.aborted) abort()
  signal.addEventListener('abort', abort, { once: true })
  const timer = setTimeout(abort, 5000)
  try {
    const started = performance.now()
    const response = await fetch('/api/v1/health', { signal: controller.signal, cache: 'no-store' })
    if (!response.ok) {
      useConnection.getState().update({ state: "DISCONNECTED", connectedSince: null, rttMs: null })
      return false
    }
    const body = await response.json()
    const online = body?.success === true && body?.data?.status === 'UP'
    const previous = useConnection.getState()
    previous.update({ state: online ? 'CONNECTED_BROWSER' : 'DISCONNECTED',
      rttMs: online ? Math.round(performance.now() - started) : null,
      connectedSince: online ? previous.connectedSince ?? Date.now() : null,
      reconnectCount: previous.reconnectCount + (online && !previous.connectedSince && previous.lastSuccessAt ? 1 : 0),
      lastSuccessAt: online ? new Date().toISOString() : previous.lastSuccessAt })
    return online
  } catch (error) {
    if (!signal.aborted) useConnection.getState().update({ state: "DISCONNECTED", connectedSince: null, rttMs: null })
    throw error
  } finally {
    clearTimeout(timer)
    signal.removeEventListener('abort', abort)
  }
}
