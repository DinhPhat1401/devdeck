import { ArrowUpRight, CircuitBoard, Cpu, Monitor, Sun } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useInfo } from './queries'
import { reading } from './monitor/readings'
import { Resources } from './monitor/Resources'
import { SystemControls } from './Controls'
import { Launcher } from './apps/Launcher'
import { useSession } from './session'
import { DataMessage } from '../components/Panels'

export function Home() {
  const info = useInfo()
  const token = useSession(s => s.token)
  const host = info.isError ? null : info.data
  return <><div className="overview-top"><section className="workstation">
    <div className="work-copy"><span className="work-label"><Monitor size={15}/> WORKSTATION</span>
      <h2>{reading(host?.hostname) ?? 'Local workstation'}</h2>
      <p>{reading(host?.operatingSystem) ?? (token ? 'System information unavailable' : 'Connect your device to access live telemetry.')}</p>
      {token && <DataMessage pending={info.isPending} error={info.error}/>}
      <Link className="hero-link" to={token ? '/monitor' : '/settings'}>{token ? 'Open system monitor' : 'Connect device'}<ArrowUpRight size={16}/></Link>
    </div><div className="board" aria-hidden="true"><div className="chip-ring"><div className="chip"><Cpu/></div></div>
      <CircuitBoard className="trace a"/><CircuitBoard className="trace b"/><Sun className="via"/></div>
    </section><Resources/></div><div className="split"><Launcher quick/><SystemControls compact/></div></>
}
