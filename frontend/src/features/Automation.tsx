import { useT } from '../i18n'
import { useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useSearchParams } from 'react-router-dom'
import { ApiError, request } from '../api'
import { useConnection } from './connectivity/transport'
import { useControlAccess } from './connectivity/useControlAccess'
import { useSession } from './session'

const actions = {
  LAUNCH_APP: ['targetId'], OPEN_URL: ['targetId'], SET_VOLUME: ['value'],
  SET_APP_VOLUME: ['targetId', 'value'], SET_BRIGHTNESS: ['targetId', 'value'],
  SET_MICROPHONE_MUTE: ['muted'], SET_PERFORMANCE_PROFILE: ['profile'],
  MEDIA_PLAY_PAUSE: [], MEDIA_NEXT: [], MEDIA_PREVIOUS: [], DELAY: ['milliseconds'],
  START_MANAGED_PROCESS: ['targetId'], STOP_MANAGED_PROCESS: ['targetId'], CHECK_SERVICE_HEALTH: ['targetId'],
} as const
type Action = keyof typeof actions
type Step = { id: string; type: Action; parameters: Record<string, string | number | boolean>; timeoutMs: number; continueOnError: boolean }
type Definition = { id: string; name: string; timeoutMs: number; steps: Step[] }
type Execution = { id: string; targetId: string; state: string; message: string; totalSteps: number; currentStep: number; progress: number; results: { id: string; status: string; message: string }[] }
type Process = { id: string; name: string; state: string; healthConfigured: boolean; health: string; output: string | null }

const active = (state?: string) => state === 'PENDING' || state === 'RUNNING'
const step = (): Step => ({
  id: 'step-' + crypto.randomUUID().slice(0, 8), type: 'DELAY', parameters: { milliseconds: 250 },
  timeoutMs: 5000, continueOnError: false,
})

function defaults(type: Action): Step['parameters'] {
  return Object.fromEntries(actions[type].map(field => [field,
    field === 'value' ? 50 : field === 'milliseconds' ? 250 : field === 'muted' ? false : field === 'profile' ? 'balanced' : '',
  ]))
}

export function Automation({ workspace = false }: { workspace?: boolean }) {
  const t = useT()
  const token = useSession(s => s.token)
  const generation = useConnection(s => s.generation)
  const ready = useControlAccess('FULL_CONTROL')
  const cache = useQueryClient()
  const [search, setSearch] = useSearchParams()
  const id = search.get('execution')
  const [draft, edit] = useState<{ value: Definition; existing: boolean }>()
  const [issue, setIssue] = useState('')
  const key = workspace ? 'workspaces' : 'macros'
  const catalog = useQuery({ queryKey: [key, generation], enabled: ready, queryFn: ({ signal }) => request<Definition[]>(key, token, signal) })
  const history = useQuery({ queryKey: ['executions', generation], enabled: ready,
    queryFn: ({ signal }) => request<Execution[]>('executions', token, signal), refetchInterval: ready ? 2000 : false })
  const selected = useQuery({ queryKey: ['execution', generation, id], enabled: ready && !!id,
    queryFn: ({ signal }) => request<Execution>('executions/' + encodeURIComponent(id!), token, signal),
    placeholderData: previous => previous?.id === id ? previous : undefined,
    refetchInterval: query => ready && (!query.state.data || active(query.state.data.state)) ? 750 : false })
  const processes = useQuery({ queryKey: ['processes', generation], enabled: ready && workspace,
    queryFn: ({ signal }) => request<Process[]>('processes', token, signal), refetchInterval: ready && workspace ? 3000 : false })
  const known = selected.data ?? history.data?.find(run => run.id === id)
  const write = useMutation({
    mutationFn: ({ path, method, body, executionKey }: { path: string; method: string; body?: Definition; executionKey?: string }) =>
      request(path, token, undefined, method, body, executionKey),
    onSuccess: () => setIssue(''),
    onError: (error, variables) => setIssue(variables.executionKey && (!(error instanceof ApiError) || error.status >= 500)
      ? 'The server may have accepted this request. Check the execution ID before issuing another command.' : error.message),
    onSettled: () => {
      void cache.invalidateQueries({ queryKey: [key] })
      void cache.invalidateQueries({ queryKey: ['executions'] })
      void cache.invalidateQueries({ queryKey: ['execution'] })
      void cache.invalidateQueries({ queryKey: ['processes'] })
    },
  })
  const enabled = ready && !write.isPending
  const send = (path: string, label: string) => {
    if (!enabled || !window.confirm(t(label))) return
    const executionKey = crypto.randomUUID()
    setSearch({ execution: executionKey })
    write.mutate({ path, method: 'POST', executionKey })
  }

  return <div className="automation">
    {!ready && <p className="panel">{t("Connect and authenticate to send commands. Accepted executions continue on the PC.")}</p>}
    <section className="panel">
      <h2>{workspace ? t("Workspace profiles") : t("Macro library")}</h2>
      {ready && catalog.isPending && <p>{t("Loading…")}</p>}
      {catalog.error && <p role="alert">{catalog.error.message}</p>}
      {catalog.data?.length === 0 && <p>{workspace ? t("No local workspace profiles configured.") : t("No macros yet.")}</p>}
      {catalog.data?.map(item => <div className="automation-row" key={item.id}>
        <strong>{item.name}</strong><small>{item.steps.length}{t(" steps")}</small>
        <button disabled={!enabled} onClick={() => send(key + '/' + item.id + (workspace ? '/activate' : '/execute'), t('Run {0} on the PC?', item.name))}>{t("Run")}</button>
        {!workspace && <><button disabled={!enabled} onClick={() => edit({ value: item, existing: true })}>{t("Edit")}</button>
          <button disabled={!enabled} onClick={() => { if (window.confirm(t('Delete {0}?', item.name))) write.mutate({ path: 'macros/' + item.id, method: 'DELETE' }) }}>{t("Delete")}</button></>}
      </div>)}
      {!workspace && <button disabled={!enabled} onClick={() => edit({ value: { id: '', name: '', timeoutMs: 60000, steps: [step()] }, existing: false })}>{t("New macro")}</button>}
    </section>
    {draft && <Editor draft={draft} update={value => edit({ ...draft, value })} close={() => edit(undefined)} enabled={enabled}
      save={() => write.mutate({ path: 'macros' + (draft.existing ? '/' + draft.value.id : ''), method: draft.existing ? 'PUT' : 'POST', body: draft.value },
        { onSuccess: () => edit(undefined) })}/>}
    {workspace && <section className="panel"><h2>{t("Development processes and service health")}</h2>
      {processes.error && <p role="alert">{processes.error.message}</p>}
      {ready && processes.isPending && <p>{t("Loading processes…")}</p>}
      {processes.data?.length === 0 && <p>{t("No approved processes configured.")}</p>}
      {processes.data?.map(process => <div className="automation-row" key={process.id}>
        <strong>{process.name}</strong><span>{process.state}</span><small>{process.health}</small>
        {(['start', 'stop', 'health'] as const).map(operation => <button key={operation}
          disabled={!enabled || (operation === 'stop' && process.state !== 'RUNNING') || (operation === 'health' && !process.healthConfigured)
            || (operation === 'start' && ['RUNNING', 'UNKNOWN'].includes(process.state))}
          onClick={() => send('processes/' + process.id + '/' + operation, operation + ' ' + process.name + '?')}>{operation}</button>)}
        {process.output && <pre>{process.output}</pre>}
      </div>)}
    </section>}
    <section className="panel"><h2>{t("Execution progress")}</h2>
      {id && <p className="execution-id">{id}</p>}
      {known ? <><p>{known.targetId} · {known.state}{t(" · step ")}{known.currentStep}/{known.totalSteps}</p>
        <progress value={known.progress} max={100} aria-label={t("Execution progress")}/><p>{known.progress}% · {known.message}</p>
        <ol>{known.results.map(result => <li key={result.id}>{result.id}: {result.status} · {result.message}</li>)}</ol>
        {active(known.state) && <button disabled={!enabled} onClick={() => write.mutate({ path: 'executions/' + known.id + '/cancel', method: 'POST' })}>{t("Cancel execution")}</button>}
      </> : <p>{id ? t("Waiting for execution status.") : t("Select a run from the execution history.")}</p>}
      {selected.error && <p role="alert">{t("Execution status unavailable. ")}<button disabled={!ready} onClick={() => void selected.refetch()}>{t("Check status")}</button></p>}
      {issue && <p role="alert">{issue}</p>}
    </section>
    <section className="panel"><h2>{t("Execution history")}</h2>
      {history.error && <p role="alert">{history.error.message}</p>}
      {history.data?.length === 0 && <p>{t("No executions recorded.")}</p>}
      {history.data?.map(run => <div key={run.id}><button aria-pressed={id === run.id}
        onClick={() => setSearch({ execution: run.id })}>{run.targetId} · {run.state}</button></div>)}
    </section>
  </div>
}

function Editor({ draft, update, close, enabled, save }: {
  draft: { value: Definition; existing: boolean }; update: (value: Definition) => void
  close: () => void; enabled: boolean; save: () => void
}) {
  const t = useT()
  const value = draft.value
  function revise(index: number, next: Step) {
    update({ ...value, steps: value.steps.map((item, position) => position === index ? next : item) })
  }
  function move(index: number, offset: number) {
    const steps = [...value.steps]
    const [item] = steps.splice(index, 1)
    if (item) steps.splice(index + offset, 0, item)
    update({ ...value, steps })
  }
  return <form className="panel automation-editor" onSubmit={event => { event.preventDefault(); if (enabled) save() }}>
    <h2>{draft.existing ? t("Edit macro") : t("New macro")}</h2>
    <label>{t("Macro ID")}<input required pattern="[a-z0-9][a-z0-9_-]{0,63}" disabled={draft.existing} value={value.id}
      onChange={event => update({ ...value, id: event.target.value })}/></label>
    <label>{t("Name")}<input required maxLength={80} value={value.name} onChange={event => update({ ...value, name: event.target.value })}/></label>
    <label>{t("Execution timeout (ms)")}<input type="number" min={100} max={300000} required value={value.timeoutMs}
      onChange={event => update({ ...value, timeoutMs: Number(event.target.value) })}/></label>
    {value.steps.map((item, index) => <fieldset key={item.id}>
      <legend>{t("Step ")}{index + 1}</legend>
      <label>{t("Action")}<select value={item.type} onChange={event => {
        const type = event.target.value as Action
        revise(index, { ...item, type, parameters: defaults(type) })
      }}>{Object.keys(actions).map(type => <option key={type} value={type}>{type.replaceAll('_', ' ')}</option>)}</select></label>
      {actions[item.type].map(field => {
        const set = (next: string | number | boolean) => revise(index, { ...item, parameters: { ...item.parameters, [field]: next } })
        const current = item.parameters[field]
        if (field === 'muted') return <label key={field}>{t("Mute microphone")}<input type="checkbox" checked={current === true} onChange={e => set(e.target.checked)}/></label>
        if (field === 'profile') return <label key={field}>{t("Profile")}<select value={String(current)} onChange={e => set(e.target.value)}>
          {['silent', 'balanced', 'turbo'].map(profile => <option key={profile}>{profile}</option>)}</select></label>
        if (field === 'targetId') return <label key={field}>{t("Approved target ID")}<input required value={String(current ?? '')} onChange={e => set(e.target.value)}/></label>
        return <label key={field}>{field === 'milliseconds' ? t("Delay (ms)") : t("Percentage")}<input required type="number"
          min={item.type === 'SET_BRIGHTNESS' ? 1 : 0} max={field === 'milliseconds' ? item.timeoutMs : 100}
          value={Number(current)} onChange={e => set(Number(e.target.value))}/></label>
      })}
      <label>{t("Step timeout (ms)")}<input type="number" required min={100} max={30000} value={item.timeoutMs}
        onChange={e => revise(index, { ...item, timeoutMs: Number(e.target.value) })}/></label>
      <label>{t("Continue on error")}<input type="checkbox" checked={item.continueOnError}
        onChange={e => revise(index, { ...item, continueOnError: e.target.checked })}/></label>
      <div className="automation-row"><button type="button" disabled={index === 0} onClick={() => move(index, -1)}>{t("Move up")}</button>
        <button type="button" disabled={index === value.steps.length - 1} onClick={() => move(index, 1)}>{t("Move down")}</button>
        <button type="button" disabled={value.steps.length === 1}
          onClick={() => update({ ...value, steps: value.steps.filter((_, position) => position !== index) })}>{t("Remove")}</button></div>
    </fieldset>)}
    <div className="automation-row"><button type="button" disabled={value.steps.length >= 30} onClick={() => update({ ...value, steps: [...value.steps, step()] })}>{t("Add step")}</button>
      <button disabled={!enabled}>{t("Save macro")}</button><button type="button" onClick={close}>{t("Close")}</button></div>
  </form>
}
