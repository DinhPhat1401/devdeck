import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Music2, Play, SkipBack, SkipForward, Gauge } from 'lucide-react'
import { api, CommandOutcomeUnknownError } from '../api'
import { Hardware } from './Hardware'
import { Heading } from '../components/Panels'
import { useSession } from './session'
import { useControlAccess } from './connectivity/useControlAccess'
import { useState } from 'react'

export function SystemControls({ compact = false }: { compact?: boolean }) {
  return <section className="panel"><Heading title={compact ? 'Quick controls' : 'Hardware controls'}/>
    <Hardware compact={compact}/>
    {!compact && <><PerformanceControls/><CapabilityDetails/></>}
  </section>
}
export function Media() {
  const token = useSession(s => s.token)
  const canControl = useControlAccess()
  const [outcome, setOutcome] = useState<{ id: string; operation: 'media.command' } | null>(null)
  const cache = useQueryClient()
  const state = useQuery({ queryKey: ['media'], enabled: !!token, queryFn: ({ signal }) => api.media(token, signal) })
  const command = useMutation({ mutationFn: (value: 'play-pause' | 'next' | 'previous') => api.mediaCommand(value, token),
    onMutate: () => setOutcome(null),
    onError: error => setOutcome(error instanceof CommandOutcomeUnknownError ? { id: error.commandId, operation: 'media.command' } : null),
    onSettled: () => cache.invalidateQueries({ queryKey: ['media'] }) })
  const commandStatus = useQuery({ queryKey: ['command-status', outcome], enabled: !!outcome,
    queryFn: ({ signal }) => api.commandStatus(outcome!.id, outcome!.operation, token, signal), retry: false })
  const supported = state.data?.capability.available === true
  return <section className="panel"><Heading title="Playback"/>
    <div className="media-state"><Music2 size={36}/><div><strong>{supported ? 'Media keys ready' : 'Media controls unavailable'}</strong>
      <small>{state.data?.capability.reason ?? state.error?.message ?? 'Connect the Agent to detect media keys.'}</small></div></div>
    <div className="transport">{([{ icon: SkipBack, label: 'Previous', action: 'previous' }, { icon: Play, label: 'Play / pause', action: 'play-pause' },
      { icon: SkipForward, label: 'Next', action: 'next' }] as const).map(({ icon: Icon, label, action }) =>
      <button disabled={!supported || !canControl || command.isPending} key={label} aria-label={label} onClick={() => command.mutate(action)}><Icon size={22}/></button>)}</div>
    {command.data && <small role="status">{command.data.message}</small>}
    {command.error && <small role="alert">Command failed: {command.error.message}</small>}
    {outcome && <div className="detail"><span>Command status: {commandStatus.data?.state ?? 'unknown'}</span>
      <button disabled={commandStatus.isFetching} onClick={() => void commandStatus.refetch()}>Check status</button></div>}
  </section>
}

function PerformanceControls() {
  const token = useSession(s => s.token)
  const canControl = useControlAccess('FULL_CONTROL')
  const cache = useQueryClient()
  const state = useQuery({ queryKey: ['performance'], enabled: !!token, queryFn: ({ signal }) => api.performance(token, signal) })
  const change = useMutation({ mutationFn: (profile: string) => api.setPerformance(profile, token),
    onSettled: () => cache.invalidateQueries({ queryKey: ['performance'] }) })
  const supported = state.data?.capability.available === true
  const profiles = ['silent', 'balanced', 'turbo'] as const
  const result = change.data
  if (state.data?.capability.status === "UNSUPPORTED") return null
  return <section className="detail-group"><Heading title="Performance profile"><Gauge size={17}/></Heading>
    <div className="transport">{profiles.map(profile => <button key={profile}
      disabled={!supported || !canControl || !state.data?.supportedProfiles.includes(profile) || change.isPending}
      aria-pressed={state.data?.activeProfile === profile} onClick={() => change.mutate(profile)}>
      {profile[0]!.toUpperCase() + profile.slice(1)}</button>)}</div>
    <small>{state.data?.activeProfile ? `Active: ${state.data.activeProfile}` : 'Active profile cannot currently be confirmed.'}</small>
    {!supported && <small>{state.data?.capability.reason ?? state.error?.message ?? 'Connect Agent and verify the installed G-Helper version.'}</small>}
    {result && <small role="status">{result.message}{result.confirmed ? ' Profile confirmed.' : ' Command sent, profile unconfirmed.'}</small>}
    {change.error && <small role="alert">Command failed: {change.error.message}</small>}
  </section>
}

function CapabilityDetails() {
  const token = useSession(s => s.token)
  const state = useQuery({ queryKey: ['capability-registry'], enabled: !!token,
    queryFn: ({ signal }) => api.capabilityRegistry(token, signal), staleTime: 30_000 })
  return <details><summary>Hardware compatibility and permissions</summary>
    <p>Capabilities describe this computer and current permissions. Missing sensors have no substituted readings.</p>
    <button disabled={state.isFetching || !token} onClick={() => void state.refetch()}>Refresh observations</button>
    {state.isPending && <p>Reading cached capability observations…</p>}
    {state.error && <p role="alert">Capability registry unavailable: {state.error.message}</p>}
    {state.data?.capabilities.map(capability => <div className="detail" key={capability.id}><strong>{capability.id}</strong><span>{capability.status.replaceAll('_', ' ')}</span><small>{capability.reason}</small></div>)}
  </details>
}
