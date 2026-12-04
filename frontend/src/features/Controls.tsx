import { useT } from '../i18n'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Music2, Play, SkipBack, SkipForward, Gauge } from 'lucide-react'
import { api, CommandOutcomeUnknownError } from '../api'
import { Hardware } from './Hardware'
import { Heading } from '../components/Panels'
import { useSession } from './session'
import { useControlAccess } from './connectivity/useControlAccess'
import { useState } from 'react'

export function SystemControls({ compact = false }: { compact?: boolean }) {
  const t = useT()
  return <section className="panel"><Heading title={compact ? t("Quick controls") : t("Hardware controls")}/>
    <Hardware compact={compact}/>
    {!compact && <><PerformanceControls/><CapabilityDetails/></>}
  </section>
}
export function Media() {
  const t = useT()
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
  return <section className="panel"><Heading title={t("Playback")}/>
    <div className="media-state"><Music2 size={36}/><div><strong>{supported ? t("Media keys ready") : t("Media controls unavailable")}</strong>
      <small>{state.data?.capability.reason ?? state.error?.message ?? t("Connect the Agent to detect media keys.")}</small></div></div>
    <div className="transport">{([{ icon: SkipBack, label: 'Previous', action: 'previous' }, { icon: Play, label: 'Play / pause', action: 'play-pause' },
      { icon: SkipForward, label: 'Next', action: 'next' }] as const).map(({ icon: Icon, label, action }) =>
      <button disabled={!supported || !canControl || command.isPending} key={label} aria-label={t(label)} onClick={() => command.mutate(action)}><Icon size={22}/></button>)}</div>
    {command.data && <small role="status">{command.data.message}</small>}
    {command.error && <small role="alert">{t("Command failed: ")}{command.error.message}</small>}
    {outcome && <div className="detail"><span>{t("Command status: ")}{commandStatus.data?.state ?? t("unknown")}</span>
      <button disabled={commandStatus.isFetching} onClick={() => void commandStatus.refetch()}>{t("Check status")}</button></div>}
  </section>
}

function PerformanceControls() {
  const t = useT()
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
  return <section className="detail-group"><Heading title={t("Performance profile")}><Gauge size={17}/></Heading>
    <div className="transport">{profiles.map(profile => <button key={profile}
      disabled={!supported || !canControl || !state.data?.supportedProfiles.includes(profile) || change.isPending}
      aria-pressed={state.data?.activeProfile === profile} onClick={() => change.mutate(profile)}>
      {profile[0]!.toUpperCase() + profile.slice(1)}</button>)}</div>
    <small>{state.data?.activeProfile ? t('Active: {0}', state.data.activeProfile) : t("Active profile cannot currently be confirmed.")}</small>
    {!supported && <small>{state.data?.capability.reason ?? state.error?.message ?? t("Connect Agent and verify the installed G-Helper version.")}</small>}
    {result && <small role="status">{result.message}{result.confirmed ? t(" Profile confirmed.") : t(" Command sent, profile unconfirmed.")}</small>}
    {change.error && <small role="alert">{t("Command failed: ")}{change.error.message}</small>}
  </section>
}

function CapabilityDetails() {
  const t = useT()
  const token = useSession(s => s.token)
  const state = useQuery({ queryKey: ['capability-registry'], enabled: !!token,
    queryFn: ({ signal }) => api.capabilityRegistry(token, signal), staleTime: 30_000 })
  return <details><summary>{t("Hardware compatibility and permissions")}</summary>
    <p>{t("Capabilities describe this computer and current permissions. Missing sensors have no substituted readings.")}</p>
    <button disabled={state.isFetching || !token} onClick={() => void state.refetch()}>{t("Refresh observations")}</button>
    {state.isPending && <p>{t("Reading cached capability observations…")}</p>}
    {state.error && <p role="alert">{t("Capability registry unavailable: ")}{state.error.message}</p>}
    {state.data?.capabilities.map(capability => <div className="detail" key={capability.id}><strong>{capability.id}</strong><span>{capability.status.replaceAll('_', ' ')}</span><small>{capability.reason}</small></div>)}
  </details>
}
