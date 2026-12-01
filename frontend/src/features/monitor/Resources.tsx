import { Activity, Battery, Cpu, Fan, Gauge, MemoryStick, Thermometer, type LucideIcon } from 'lucide-react'
import { type HardwareSensors, type Metrics } from '../../api'
import { DataMessage, Heading } from '../../components/Panels'
import { useMetrics } from '../queries'
import { display, gib, memoryPercent, reading, sensorValue } from './readings'

function Tile({ icon: Icon, name, value, detail, percent }: {
  icon: LucideIcon; name: string; value: string; detail: string; percent?: number | null
}) {
  return <article className="metric"><div className="metric-label"><Icon size={17}/>{name}</div>
    <strong>{value}</strong><small>{detail}</small>
    <div className="meter" aria-hidden="true">{percent != null && <i style={{width: Math.max(0, Math.min(100, percent)) + '%'}}/>}</div></article>
}
export function Resources({ monitor = false }: { monitor?: boolean }) {
  const query = useMetrics()
  const m = query.isError ? undefined : query.data?.snapshot
  const ram = reading(m?.memory)
  const cpu = reading(m?.cpuPercent), gpu = sensorValue(m, 'gpuUtilization')
  const battery = reading(m?.batteries)?.[0]
  const charge = reading(battery?.percentage)
  const temp = sensorValue(m, 'cpuTemperature'), fan = sensorValue(m, 'cpuFanRpm')
  const gpuTemp = sensorValue(m, 'gpuTemperature'), gpuFan = sensorValue(m, 'gpuFanRpm')
  return <section><Heading title="System vitals"><Activity size={17}/></Heading>
    <div className="vitals">
      <Tile icon={Cpu} name="CPU load" value={display(cpu)} detail={cpu == null ? 'Usage unavailable' : 'Processor utilization'} percent={cpu}/>
      <Tile icon={MemoryStick} name="Memory" value={display(memoryPercent(m))} detail={ram ? gib(ram.totalBytes - ram.availableBytes) + ' used' : 'Usage unavailable'} percent={memoryPercent(m)}/>
      <Tile icon={Gauge} name="GPU load" value={display(gpu)} detail={gpu == null ? 'Sensor unavailable' : 'Graphics utilization'} percent={gpu}/>
      <Tile icon={Battery} name="Battery" value={display(charge)} detail={battery ? battery.charging ? 'Charging' : 'Not charging' : 'Status unavailable'} percent={charge}/>
      {(monitor || temp != null) && <Tile icon={Thermometer} name="Temperature" value={display(temp, ' °C')} detail={temp == null ? 'Sensor unavailable' : 'System temperature'}/>}
      {(monitor || fan != null) && <Tile icon={Fan} name="Fan speed" value={display(fan, ' rpm')} detail={fan == null ? 'Sensor unavailable' : 'Fan rotation'}/>}
      {monitor && <Tile icon={Thermometer} name="GPU temperature" value={display(gpuTemp, ' °C')} detail={gpuTemp == null ? 'Sensor unavailable' : 'Graphics temperature'}/>}
      {monitor && <Tile icon={Fan} name="GPU fan" value={display(gpuFan, ' rpm')} detail={gpuFan == null ? 'Sensor unavailable' : 'Graphics fan rotation'}/>}
    </div>{(monitor || query.error) && <DataMessage pending={query.isPending} error={query.error}/>}
    {monitor && <SensorInventory sensors={reading(m?.hardwareSensors)}/>}
  </section>
}
function SensorInventory({ sensors }: { sensors: HardwareSensors | null | undefined }) {
  const entries = Object.entries(sensors?.capabilities ?? {})
  return <section className="panel sensor-inventory"><Heading title="Hardware sensor availability"/>
    {entries.length === 0 ? <small>Waiting for Agent sensor capabilities</small> : entries.map(([name, capability]) => {
      const readings = sensors?.sensors.filter(sensor => sensor.category === name) ?? []
      return <div className="detail" key={name}><strong>{name}</strong><small>{capability.status === 'available' ?
        readings.filter(sensor => sensor.availability === 'available').map(sensor =>
          `${sensor.hardwareName} · ${sensor.name}: ${sensor.value}${sensor.unit ? ' ' + sensor.unit : ''}`).join(' · ') || 'Available' :
        capability.reason ?? 'Unavailable'}</small></div>
    })}
  </section>
}
export function DeviceDetails({ m }: { m?: Metrics }) {
  const disks = reading(m?.disks), interfaces = reading(m?.networks)
  const rate = (v: number | null) => v === null ? 'Unavailable' : (v / 1024).toFixed(1) + ' KiB/s'
  return <div className="split"><section className="panel"><Heading title="Storage"/>
    {disks?.map(d => <div className="detail" key={d.mount}><strong>{d.mount}</strong><small>{gib(d.usedBytes)} / {gib(d.totalBytes)}</small></div>) ?? <small>Volumes unavailable</small>}
    </section><section className="panel"><Heading title="Network"/>
    {interfaces?.map(n => <div className="detail" key={n.name}><strong>{n.name}</strong>
      <small>↓ {rate(reading(n.receiveBytesPerSecond))} · ↑ {rate(reading(n.sendBytesPerSecond))}</small></div>) ?? <small>Interfaces unavailable</small>}
    </section></div>
}
