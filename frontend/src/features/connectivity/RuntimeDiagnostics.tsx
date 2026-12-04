import { useT } from '../../i18n'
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
  const t = useT()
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
    <h2>{t("DEVDECK Host")}</h2>
    <dl className="deck-diagnostics connection-grid">
      <div><dt>{t("Backend")}</dt><dd>{data ? t("Available") : t("Unavailable")}</dd></div>
      <div><dt>{t("Windows Agent")}</dt><dd>{agent ? t("Available") : t("Unavailable")}</dd></div>
      <div><dt>{t("Transport / preference")}</dt><dd>{connection.activeTransport ?? t("Offline")} / {connection.preference}</dd></div>
      <div><dt>{t("USB / Wi-Fi route")}</dt><dd>{connection.usbReady ? t("Verified") : t("Unavailable")} / {connection.wifiReady ? t("Verified") : t("Unavailable")}</dd></div>
      <div><dt>{t("Last successful contact")}</dt><dd>{connection.lastSuccessAt ?? t("Unavailable")}</dd></div>
      <div><dt>{t("Last transport switch")}</dt><dd>{connection.lastSwitchReason ?? t("Unavailable")}</dd></div>
      <div><dt>{t("Reconnections")}</dt><dd>{connection.reconnectCount}</dd></div>
      <div><dt>{t("Request RTT")}</dt><dd>{connection.rttMs == null ? t("Unavailable") : connection.rttMs + t(" ms")}</dd></div>
      <div><dt>{t("Monitoring")}</dt><dd>{data ? data.resource.mode + ' / ' + data.resource.preference : t("Unavailable")}</dd></div>
      <div><dt>{t("Authenticated leases / SSE")}</dt><dd>{data ? data.resource.authenticatedClients + ' / ' + data.resource.subscriptions : t("Unavailable")}</dd></div>
      <div><dt>{t("Active / ECO cadence")}</dt><dd>{data ? data.activeMs + ' / ' + data.ecoMs + t(" ms") : t("Unavailable")}</dd></div>
      <div><dt>{t("Last sample")}</dt><dd>{data?.lastSample ?? t("Unavailable")}</dd></div>
      <div><dt>{t("Samples / skipped ticks")}</dt><dd>{data ? data.samples + ' / ' + data.skippedSchedulerTicks : t("Unavailable")}</dd></div>
      <div><dt>{t("Sensors / unavailable sensors")}</dt><dd>{data?.reportedSensors == null ? t("Unavailable") : data.reportedSensors + ' / ' + data.unavailableSensors}</dd></div>
      <div><dt>{t("GPU policy / power")}</dt><dd>{data?.agent ? data.agent.gpuPolicy + ' / ' + data.agent.power : t("Unavailable")}</dd></div>
      <div><dt>{t("Backend PID / threads / uptime")}</dt><dd>{data ? data.backendPid + ' / ' + data.javaThreads + ' / ' + Math.floor(data.uptimeMs / 1000) + t(" s") : t("Unavailable")}</dd></div>
      <div><dt>{t("Backend CPU / heap used / committed")}</dt><dd>{cpu(data?.backendCpuPercentOfMachine)} / {mib(data?.heapUsedBytes)} / {mib(data?.heapCommittedBytes)}</dd></div>
      <div><dt>{t("JVM collections")}</dt><dd>{data?.garbageCollections ?? t("Unavailable")}</dd></div>
      <div><dt>{t("Agent PID / threads / uptime")}</dt><dd>{agent ? agent.pid + ' / ' + agent.threads + ' / ' + Math.floor(agent.uptimeMs / 1000) + t(" s") : t("Unavailable")}</dd></div>
      <div><dt>{t("Agent CPU / total working set / private bytes")}</dt><dd>{cpu(agent?.cpuPercentOfMachine)} / {mib(agent?.workingSetBytes)} / {mib(agent?.privateBytes)}</dd></div>
    </dl>
    <small>{t("CPU is normalized against all logical processors. Use Windows diagnostics.ps1 for owned-process memory and aggregate measurements.")}</small>
    <DiagnosticsBenchmark/>
  </section>
}
