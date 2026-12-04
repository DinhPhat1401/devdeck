import { useT } from '../i18n'
import { useLayoutEffect, useRef, useState } from 'react'
import { Capacitor } from '@capacitor/core'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Volume2, Sun, Mic } from 'lucide-react'
import { api } from '../api'
import { DisabledControl } from '../components/Panels'
import { useSession } from './session'
import { useControlAccess } from './connectivity/useControlAccess'
import { useConnection } from './connectivity/transport'

type Change =
  | { kind: 'volume'; value: number }
  | { kind: 'mute'; value: boolean }
  | { kind: 'session'; id: string; value: number }
  | { kind: 'microphone'; value: boolean }
  | { kind: 'brightness'; id: string; value: number }

type SliderProps = { label: string; value: number; min: number; send: (n: number) => void; busy: boolean; scope?: string }
export function Slider(props: SliderProps) {
  return <SliderInput key={`${props.scope ?? ''}:${props.busy}`} {...props}/>
}
function SliderInput({ label, value, min, send, busy, scope = '' }: SliderProps) {
  const t = useT()
  const [draft, setDraft] = useState<number | null>(null)
  const timer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined)
  const current = useRef({ busy, scope })
  useLayoutEffect(() => {
    current.current = { busy, scope }
    clearTimeout(timer.current)
    return () => clearTimeout(timer.current)
  }, [busy, scope])
  return <label className="block py-3"><strong>{label}</strong> · {value}%{draft !== null && <small>{t(" · Requested ")}{draft}%</small>}
    <input className="block min-h-11 w-full accent-blue-400" type="range" min={min} max={100} aria-label={label}
      value={draft ?? value} disabled={busy} onChange={e => {
        const next = Number(e.target.value)
        clearTimeout(timer.current)
        setDraft(next)
        const scheduledScope = scope
        timer.current = setTimeout(() => {
          setDraft(null)
          if (!current.current.busy && current.current.scope === scheduledScope) send(next)
        }, 350)
      }}/></label>
}
export function Hardware({ compact }: { compact: boolean }) {
  const t = useT()
  const token = useSession(s => s.token)
  const sessionVersion = useSession(s => s.version)
  const generation = useConnection(s => s.generation)
  const scope = `${sessionVersion}:${generation}`
  const canControl = useControlAccess()
  const cache = useQueryClient()
  const audio = useQuery({ queryKey: ['audio'], enabled: !!token && canControl, refetchInterval: 2000,
    queryFn: ({ signal }) => api.audio(token, signal) })
  const displays = useQuery({ queryKey: ['displays'], enabled: !!token && canControl, refetchInterval: 3000,
    queryFn: ({ signal }) => api.displays(token, signal) })
  const sessions = useQuery({ queryKey: ['audio-sessions'], enabled: !!token && canControl, refetchInterval: 2500,
    queryFn: ({ signal }) => api.audioSessions(token, signal) })
  const microphone = useQuery({ queryKey: ['microphone'], enabled: !!token && canControl, refetchInterval: 2500,
    queryFn: ({ signal }) => api.microphone(token, signal) })
  function canDispatch() {
    const connection = useConnection.getState()
    return canControl && useSession.getState().version === sessionVersion && connection.generation === generation &&
      (!Capacitor.isNativePlatform() || (!connection.suspended && connection.authenticated &&
        (connection.state === 'CONNECTED_USB' || connection.state === 'CONNECTED_WIFI')))
  }
  const write = useMutation<unknown, Error, Change>({ mutationFn: change => {
    if (!canDispatch()) throw new Error('The originating connection is no longer ready. Adjust the control again.')
    return change.kind === 'volume' ? api.setVolume(change.value, token) :
      change.kind === 'mute' ? api.setMute(change.value, token) :
        change.kind === 'session' ? api.setSessionVolume(change.id, change.value, token) :
          change.kind === 'microphone' ? api.setMicrophoneMute(change.value, token) :
            api.setBrightness(change.id, change.value, token)
  },
    onSettled: async (_, __, { kind }) => {
      const key = kind === 'brightness' ? 'displays' : kind === 'session' ? 'audio-sessions' : kind === 'microphone' ? 'microphone' : 'audio'
      await cache.invalidateQueries({ queryKey: [key] })
    } })
  function dispatch(change: Change) {
    if (canDispatch()) write.mutate(change)
  }
  const a = audio.isError ? undefined : audio.data
  const panels = displays.isError ? undefined : displays.data
  const absent = t(!token ? 'Device access required' : !canControl ? 'Waiting for an authenticated connection' : 'Hardware unavailable')
  return <>
    {a?.volume != null ? <><small>{a.devices.find(d => d.id === a.defaultId)?.name}</small>
      <Slider key={`${scope}:${a.defaultId}:${canControl}`} label={t("Master volume")} value={a.volume} min={0} busy={write.isPending || !canControl}
        scope={scope} send={volume => dispatch({ kind: 'volume', value: volume })}/>
      {a.muted !== null && <button className="min-h-11 px-3" disabled={write.isPending || !canControl} aria-pressed={a.muted}
        onClick={() => dispatch({ kind: 'mute', value: !a.muted })}>{a.muted ? t("Unmute") : t("Mute")}</button>}
    </> : <DisabledControl icon={Volume2} title={t("Master volume")} detail={audio.error?.message ?? absent}/>}
    {!compact && a?.devices.map(d => <div key={d.id} className="detail">{d.name}{d.id === a.defaultId && <small>{t("Default playback")}</small>}</div>)}
    {!compact && <section className="detail-group"><strong>{t("Application audio")}</strong>
      {sessions.data?.capability.available ? sessions.data.sessions.length ? sessions.data.sessions.map(session =>
        <div className="detail" key={session.id}><small>{session.displayName} · {session.processName}</small>
          <Slider key={`${scope}:${session.id}:${canControl}`} scope={scope} label={t('Volume · {0}', session.displayName)} value={session.volume} min={0} busy={write.isPending || !canControl}
            send={value => dispatch({ kind: 'session', id: session.id, value })}/></div>) : <small>{t("No active playback sessions")}</small> :
        <small>{sessions.data?.capability.reason ?? sessions.error?.message ?? absent}</small>}
    </section>}
    {!compact && (microphone.data?.capability.available && microphone.data.muted !== null ?
      <div className="detail"><Mic size={17}/><span>{microphone.data.defaultDevice?.name ?? t("Default microphone")}</span>
        <button className="min-h-11 px-3" disabled={write.isPending || !canControl} aria-pressed={microphone.data.muted}
          onClick={() => dispatch({ kind: 'microphone', value: !microphone.data!.muted })}>
          {microphone.data.muted ? t("Unmute microphone") : t("Mute microphone")}</button></div> :
      <DisabledControl icon={Mic} title={t("Microphone mute")} detail={microphone.data?.capability.reason ?? microphone.error?.message ?? absent}/>)}
    {panels?.length ? panels.map(p => p.writable && p.brightness !== null ?
      <Slider key={`${scope}:${p.id}:${canControl}`} scope={scope} label={t(p.kind === 'external' ? 'External display brightness · {0}' : 'Internal display brightness · {0}', p.name ?? p.id)} value={p.brightness} min={p.minimum} busy={write.isPending || !canControl}
        send={brightness => dispatch({ kind: 'brightness', id: p.id, value: brightness })}/> :
      <DisabledControl key={p.id} icon={Sun} title={t(p.kind === 'external' ? 'External display brightness · {0}' : 'Internal display brightness · {0}', p.name ?? p.id)} detail={p.reason ?? (p.brightness == null ? t('Unsupported') : p.brightness + '% · ' + t('Read only'))}/>) :
      <DisabledControl icon={Sun} title={t("Display brightness")} detail={displays.error?.message ?? absent}/>}
    {write.isPending && <small role="status">{t("Checking device state…")}</small>}
    {write.isError && <p role="alert">{t("Change unconfirmed. ")}{write.error.message}</p>}
  </>
}
