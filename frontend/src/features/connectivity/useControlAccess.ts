import { Capacitor } from '@capacitor/core'
import { useSession } from '../session'
import { useHealth } from '../queries'
import { useConnection } from './transport'

export function useControlAccess(): boolean {
  const token = useSession(state => state.token)
  const state = useConnection(connection => connection.state)
  const authenticated = useConnection(connection => connection.authenticated)
  const suspended = useConnection(connection => connection.suspended)
  const health = useHealth()
  if (Capacitor.isNativePlatform())
    return !suspended && authenticated && (state === 'CONNECTED_USB' || state === 'CONNECTED_WIFI')
  return !!token && health.data === true && !health.isError
}
