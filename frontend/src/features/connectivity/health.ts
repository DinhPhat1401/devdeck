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
    const response = await fetch('/api/v1/health', { signal: controller.signal, cache: 'no-store' })
    if (!response.ok) return false
    const body = await response.json()
    return body?.success === true && body?.data?.status === 'UP'
  } finally {
    clearTimeout(timer)
    signal.removeEventListener('abort', abort)
  }
}
