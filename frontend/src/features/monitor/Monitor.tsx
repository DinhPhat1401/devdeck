import { useT } from '../../i18n'
import { Heading } from '../../components/Panels'
import { useCapabilities, useMetrics } from '../queries'
import { DeviceDetails, Resources } from './Resources'
import type { Sample } from './readings'

export function Trend({ samples }: { samples: Sample[] }) {
  const t = useT()
  const end = samples.at(-1)?.time ?? 0
  function path(key: 'cpu' | 'ram') {
    let prior = 0
    return samples.map(point => {
      const y = point[key]
      if (y === null) { prior = 0; return '' }
      const command = prior && point.time - prior < 4000 ? 'L' : 'M'
      prior = point.time
      return `${command}${600 - (end - point.time) / 100},${100 - y}`
    }).join(' ')
  }
  return <section className="panel"><Heading title={t("Resource history")}><small>{t("Last 60 seconds")}</small></Heading>
    <div className="legend"><span>{t("CPU")}</span><span>{t("RAM")}</span></div>
    {samples.some((s, i) => i > 0 && s.time - samples[i-1].time < 4000 &&
      ((s.cpu !== null && samples[i-1].cpu !== null) || (s.ram !== null && samples[i-1].ram !== null))) ?
      <svg className="chart" viewBox="0 0 600 100" preserveAspectRatio="none" role="img" aria-label={t("CPU and memory utilization over the last minute")}>
        {[0, 50, 100].map(n => <line key={n} x1="0" x2="600" y1={n} y2={n} stroke="#293448"/>)}
        <path d={path('cpu')} fill="none" stroke="#6b9eff" strokeWidth="2" vectorEffect="non-scaling-stroke"/>
        <path d={path('ram')} fill="none" stroke="#5bc9bc" strokeWidth="2" vectorEffect="non-scaling-stroke"/>
      </svg> : <p className="empty">{t("Waiting for consecutive readings")}</p>}
  </section>
}
export function Monitor() {
  const t = useT()
  const q = useMetrics()
  const capabilities = useCapabilities()
  const groups = Object.values(capabilities.data ?? {})
  const data = q.data
  return <><Resources monitor/><div className="stamp">{t("Latest sample · ")}{data ? new Date(data.snapshot.sampledAt).toLocaleString() : t("Unavailable")}
    {data?.stale && <span>{t(" · Telemetry stale")}</span>}
    {!capabilities.isError && groups.length > 0 && <span> · {groups.filter(s => s === 'available').length}/{groups.length}{t(" telemetry groups available")}</span>}</div>
    <Trend samples={data?.samples ?? []}/><DeviceDetails m={q.isError ? undefined : data?.snapshot}/></>
}
