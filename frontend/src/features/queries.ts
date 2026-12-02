import { useEffect, useSyncExternalStore } from 'react'
import { Capacitor } from '@capacitor/core'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { api, ApiError, type Metrics } from '../api'
import { useSession } from './session'
import { history, type Sample } from './monitor/readings'
import { backendOnline } from './connectivity/health'
import { useConnection } from './connectivity/transport'
import { usePreferences } from './dashboard/preferences'

export function useHealth() {
  return useQuery({ queryKey: ['health'], queryFn: ({ signal }) => backendOnline(signal), refetchInterval: 5000 })
}
function polling(error: Error | null, interval: number) {
  return error instanceof ApiError && error.status === 401 ? false : interval
}
export function useInfo() {
  const token = useSession(s => s.token)
  return useQuery({ queryKey: ['info'], enabled: !!token, queryFn: ({ signal }) => api.info(token, signal),
    refetchInterval: q => polling(q.state.error, 30_000) })
}
export function useCapabilities() {
  const token = useSession(s => s.token)
  return useQuery({ queryKey: ['capabilities'], enabled: !!token, queryFn: ({ signal }) => api.capabilities(token, signal),
    refetchInterval: q => polling(q.state.error, 10_000) })
}
function subscribeVisibility(update: () => void) {
  document.addEventListener("visibilitychange", update)
  return () => document.removeEventListener("visibilitychange", update)
}

export type MetricsState = { snapshot: Metrics; samples: Sample[]; stale: boolean }
export function useMetrics() {
  const token = useSession(s => s.token)
  const cache = useQueryClient()
  const route = useConnection(state => state.activeTransport)
  const generation = useConnection(state => state.generation)
  const suspended = useConnection(state => state.suspended)
  const visible = useSyncExternalStore(subscribeVisibility, () => !document.hidden)
  const renderMs = usePreferences(s => s.prefs.telemetryMs)
  const enabled = !!token && visible && !suspended && (!Capacitor.isNativePlatform() || !!route)
  const query = useQuery<MetricsState>({ queryKey: ['metrics'], enabled,
    refetchInterval: q => q.state.data?.stale ? polling(q.state.error, 3000) : q.state.data ? false : polling(q.state.error, 3000),
    queryFn: async ({ signal }) => {
      const snapshot = await api.metrics(token, signal)
      const previous = cache.getQueryData<MetricsState>(['metrics'])
      return { snapshot, samples: history(previous?.samples ?? [], snapshot), stale: false }
    } })
  useEffect(() => {
    if (!enabled) return
    const controller = new AbortController()
    let renderedAt = -Infinity
    void api.streamTelemetry(token, controller.signal, snapshot => {
      if (document.hidden || controller.signal.aborted || performance.now() - renderedAt < usePreferences.getState().prefs.telemetryMs - 50) return
      renderedAt = performance.now()
      cache.setQueryData<MetricsState>(['metrics'], previous => {
        if (previous && Date.parse(previous.snapshot.sampledAt) > Date.parse(snapshot.sampledAt)) return previous
        useConnection.getState().update({ lastTelemetryAt: snapshot.sampledAt })
        return { snapshot, samples: history(previous?.samples ?? [], snapshot), stale: false }
      })
    }, () => cache.setQueryData<MetricsState>(['metrics'], previous => previous && { ...previous, stale: true }), generation, renderMs >= 2500 ? 'eco' : 'active')
      .catch(error => {
        if (error instanceof ApiError && error.status === 401) void cache.invalidateQueries({ queryKey: ['metrics'] })
      })
    return () => controller.abort()
  }, [token, enabled, cache, route, generation, renderMs])
  return query
}
export function useApps() {
  const token = useSession(s => s.token)
  return useQuery({ queryKey: ['apps'], enabled: !!token, queryFn: ({ signal }) => api.apps(token, signal),
    refetchInterval: q => polling(q.state.error, 30_000) })
}
