import { useT } from '../../i18n'
import { Activity, Battery, Cpu, Fan, Gauge, MemoryStick, Thermometer, type LucideIcon } from 'lucide-react'
import { memo } from 'react'
import { type HardwareSensors, type Metrics } from '../../api'
import { DataMessage, Heading } from '../../components/Panels'
import { useMetrics } from '../queries'
import { display, gib, memoryPercent, reading, sensorValue } from './readings'

const Tile = memo(function Tile({ icon: Icon, name, value, detail, percent }: {
  icon: LucideIcon; name: string; value: string; detail: string; percent?: number | null
}) {
  const t = useT()
  return <article className="metric"><div className="metric-label"><Icon size={17}/>{name}</div>
    <strong>{value === 'Unavailable' ? t('Unavailable') : value}</strong><small>{detail}</small>
    <div className="meter" aria-hidden="true">{percent != null && <i style={{width: Math.max(0, Math.min(100, percent)) + '%'}}/>}</div></article>
})
export function Resources({ monitor = false }: { monitor?: boolean }) {
  const t = useT()
  const query = useMetrics()
  const m = query.isError ? undefined : query.data?.snapshot
  const ram = reading(m?.memory)
  const cpu = reading(m?.cpuPercent), gpu = sensorValue(m, 'gpuUtilization')
  const battery = reading(m?.batteries)?.[0]
  const charge = reading(battery?.percentage)
  const temp = sensorValue(m, 'cpuTemperature'), fan = sensorValue(m, 'cpuFanRpm')
  const gpuTemp = sensorValue(m, 'gpuTemperature'), gpuFan = sensorValue(m, 'gpuFanRpm')
  return <section><Heading title={t("System vitals")}><Activity size={17}/></Heading>
    <div className="vitals">
      <Tile icon={Cpu} name={t("CPU load")} value={display(cpu)} detail={cpu == null ? t("Usage unavailable") : t("Processor utilization")} percent={cpu}/>
      <Tile icon={MemoryStick} name={t("Memory")} value={display(memoryPercent(m))} detail={ram ? gib(ram.totalBytes - ram.availableBytes) + t(" used") : t("Usage unavailable")} percent={memoryPercent(m)}/>
      <Tile icon={Gauge} name={t("GPU load")} value={display(gpu)} detail={gpu == null ? t("Sensor unavailable") : t("Graphics utilization")} percent={gpu}/>
      <Tile icon={Battery} name={t("Battery")} value={display(charge)} detail={battery ? battery.charging ? t("Charging") : t("Not charging") : t("Status unavailable")} percent={charge}/>
      {(monitor || temp != null) && <Tile icon={Thermometer} name={t("Temperature")} value={display(temp, ' °C')} detail={temp == null ? t("Sensor unavailable") : t("System temperature")}/>}
      {(monitor || fan != null) && <Tile icon={Fan} name={t("Fan speed")} value={display(fan, ' rpm')} detail={fan == null ? t("Sensor unavailable") : t("Fan rotation")}/>}
      {monitor && <Tile icon={Thermometer} name={t("GPU temperature")} value={display(gpuTemp, ' °C')} detail={gpuTemp == null ? t("Sensor unavailable") : t("Graphics temperature")}/>}
      {monitor && <Tile icon={Fan} name={t("GPU fan")} value={display(gpuFan, ' rpm')} detail={gpuFan == null ? t("Sensor unavailable") : t("Graphics fan rotation")}/>}
    </div>{(monitor || query.error) && <DataMessage pending={query.isPending} error={query.error}/>}
    {monitor && <SensorInventory sensors={reading(m?.hardwareSensors)}/>}
  </section>
}
function SensorInventory({ sensors }: { sensors: HardwareSensors | null | undefined }) {
  const t = useT()
  const entries = Object.entries(sensors?.capabilities ?? {})
  return <section className="panel sensor-inventory"><Heading title={t("Hardware sensor availability")}/>
    {entries.length === 0 ? <small>{t("Waiting for Agent sensor capabilities")}</small> : entries.map(([name, capability]) => {
      const readings = sensors?.sensors.filter(sensor => sensor.category === name) ?? []
      return <div className="detail" key={name}><strong>{name}</strong><small>{capability.status === 'available' ?
        readings.filter(sensor => sensor.availability === 'available').map(sensor =>
          `${sensor.hardwareName} · ${sensor.name}: ${sensor.value}${sensor.unit ? ' ' + sensor.unit : ''}`).join(' · ') || t("Available") :
        capability.reason ?? t("Unavailable")}</small></div>
    })}
  </section>
}
export function DeviceDetails({ m }: { m?: Metrics }) {
  const t = useT()
  const disks = reading(m?.disks), interfaces = reading(m?.networks)
  const rate = (v: number | null) => v === null ? 'Unavailable' : (v / 1024).toFixed(1) + ' KiB/s'
  return <div className="split"><section className="panel"><Heading title={t("Storage")}/>
    {disks?.map(d => <div className="detail" key={d.mount}><strong>{d.mount}</strong><small>{gib(d.usedBytes)} / {gib(d.totalBytes)}</small></div>) ?? <small>{t("Volumes unavailable")}</small>}
    </section><section className="panel"><Heading title={t("Network")}/>
    {interfaces?.map(n => <div className="detail" key={n.name}><strong>{n.name}</strong>
      <small>↓ {rate(reading(n.receiveBytesPerSecond))} · ↑ {rate(reading(n.sendBytesPerSecond))}</small></div>) ?? <small>{t("Interfaces unavailable")}</small>}
    </section></div>
}
