import { useT } from '../../i18n'
import { memo, useEffect, useRef, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { api, request, type Metrics } from '../../api'
import { useMetrics, type MetricsState } from '../queries'
import { useSession } from '../session'
import { useConnection } from '../connectivity/transport'
import { useControlAccess } from '../connectivity/useControlAccess'
import { Slider } from '../Hardware'
import { registry, type Kind, type Widget } from './model'
import { feedback } from './preferences'

export const metricKinds: Kind[] = ['cpu', 'cpuTemperature', 'gpu', 'gpuTemperature', 'gpuMemory', 'ram',
  'disk', 'network', 'cpuFan', 'gpuFan', 'battery']

export function TelemetrySubscription() { useMetrics(); return null }

const percent = (value: number) => Number.isFinite(value) ? Math.round(value) + '%' : null
const bytes = (value: number) => value < 1024 ? value + ' B' :
  value < 1048576 ? (value / 1024).toFixed(1) + ' KiB' :
  value < 1073741824 ? (value / 1048576).toFixed(1) + ' MiB' : (value / 1073741824).toFixed(1) + ' GiB'
const used = (total: number, available: number) => total > 0 ? percent(100 * (total - available) / total) : null

export function metricValue(widget: Widget, metrics?: Metrics): string | null {
  if (!metrics) return null
  switch (widget.type) {
    case 'cpu': return metrics.cpuPercent?.value == null ? null : percent(metrics.cpuPercent.value)
    case 'ram': {
      const ram = metrics.memory?.value
      return ram ? used(ram.totalBytes, ram.availableBytes) : null
    }
    case 'disk': {
      const disks = metrics.disks?.value?.filter(d => !widget.source || d.mount.replaceAll('\\','/') === widget.source.replaceAll('\\','/')) ?? []
      return used(disks.reduce((sum, d) => sum + d.totalBytes, 0), disks.reduce((sum, d) => sum + d.totalBytes - d.usedBytes, 0))
    }
    case 'network': {
      const rates = metrics.networks?.value?.filter(n => !widget.source || n.name === widget.source) ?? []
      const paired = rates.filter(n => n.receiveBytesPerSecond.value != null && n.sendBytesPerSecond.value != null)
      return paired.length ? '↓ ' + bytes(paired.reduce((sum, n) => sum + n.receiveBytesPerSecond.value!, 0)) +
        '/s · ↑ ' + bytes(paired.reduce((sum, n) => sum + n.sendBytesPerSecond.value!, 0)) + '/s' : null
    }
    case 'battery': {
      const battery = metrics.batteries?.value?.find(b => b.percentage.value != null)
      return battery ? percent(battery.percentage.value!) + (battery.charging ? ' · Charging' : '') : null
    }
    default: {
      const category = registry[widget.type].capability
      const sensor = metrics.hardwareSensors?.value?.sensors.find(s => s.category === category &&
        (!widget.source || s.id === widget.source) && s.availability === 'available' && s.value != null)
      return sensor ? sensor.value!.toFixed(1) + ' ' + sensor.unit : null
    }
  }
}

function Unavailable({ message = 'Unavailable' }: { message?: string }) {
  const t = useT()
  return <small>{t(message)}</small>
}

function Reading({ widget }: { widget: Widget }) {
  const t = useT()
  const ready = useControlAccess('FULL_CONTROL')
  const value = useQuery<MetricsState, Error, { reading: string | null; stale: boolean }>({
    queryKey: ['metrics'], enabled: false,
    select: data => ({ reading: metricValue(widget, data.snapshot), stale: data.stale }),
  }).data
  const latest = useRef(value?.reading)
  const [sample, setSample] = useState(value?.reading)
  useEffect(() => { latest.current = value?.reading }, [value?.reading])
  useEffect(() => {
    if (!widget.refreshMs) return
    const timer = setInterval(() => { if (!document.hidden) setSample(latest.current) }, widget.refreshMs)
    return () => clearInterval(timer)
  }, [widget.refreshMs])
  const reading = value?.reading == null ? null : widget.refreshMs ? sample ?? value.reading : value.reading
  return reading == null ? <Unavailable/> : <><strong>{reading}</strong>{(!ready || value?.stale) && <small>{t("Last sample · stale")}</small>}</>
}

function Clock({ interval }: { interval: number }) {
  const [time, setTime] = useState(() => new Date())
  useEffect(() => {
    const update = () => { if (!document.hidden) setTime(new Date()) }
    const timer = setInterval(update, interval)
    document.addEventListener('visibilitychange', update)
    return () => { clearInterval(timer); document.removeEventListener('visibilitychange', update) }
  }, [interval])
  return <time dateTime={time.toISOString()}><strong>{time.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</strong></time>
}

function Connection({ latency }: { latency: boolean }) {
  const t = useT()
  const state = useConnection(s => s.state)
  const rtt = useConnection(s => s.rttMs)
  const connected = state === 'CONNECTED_USB' || state === 'CONNECTED_WIFI' || state === 'CONNECTED_BROWSER'
  return <strong>{latency ? !connected || rtt == null ? t("Unavailable") : rtt + t(" ms") :
    state === 'CONNECTED_USB' ? t("USB") : state === 'CONNECTED_WIFI' ? t("Wi-Fi") : state === 'CONNECTED_BROWSER' ?
      t("Browser") : state === 'SWITCHING' ? t("Switching") : t("Offline")}</strong>
}

function ProcessReading({ widget }: { widget: Widget }) {
  const t = useT()
  const token = useSession(s => s.token)
  const ready = useControlAccess()
  const query = useQuery({ queryKey: ['processes'], enabled: ready, refetchInterval: widget.refreshMs ?? 5000,
    queryFn: ({ signal }) => request<{ id: string; name: string; state: string; health: string }[]>('processes', token, signal) })
  const data = query.data?.find(row => row.id === widget.source)
  return data && ready ? <><strong>{widget.type === 'process' ? data.state : data.health}</strong><small>{data.name}</small></>
    : <Unavailable message={widget.source ? t("Process unavailable") : t("Configure a managed process ID")}/>
}

function Command({ widget }: { widget: Widget }) {
  const t = useT()
  const token = useSession(s => s.token)
  const ready = useControlAccess()
  const isApp = widget.type === 'app' || widget.type === 'website'
  const key = isApp ? 'apps' : widget.type === 'macro' ? 'macros' : 'workspaces'
  const generation = useConnection(s => s.generation)
  const [executionId, setExecutionId] = useState<string>()
  const catalog = useQuery({ queryKey: [key, generation], enabled: ready,
    queryFn: ({ signal }) => request<{ id: string; name: string; enabled?: boolean; kind?: string }[]>(key, token, signal) })
  const items = catalog.data?.filter(item => item.enabled !== false && (!widget.source || item.id === widget.source) &&
    (!isApp || item.kind === (widget.type === 'app' ? 'application' : 'website'))) ?? []
  const status = useQuery({ queryKey: ['execution', generation, executionId], enabled: ready && !!executionId,
    queryFn: ({ signal }) => request<{ state: string; id: string }>('executions/' + executionId, token, signal),
    placeholderData: previous => previous?.id === executionId ? previous : undefined,
    refetchInterval: query => !query.state.data || ['PENDING', 'RUNNING'].includes(query.state.data.state) ? 1500 : false })
  const action = useMutation({
    mutationFn: (id: string) => {
      if (!ready || useConnection.getState().generation !== generation) return Promise.reject(new Error('Connection changed'))
      if (isApp) return api.launch(id, token)
      const execution = crypto.randomUUID()
      setExecutionId(execution)
      const path = key + '/' + encodeURIComponent(id) + (widget.type === 'macro' ? '/execute' : '/activate')
      return request(path, token, undefined, 'POST', undefined, execution)
    },
  })
  if (!items.length && !executionId) return <Unavailable message={widget.source || widget.type === 'workspace' ?
    t("Approved target unavailable") : t("Configure an approved target ID")}/>
  return <>
    {(widget.source || widget.type === 'workspace') && items.map(item => <button key={item.id} disabled={!ready || action.isPending}
      onClick={() => {
        if (isApp || window.confirm(t('Run {0} on the PC?', item.name))) { feedback(); action.mutate(item.id) }
      }}>{item.name}</button>)}
    {!widget.source && widget.type !== 'workspace' && <Unavailable message={t("Configure an approved target ID")}/>}
    {executionId && <><small>{status.data?.state ?? t("Awaiting execution status")}</small>
      <Link to={(widget.type === 'macro' ? '/macros' : '/workspace') + '?execution=' + executionId}>{t("Execution details")}</Link></>}
    {action.isError && <small role="alert">{executionId ? t("Result unconfirmed. Check execution status.") : action.error.message}</small>}
  </>
}

type Change = () => Promise<unknown>

function HardwareWidget({ widget }: { widget: Widget }) {
  const t = useT()
  const token = useSession(s => s.token)
  const ready = useControlAccess()
  const generation = useConnection(s => s.generation)
  const cache = useQueryClient()
  const interval = widget.refreshMs ?? 4000
  const audio = useQuery({ queryKey: ['audio'], enabled: ready && widget.type === 'volume', refetchInterval: ready && widget.type === 'volume' ? interval : false,
    queryFn: ({ signal }) => api.audio(token, signal) })
  const sessions = useQuery({ queryKey: ['audio-sessions'], enabled: ready && widget.type === 'appVolume', refetchInterval: ready && widget.type === 'appVolume' ? interval : false,
    queryFn: ({ signal }) => api.audioSessions(token, signal) })
  const displays = useQuery({ queryKey: ['displays'], enabled: ready && widget.type === 'brightness', refetchInterval: ready && widget.type === 'brightness' ? interval : false,
    queryFn: ({ signal }) => api.displays(token, signal) })
  const mic = useQuery({ queryKey: ['microphone'], enabled: ready && widget.type === 'microphone', refetchInterval: ready && widget.type === 'microphone' ? interval : false,
    queryFn: ({ signal }) => api.microphone(token, signal) })
  const performance = useQuery({ queryKey: ['performance'], enabled: ready && widget.type === 'performance', refetchInterval: ready && widget.type === 'performance' ? interval : false,
    queryFn: ({ signal }) => api.performance(token, signal) })
  const media = useQuery({ queryKey: ['media'], enabled: ready && widget.type === 'media', refetchInterval: ready && widget.type === 'media' ? interval : false,
    queryFn: ({ signal }) => api.media(token, signal) })
  const action = useMutation({ mutationFn: (change: Change) => {
    if (!ready || useConnection.getState().generation !== generation) return Promise.reject(new Error('Connection changed'))
    feedback()
    return change()
  }, onSettled: () => {
    const keys: Partial<Record<Kind, string>> = { volume: 'audio', appVolume: 'audio-sessions', brightness: 'displays',
      microphone: 'microphone', performance: 'performance', media: 'media' }
    const key = keys[widget.type]
    if (key) void cache.invalidateQueries({ queryKey: [key] })
  } })
  const busy = !ready || action.isPending
  const volume = audio.data?.volume
  const session = sessions.data?.capability.available ? sessions.data.sessions.find(item => !widget.source || item.id === widget.source) : undefined
  const display = displays.data?.find(item => (!widget.source || item.id === widget.source) && item.writable && item.brightness !== null)
  const muted = mic.data?.muted
  const profiles = performance.data?.capability.available ? performance.data.supportedProfiles : []
  const result = action.data
  const sent = typeof result === 'object' && result !== null && 'confirmed' in result && result.confirmed === false
  let control
  switch (widget.type) {
    case 'volume': control = volume == null ? null : <Slider key={generation} label={t("Master volume")} value={volume} min={0} busy={busy}
      send={value => action.mutate(() => api.setVolume(value, token))}/>; break
    case 'appVolume': control = !session ? null : <Slider key={generation + session.id} label={session.displayName} value={session.volume} min={0} busy={busy}
      send={value => action.mutate(() => api.setSessionVolume(session.id, value, token))}/>; break
    case 'brightness': control = !display ? null : <Slider key={generation + display.id} label={display.name ?? t("Display brightness")}
      value={display.brightness!} min={display.minimum} busy={busy} send={value => action.mutate(() => api.setBrightness(display.id, value, token))}/>; break
    case 'microphone': control = !mic.data?.capability.available || muted == null ? null :
      <button disabled={busy} aria-pressed={muted} onClick={() => action.mutate(() => api.setMicrophoneMute(!muted, token))}>{muted ? t("Unmute") : t("Mute")}</button>; break
    case 'performance': control = profiles.length ? profiles.map(profile => <button key={profile} disabled={busy}
      aria-pressed={profile === performance.data?.activeProfile} onClick={() => {
        if (window.confirm(t('Send the {0} performance profile?', profile))) action.mutate(() => api.setPerformance(profile, token))
      }}>{profile}</button>) : null; break
    case 'media': control = media.data?.capability.available ? (['previous', 'play-pause', 'next'] as const).map(command =>
      <button key={command} disabled={busy} onClick={() => action.mutate(() => api.mediaCommand(command, token))}>{command}</button>) : null; break
  }
  return <>{ready && control ? control : <Unavailable message={ready ? t("Hardware capability unavailable") : t("Connect to control Windows")}/>}
    {sent && <small>{t("Command sent · unconfirmed")}</small>}
    {action.isError && <small role="alert">{action.error.message}</small>}</>
}

export const WidgetContent = memo(function WidgetContent({ widget }: { widget: Widget }) {
  if (metricKinds.includes(widget.type)) return <Reading widget={widget}/>
  switch (widget.type) {
    case 'clock': return <Clock interval={widget.refreshMs ?? 5000}/>
    case 'connection': case 'latency': return <Connection latency={widget.type === 'latency'}/>
    case 'process': case 'service': return <ProcessReading widget={widget}/>
    case 'app': case 'website': case 'macro': case 'workspace': return <Command widget={widget}/>
    default: return <HardwareWidget widget={widget}/>
  }
})
