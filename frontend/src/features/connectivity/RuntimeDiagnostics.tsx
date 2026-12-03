import { useQuery } from '@tanstack/react-query'
import { request } from '../../api'
import { useSession } from '../session'
import { useControlAccess } from './useControlAccess'
import { useConnection } from './transport'
import { DiagnosticsBenchmark } from './DiagnosticsBenchmark'

type Runtime = {
  resource: { mode: string; preference: string; authenticatedClients: number; subscriptions: number }
  samples: number; skippedSchedulerTicks: number; lastSample: string | null; activeMs: number; ecoMs: number
  reportedSensors: number | null; unavailableSensors: number | null
  heapUsedBytes: number; heapCommittedBytes: number; javaThreads: number; uptimeMs: number; garbageCollections: number
  backendPid: number; backendCpuPercentOfMachine?: number | null
  agent: { gpuPolicy: string; power: string } | null
  agentRuntime: { pid: number; threads: number; uptimeMs: number; cpuPercentOfMachine: number | null;
    workingSetBytes: number; privateBytes: number } | null
}
const mib = (value?: number | null) => value == null ? 'Unavailable' : (value / 1048576).toFixed(1) + ' MiB'
const cpu = (value?: number | null) => value == null ? 'Unavailable' : value.toFixed(2) + '%'
export function RuntimeDiagnostics() {
  const token = useSession(s => s.token)
  const ready = useControlAccess('FULL_CONTROL')
  const connection = useConnection()
  const query = useQuery({
    queryKey: ['runtime-diagnostics', connection.generation], enabled: ready,
    queryFn: ({ signal }) => request<Runtime>('system/diagnostics', token, signal),
    refetchInterval: ready ? 10000 : false,
  })
  const data = query.data
  const agent = data?.agentRuntime
  return <section className="panel settings connection-settings">
    <h2>DEVDECK Host · 1.8.5 RC</h2>
    <dl className="deck-diagnostics connection-grid">
      <div><dt>Backend</dt><dd>{data ? 'Available' : 'Unavailable'}</dd></div>
      <div><dt>Windows Agent</dt><dd>{agent ? 'Available' : 'Unavailable'}</dd></div>
      <div><dt>Transport / preference</dt><dd>{connection.activeTransport ?? 'Offline'} / {connection.preference}</dd></div>
      <div><dt>USB / Wi-Fi route</dt><dd>{connection.usbReady ? 'Verified' : 'Unavailable'} / {connection.wifiReady ? 'Verified' : 'Unavailable'}</dd></div>
      <div><dt>Last successful contact</dt><dd>{connection.lastSuccessAt ?? 'Unavailable'}</dd></div>
      <div><dt>Last transport switch</dt><dd>{connection.lastSwitchReason ?? 'Unavailable'}</dd></div>
      <div><dt>Reconnections</dt><dd>{connection.reconnectCount}</dd></div>
      <div><dt>Request RTT</dt><dd>{connection.rttMs == null ? 'Unavailable' : connection.rttMs + ' ms'}</dd></div>
      <div><dt>Monitoring</dt><dd>{data ? data.resource.mode + ' / ' + data.resource.preference : 'Unavailable'}</dd></div>
      <div><dt>Authenticated leases / SSE</dt><dd>{data ? data.resource.authenticatedClients + ' / ' + data.resource.subscriptions : 'Unavailable'}</dd></div>
      <div><dt>Active / ECO cadence</dt><dd>{data ? data.activeMs + ' / ' + data.ecoMs + ' ms' : 'Unavailable'}</dd></div>
      <div><dt>Last sample</dt><dd>{data?.lastSample ?? 'Unavailable'}</dd></div>
      <div><dt>Samples / skipped ticks</dt><dd>{data ? data.samples + ' / ' + data.skippedSchedulerTicks : 'Unavailable'}</dd></div>
      <div><dt>Sensors / unavailable sensors</dt><dd>{data?.reportedSensors == null ? 'Unavailable' : data.reportedSensors + ' / ' + data.unavailableSensors}</dd></div>
      <div><dt>GPU policy / power</dt><dd>{data?.agent ? data.agent.gpuPolicy + ' / ' + data.agent.power : 'Unavailable'}</dd></div>
      <div><dt>Backend PID / threads / uptime</dt><dd>{data ? data.backendPid + ' / ' + data.javaThreads + ' / ' + Math.floor(data.uptimeMs / 1000) + ' s' : 'Unavailable'}</dd></div>
      <div><dt>Backend CPU / heap used / committed</dt><dd>{cpu(data?.backendCpuPercentOfMachine)} / {mib(data?.heapUsedBytes)} / {mib(data?.heapCommittedBytes)}</dd></div>
      <div><dt>JVM collections</dt><dd>{data?.garbageCollections ?? 'Unavailable'}</dd></div>
      <div><dt>Agent PID / threads / uptime</dt><dd>{agent ? agent.pid + ' / ' + agent.threads + ' / ' + Math.floor(agent.uptimeMs / 1000) + ' s' : 'Unavailable'}</dd></div>
      <div><dt>Agent CPU / total working set / private bytes</dt><dd>{cpu(agent?.cpuPercentOfMachine)} / {mib(agent?.workingSetBytes)} / {mib(agent?.privateBytes)}</dd></div>
    </dl>
    <small>CPU is normalized against all logical processors. Use Windows diagnostics.ps1 for owned-process memory and aggregate measurements.</small>
    <DiagnosticsBenchmark/>
  </section>
}
