import { Capacitor } from '@capacitor/core'
import { useSession } from '../session'
import { useHealth } from '../queries'
import { useConnection, type PermissionProfile } from './transport'

export function useControlAccess(required: PermissionProfile = 'BASIC_CONTROL'): boolean {
  const token = useSession(state => state.token)
  const state = useConnection(connection => connection.state)
  const authenticated = useConnection(connection => connection.authenticated)
  const suspended = useConnection(connection => connection.suspended)
  const profile = useConnection(connection => connection.permissionProfile)
  const profiles = ['MONITOR_ONLY', 'BASIC_CONTROL', 'FULL_CONTROL']
  const health = useHealth()
  if (Capacitor.isNativePlatform())
    return profile !== null && profiles.indexOf(profile) >= profiles.indexOf(required) && !suspended && authenticated && (state === 'CONNECTED_USB' || state === 'CONNECTED_WIFI')
  return !!token && health.data === true && !health.isError
}
