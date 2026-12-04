import { useT, useLanguage } from './i18n'
import { lazy, Suspense, useEffect, useState } from 'react'
import { createRoot } from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { BrowserRouter, NavLink, Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { Activity, AppWindow, AudioLines, ChevronRight, Code2, Command, Grid2X2, House, Link2, Menu, RefreshCw, Settings2, SlidersHorizontal, Usb, Wifi, X } from 'lucide-react'
import { Home } from './features/Home'
import { Launcher } from './features/apps/Launcher'

import { Media, SystemControls } from './features/Controls'
import { Settings } from './features/Settings'
import { useSession } from './features/session'
import { useHealth } from './features/queries'
import { App as NativeApp } from '@capacitor/app'
import { Capacitor } from '@capacitor/core'
import { ConnectionSettings } from './features/connectivity/ConnectionSettings'
import { connectionManager, useConnection } from './features/connectivity/transport'

import { DeviceRuntime, DisplayPreferences } from './features/dashboard/DeviceRuntime'
import './styles.css'
import './polish.css'

const RuntimeDiagnostics = lazy(() => import("./features/connectivity/RuntimeDiagnostics").then(module => ({ default: module.RuntimeDiagnostics })))
const Dashboard = lazy(() => import('./features/dashboard/Dashboard').then(module => ({ default: module.Dashboard })))
const Monitor = lazy(() => import('./features/monitor/Monitor').then(module => ({ default: module.Monitor })))
const Automation = lazy(() => import('./features/Automation').then(module => ({ default: module.Automation })))

const pages = [
  { path: '/', title: 'Home Dashboard', label: 'Overview', icon: House, component: <Home/> },
  { path: '/dashboard', title: 'Custom dashboard', label: 'Dashboard', icon: Grid2X2, component: <Dashboard/> },
  { path: '/apps', title: 'Application Launcher', label: 'Applications', icon: AppWindow, component: <Launcher/> },
  { path: '/monitor', title: 'System Monitor', label: 'System monitor', icon: Activity, component: <Monitor/> },
  { path: '/control', title: 'System Control', label: 'System control', icon: SlidersHorizontal, component: <SystemControls/> },
  { path: '/workspace', title: 'Coding Workspace', label: 'Coding workspace', icon: Code2, component: <Automation workspace/> },
  { path: '/media', title: 'Media Controller', label: 'Media controller', icon: AudioLines, component: <Media/> },
  { path: '/settings', title: 'Settings', label: 'Settings', icon: Settings2, component: <><Settings/><DisplayPreferences/></> },
  { path: '/macros', title: 'Macros', label: 'Macros', icon: Command, component: <Automation/> },
  { path: '/diagnostics', title: 'Runtime Diagnostics', label: 'Diagnostics', icon: Activity, component: <RuntimeDiagnostics/> },
  { path: '/connection', title: 'Connection Settings', label: 'Connection', icon: Link2, component: <ConnectionSettings/> },
]
const descriptions: Record<string, string> = {
  '/': 'Your workstation, at a glance.', '/dashboard': 'A control surface that works the way you do.',
  '/apps': 'Your locally approved applications, one touch away.', '/monitor': 'Live resources. Clear signals. No guessed readings.',
  '/control': 'Adjust supported devices with verified feedback.', '/workspace': 'Bring your approved tools together.',
  '/media': 'Simple controls for your current session.', '/settings': 'Make this screen feel like yours.',
  '/macros': 'Repeat your workflow, with control over every step.', '/diagnostics': 'Understand the connection behind your controls.',
  '/connection': 'One trusted computer. USB or private Wi-Fi.',
}
function Shell() {
  const t = useT()
  const language = useLanguage(s => s.language)
  useEffect(() => { document.documentElement.lang = language }, [language])
  const [open, setOpen] = useState(false)
  const { pathname } = useLocation()
  const navigate = useNavigate()
  const current = pages.find(p => p.path === pathname)
  const health = useHealth()
  const authenticated = useConnection(s => s.authenticated)
  const state = useConnection(s => s.state)
  const initialized = useConnection(s => s.initialized)
  const paired = useConnection(s => s.paired)
  useEffect(() => {
    if (Capacitor.isNativePlatform() && initialized && !paired && pathname !== '/connection') navigate('/connection', { replace: true })
  }, [initialized, paired, pathname, navigate])
  const activeTransport = useConnection(s => s.activeTransport)
  const online = Capacitor.isNativePlatform()
    ? authenticated && (state === 'CONNECTED_USB' || state === 'CONNECTED_WIFI')
    : health.data && !health.isError
  const statusLabel = Capacitor.isNativePlatform()
    ? state === 'CONNECTED_USB' ? 'USB Connected' : state === 'CONNECTED_WIFI' ? 'Wi-Fi Connected' :
      state === 'SWITCHING' || state === 'CONNECTING' || state === 'RECONNECTING' ? 'Connecting' :
        state === 'UNAUTHORIZED' ? 'Unauthorized' : 'Offline'
    : health.isPending ? 'Checking' : online ? 'Connected' : 'Offline'
  useEffect(() => {
    if (!Capacitor.isNativePlatform()) return
    let disposed = false
    let removeBack: (() => void) | undefined
    let removeState: (() => void) | undefined
    void NativeApp.addListener('backButton', event => {
      if (event.canGoBack && window.history.length > 1) navigate(-1)
      else navigate('/', { replace: true })
    }).then(listener => { if (disposed) void listener.remove(); else removeBack = () => void listener.remove() })
    void NativeApp.addListener('appStateChange', ({ isActive }) => {
      window.dispatchEvent(new CustomEvent(isActive ? 'devdeck:resume' : 'devdeck:suspend'))
    }).then(listener => { if (disposed) void listener.remove(); else removeState = () => void listener.remove() })
    return () => { disposed = true; removeBack?.(); removeState?.() }
  }, [navigate])
  return <div className="shell"><DeviceRuntime dashboard={pathname === "/" || pathname === "/dashboard"}/>
    <a className="skip-link" href="#main-content">{t("Skip to content")}</a>
    <aside className={open ? 'rail expanded' : 'rail'}>
      <div className="brand"><span className="brand-icon"><Command size={22}/></span><b>{t("DEV")}<span>{t("DECK")}</span></b>
        <button className="menu-toggle" aria-expanded={open} aria-controls="navigation" aria-label={t("Navigation menu")} onClick={() => setOpen(!open)}>{open ? <X/> : <Menu/>}</button></div>
      <nav id="navigation" aria-label={t("Main navigation")}>{pages.map(({path,label,icon: Icon}) =>
        <NavLink to={path} end key={path} title={t(label)} aria-label={t(label)} onClick={() => setOpen(false)}>
          <Icon size={19}/><span>{t(label)}</span><small className="nav-short" aria-hidden="true">{t({
            '/': 'Home', '/dashboard': 'Deck', '/apps': 'Apps', '/monitor': 'Monitor', '/control': 'Control',
            '/workspace': 'Code', '/macros': 'Macros', '/diagnostics': 'Diag', '/media': 'Media', '/settings': 'Settings', '/connection': 'Link',
          }[path] ?? '')}</small></NavLink>)}</nav>
      <div className="rail-footer"><span className="dot"/><div><b>{t("LOCAL WORKSPACE")}</b><small>{t("USB · Private Wi-Fi")}</small></div></div>
    </aside>
    <div className="surface"><header><div className="crumb"><Command size={15}/><span>{t("Console")}</span><ChevronRight size={14}/><b>{t(current?.label ?? '')}</b></div>
      <div className="connection"><span className={online ? 'dot online' : 'dot'}/>
        <small className="connection-kind">{Capacitor.isNativePlatform() ? t("LINK") : t("HOST")}</small>
        {Capacitor.isNativePlatform() && activeTransport === 'usb' ? <Usb size={15}/> :
          Capacitor.isNativePlatform() && activeTransport === 'wifi' ? <Wifi size={15}/> : null}
        <span role="status">{t(statusLabel)}</span>
        {Capacitor.isNativePlatform() ? <button onClick={() => void connectionManager.resumeConnection()} aria-label={t("Reconnect")} title={t("Reconnect")}><RefreshCw size={15}/></button> :
          <button onClick={() => void health.refetch()} aria-label={t("Check again")} title={t("Check again")}><RefreshCw size={15}/></button>}</div></header>
      <main id="main-content" key={pathname} tabIndex={-1}><div className="page-heading"><div><p className="eyebrow">{t("YOUR CONTROL SURFACE")}</p><h1>{t(current?.title ?? '')}</h1><p className="page-description">{t(descriptions[pathname] ?? '')}</p></div></div>
        <Suspense fallback={<p>{t("Loading page…")}</p>}><Routes>{pages.map(p => <Route key={p.path} path={p.path} element={p.component}/>)}<Route path="*" element={<Navigate to="/" replace/>}/></Routes></Suspense>
      </main></div>
      <nav className="mobile-dock" aria-label={t("Quick navigation")}>{[
        { path: '/', label: 'Home', icon: House }, { path: '/dashboard', label: 'Deck', icon: Grid2X2 },
        { path: '/apps', label: 'Apps', icon: AppWindow }, { path: '/connection', label: 'Connect', icon: Link2 },
      ].map(({ path, label, icon: Icon }) => <NavLink end to={path} key={path} onClick={() => setOpen(false)}><Icon size={20}/><span>{t(label)}</span></NavLink>)}</nav>
    </div>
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
