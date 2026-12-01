import { useEffect, useRef, useState } from 'react'
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query'
import { Volume2, Sun, Mic } from 'lucide-react'
import { api } from '../api'
import { DisabledControl } from '../components/Panels'
import { useSession } from './session'
import { useControlAccess } from './connectivity/useControlAccess'

type Change =
  | { kind: 'volume'; value: number }
  | { kind: 'mute'; value: boolean }
  | { kind: 'session'; id: string; value: number }
  | { kind: 'microphone'; value: boolean }
  | { kind: 'brightness'; id: string; value: number }

export function Slider({ label, value, min, send, busy }: { label: string; value: number; min: number; send: (n: number) => void; busy: boolean }) {
  const [draft, setDraft] = useState<number | null>(null)
  const timer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined)
  useEffect(() => () => clearTimeout(timer.current), [])
  return <label className="block py-3"><strong>{label}</strong> · {value}%{draft !== null && <small> · Requested {draft}%</small>}
    <input className="block min-h-11 w-full accent-blue-400" type="range" min={min} max={100} aria-label={label}
      value={draft ?? value} disabled={busy} onChange={e => {
        const next = Number(e.target.value)
        clearTimeout(timer.current)
        setDraft(next)
        timer.current = setTimeout(() => { setDraft(null); send(next) }, 350)
      }}/></label>
}
export function Hardware({ compact }: { compact: boolean }) {
  const token = useSession(s => s.token)
  const canControl = useControlAccess()
  const cache = useQueryClient()
  const audio = useQuery({ queryKey: ['audio'], enabled: !!token, refetchInterval: 2000,
    queryFn: ({ signal }) => api.audio(token, signal) })
  const displays = useQuery({ queryKey: ['displays'], enabled: !!token, refetchInterval: 3000,
    queryFn: ({ signal }) => api.displays(token, signal) })
  const sessions = useQuery({ queryKey: ['audio-sessions'], enabled: !!token, refetchInterval: 2500,
    queryFn: ({ signal }) => api.audioSessions(token, signal) })
  const microphone = useQuery({ queryKey: ['microphone'], enabled: !!token, refetchInterval: 2500,
    queryFn: ({ signal }) => api.microphone(token, signal) })
  const write = useMutation<unknown, Error, Change>({ mutationFn: change =>
    change.kind === 'volume' ? api.setVolume(change.value, token) :
      change.kind === 'mute' ? api.setMute(change.value, token) :
        change.kind === 'session' ? api.setSessionVolume(change.id, change.value, token) :
          change.kind === 'microphone' ? api.setMicrophoneMute(change.value, token) :
            api.setBrightness(change.id, change.value, token),
    onSettled: async (_, __, { kind }) => {
      const key = kind === 'brightness' ? 'displays' : kind === 'session' ? 'audio-sessions' : kind === 'microphone' ? 'microphone' : 'audio'
      await cache.invalidateQueries({ queryKey: [key] })
    } })
  const a = audio.isError ? undefined : audio.data
  const panels = displays.isError ? undefined : displays.data
  const absent = !token ? 'Device access required' : !canControl ? 'Waiting for an authenticated connection' : 'Hardware unavailable'
  return <>
    {a?.volume != null ? <><small>{a.devices.find(d => d.id === a.defaultId)?.name}</small>
      <Slider key={a.defaultId} label="Master volume" value={a.volume} min={0} busy={write.isPending || !canControl}
        send={volume => write.mutate({ kind: 'volume', value: volume })}/>
      {a.muted !== null && <button className="min-h-11 px-3" disabled={write.isPending || !canControl} aria-pressed={a.muted}
        onClick={() => write.mutate({ kind: 'mute', value: !a.muted })}>{a.muted ? 'Unmute' : 'Mute'}</button>}
    </> : <DisabledControl icon={Volume2} title="Master volume" detail={audio.error?.message ?? absent}/>}
    {!compact && a?.devices.map(d => <div key={d.id} className="detail">{d.name}{d.id === a.defaultId && <small>Default playback</small>}</div>)}
    {!compact && <section className="detail-group"><strong>Application audio</strong>
      {sessions.data?.capability.available ? sessions.data.sessions.length ? sessions.data.sessions.map(session =>
        <div className="detail" key={session.id}><small>{session.displayName} · {session.processName}</small>
          <Slider label={`Volume · ${session.displayName}`} value={session.volume} min={0} busy={write.isPending || !canControl}
            send={value => write.mutate({ kind: 'session', id: session.id, value })}/></div>) : <small>No active playback sessions</small> :
        <small>{sessions.data?.capability.reason ?? sessions.error?.message ?? absent}</small>}
    </section>}
    {!compact && (microphone.data?.capability.available && microphone.data.muted !== null ?
      <div className="detail"><Mic size={17}/><span>{microphone.data.defaultDevice?.name ?? 'Default microphone'}</span>
        <button className="min-h-11 px-3" disabled={write.isPending || !canControl} aria-pressed={microphone.data.muted}
          onClick={() => write.mutate({ kind: 'microphone', value: !microphone.data!.muted })}>
          {microphone.data.muted ? 'Unmute microphone' : 'Mute microphone'}</button></div> :
      <DisabledControl icon={Mic} title="Microphone mute" detail={microphone.data?.capability.reason ?? microphone.error?.message ?? absent}/>)}
    {panels?.length ? panels.map(p => p.writable && p.brightness !== null ?
      <Slider key={p.id} label={`${p.kind === 'external' ? 'External' : 'Internal'} display brightness · ${p.name ?? p.id}`} value={p.brightness} min={p.minimum} busy={write.isPending || !canControl}
        send={brightness => write.mutate({ kind: 'brightness', id: p.id, value: brightness })}/> :
      <DisabledControl key={p.id} icon={Sun} title={`${p.kind === 'external' ? 'External' : 'Internal'} display brightness · ${p.name ?? p.id}`} detail={p.reason ?? (p.brightness == null ? 'Unsupported' : p.brightness + '% · Read only')}/>) :
      <DisabledControl icon={Sun} title="Display brightness" detail={displays.error?.message ?? absent}/>}
    {write.isPending && <small role="status">Checking device state…</small>}
    {write.isError && <p role="alert">Change unconfirmed. {write.error.message}</p>}
  </>
}
