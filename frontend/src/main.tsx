import { useState } from 'react'
import { useEffect } from 'react'
import { createRoot } from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { BrowserRouter, NavLink, Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { Activity, AppWindow, AudioLines, ChevronRight, Code2, Command, House, Link2, Menu, RefreshCw, Settings2, SlidersHorizontal, Usb, Wifi, X } from 'lucide-react'
import { Home } from './features/Home'
import { Launcher } from './features/apps/Launcher'
import { Monitor } from './features/monitor/Monitor'
import { Media, SystemControls } from './features/Controls'
import { Settings } from './features/Settings'
import { useSession } from './features/session'
import { useHealth } from './features/queries'
import { App as NativeApp } from '@capacitor/app'
import { Capacitor } from '@capacitor/core'
import { ConnectionSettings } from './features/connectivity/ConnectionSettings'
import { connectionManager, useConnection } from './features/connectivity/transport'
import { Automation } from './features/Automation'
import './styles.css'

const pages = [
  { path: '/', title: 'Home Dashboard', label: 'Overview', icon: House, component: <Home/> },
  { path: '/apps', title: 'Application Launcher', label: 'Applications', icon: AppWindow, component: <Launcher/> },
  { path: '/monitor', title: 'System Monitor', label: 'System monitor', icon: Activity, component: <Monitor/> },
  { path: '/control', title: 'System Control', label: 'System control', icon: SlidersHorizontal, component: <SystemControls/> },
  { path: '/workspace', title: 'Coding Workspace', label: 'Coding workspace', icon: Code2, component: <Automation workspace/> },
  { path: '/media', title: 'Media Controller', label: 'Media controller', icon: AudioLines, component: <Media/> },
  { path: '/settings', title: 'Settings', label: 'Settings', icon: Settings2, component: <Settings/> },
  { path: '/macros', title: 'Macros', label: 'Macros', icon: Command, component: <Automation/> },
  { path: '/connection', title: 'Connection Settings', label: 'Connection', icon: Link2, component: <ConnectionSettings/> },
]
function Shell() {
  const [open, setOpen] = useState(false)
  const { pathname } = useLocation()
  const navigate = useNavigate()
  const current = pages.find(p => p.path === pathname)
  const health = useHealth()
  const connection = useConnection()
  const online = Capacitor.isNativePlatform()
    ? connection.authenticated && (connection.state === 'CONNECTED_USB' || connection.state === 'CONNECTED_WIFI')
    : health.data && !health.isError
  const statusLabel = Capacitor.isNativePlatform()
    ? connection.state === 'CONNECTED_USB' ? 'USB Connected' : connection.state === 'CONNECTED_WIFI' ? 'Wi-Fi Connected' :
      connection.state === 'SWITCHING' || connection.state === 'CONNECTING' || connection.state === 'RECONNECTING' ? 'Connecting' :
        connection.state === 'UNAUTHORIZED' ? 'Unauthorized' : 'Offline'
    : health.isPending ? 'Checking' : online ? 'Connected' : 'Offline'
  useEffect(() => {
    if (!Capacitor.isNativePlatform()) return
    let removeBack: (() => void) | undefined
    let removeState: (() => void) | undefined
    void NativeApp.addListener('backButton', event => {
      if (event.canGoBack && window.history.length > 1) navigate(-1)
      else navigate('/', { replace: true })
    }).then(listener => { removeBack = () => void listener.remove() })
    void NativeApp.addListener('appStateChange', ({ isActive }) => {
      window.dispatchEvent(new CustomEvent(isActive ? 'devdeck:resume' : 'devdeck:suspend'))
    }).then(listener => { removeState = () => void listener.remove() })
    return () => { removeBack?.(); removeState?.() }
  }, [navigate])
  return <div className="shell">
    <aside className={open ? 'rail expanded' : 'rail'}>
      <div className="brand"><span className="brand-icon"><Command size={22}/></span><b>DEV<span>DECK</span></b>
        <button className="menu-toggle" aria-expanded={open} aria-controls="navigation" aria-label="Navigation menu" onClick={() => setOpen(!open)}>{open ? <X/> : <Menu/>}</button></div>
      <nav id="navigation" aria-label="Main navigation">{pages.map(({path,label,icon: Icon}) =>
        <NavLink to={path} end key={path} title={label} aria-label={label} onClick={() => setOpen(false)}>
          <Icon size={19}/><span>{label}</span><small className="nav-short" aria-hidden="true">{{
            '/': 'Home', '/apps': 'Apps', '/monitor': 'Monitor', '/control': 'Control',
            '/workspace': 'Code', '/macros': 'Macros', '/media': 'Media', '/settings': 'Settings', '/connection': 'Link',
          }[path]}</small></NavLink>)}</nav>
    </aside>
    <div className="surface"><header><div className="crumb"><Command size={15}/><span>Console</span><ChevronRight size={14}/><b>{current?.label}</b></div>
      <div className="connection"><span className={online ? 'dot online' : 'dot'}/>
        {Capacitor.isNativePlatform() && connection.activeTransport === 'usb' ? <Usb size={15}/> :
          Capacitor.isNativePlatform() && connection.activeTransport === 'wifi' ? <Wifi size={15}/> : null}
        <span role="status">{statusLabel}</span>
        {Capacitor.isNativePlatform() ? <button onClick={() => void connectionManager.reconnect()} aria-label="Reconnect" title="Reconnect"><RefreshCw size={15}/></button> :
          <button onClick={() => void health.refetch()} aria-label="Check again" title="Check again"><RefreshCw size={15}/></button>}</div></header>
      <main key={pathname}><h1>{current?.title}</h1>
        <Routes>{pages.map(p => <Route key={p.path} path={p.path} element={p.component}/>)}<Route path="*" element={<Navigate to="/" replace/>}/></Routes>
      </main></div></div>
}
function Session() {
  const [client] = useState(() => new QueryClient({ defaultOptions: { queries: { retry: false, refetchOnWindowFocus: true }, mutations: { retry: false } } }))
  return <QueryClientProvider client={client}><Shell/></QueryClientProvider>
}
function ConnectionRuntime() {
  useEffect(() => { connectionManager.start(); return () => connectionManager.stop() }, [])
  return null
}
function App() {
  const version = useSession(s => s.version)
  return <BrowserRouter><ConnectionRuntime/><Session key={version}/></BrowserRouter>
}
createRoot(document.getElementById('root')!).render(<App />)
