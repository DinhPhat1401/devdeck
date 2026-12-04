import { useT } from '../../i18n'
import { useEffect, useRef, useState } from 'react'
import { Capacitor } from '@capacitor/core'
import { api, request } from '../../api'
import { useSession } from '../session'
import { deviceWindow } from '../dashboard/preferences'
import { nativeConnection, useConnection } from './transport'

function distribution(values: number[]) {
  const sorted = values.filter(Number.isFinite).sort((a, b) => a - b)
  const metric = (p: number) => sorted.length ? Math.round(sorted[Math.ceil(p * sorted.length) - 1]!) : null
  return { samples: sorted.length, p50: metric(.50), p95: metric(.95), p99: metric(.99) }
}

export function DiagnosticsBenchmark() {
  const t = useT()
  const token = useSession(s => s.token)
  const native = Capacitor.isNativePlatform()
  const phase = useConnection(s => s.state)
  const usbReady = useConnection(s => s.usbReady)
  const wifiReady = useConnection(s => s.wifiReady)
  const [running, setRunning] = useState(false)
  const [result, setResult] = useState<Record<string, unknown>>()
  const [error, setError] = useState('')
  const [marker, setMarker] = useState<'usb' | 'wifi'>()
  const [switches, setSwitches] = useState<Record<string, number>>({})
  const [events, setEvents] = useState<{ time: string; state: string; transport: string; reason: string | null }[]>([])
  const active = useRef<AbortController | null>(null)
  useEffect(() => () => active.current?.abort(), [])
  useEffect(() => useConnection.subscribe((next, previous) => {
    if (next.state === previous.state && next.activeTransport === previous.activeTransport) return
    setEvents(records => [...records.slice(-39), { time: new Date().toISOString(), state: next.state,
      transport: next.activeTransport ?? 'none', reason: next.lastSwitchReason }])
  }), [])
  useEffect(() => {
    if (!marker) return
    const began = performance.now()
    const remove = useConnection.subscribe(next => {
      if (next.authenticated && next.activeTransport && next.activeTransport !== marker) {
        setSwitches(values => ({ ...values, [marker + 'To' + next.activeTransport + 'FromMarkerMs']: Math.round(performance.now() - began) }))
        setMarker(undefined)
      }
    })
    const timer = setTimeout(() => setMarker(undefined), 120_000)
    return () => { clearTimeout(timer); remove() }
  }, [marker])
  async function run() {
    const controller = new AbortController()
    active.current = controller
    setRunning(true); setResult(undefined); setError('')
    const usb: number[] = [], wifi: number[] = [], browser: number[] = [], ack: number[] = [], cadence: number[] = []
    const ui: number[] = []
    let frame: number | undefined
    let lastFrame: number | undefined, priorSample: number | undefined
    const frameTick = (time: number) => {
      if (lastFrame != null && ui.length < 120 && !document.hidden) ui.push(time - lastFrame)
      lastFrame = time
      if (ui.length < 120) frame = requestAnimationFrame(frameTick)
    }
    if (!document.hidden) frame = requestAnimationFrame(frameTick)
    try {
      const generation = useConnection.getState().generation
      for (let i = 0; i < 12; i++) {
        if (controller.signal.aborted || document.hidden || useConnection.getState().generation !== generation) break
        if (native) {
          for (const [route, ready, samples] of [['usb', usbReady, usb], ['wifi', wifiReady, wifi]] as const) {
            if (!ready) continue
            const start = performance.now()
            try {
              const message = await nativeConnection.request({ route, path: '/api/v1/connection/status', method: 'GET' })
              const status = message.data as { serverId?: string; authenticated?: boolean }
              if (message.success && status.authenticated && status.serverId === useConnection.getState().serverId) samples.push(performance.now() - start)
            } catch { /* a failed request is not a latency observation */ }
          }
        } else {
          const start = performance.now()
          try {
            await request('connection/status', token, controller.signal)
            browser.push(performance.now() - start)
          } catch { /* no sample */ }
        }
        const start = performance.now()
        try {
          await request('connection/ack', token, controller.signal, 'POST')
          ack.push(performance.now() - start)
          const telemetry = await api.metrics(token, controller.signal)
          const sampled = Date.parse(telemetry.sampledAt)
          if (priorSample != null && sampled > priorSample) cadence.push(sampled - priorSample)
          if (Number.isFinite(sampled)) priorSample = sampled
        } catch { /* no sample */ }
        await new Promise<void>(resolve => setTimeout(resolve, 300))
      }
      if (!controller.signal.aborted) setResult({
        usbRttMs: distribution(usb), wifiRttMs: distribution(wifi), browserRttMs: distribution(browser),
        harmlessAcknowledgementMs: distribution(ack), telemetrySampleIntervalMs: distribution(cadence),
        webViewFrameIntervalMs: distribution(ui),
      })
    } finally {
      if (frame != null) cancelAnimationFrame(frame)
      if (!controller.signal.aborted) setRunning(false)
    }
  }
  function exportResults() {
    const data = JSON.stringify({ version: 1, measuredAt: new Date().toISOString(), result, switches, events }, null, 2)
    if (native) {
      void deviceWindow.exportLayout({ json: data, diagnostic: true }).catch(() => setError('Could not export diagnostics.'))
      return
    }
    const url = URL.createObjectURL(new Blob([data], { type: 'application/json' }))
    const link = document.createElement('a')
    link.href = url; link.download = 'devdeck-diagnostics.json'; link.click()
    setTimeout(() => URL.revokeObjectURL(url), 500)
  }
  const ready = native ? phase === 'CONNECTED_USB' || phase === 'CONNECTED_WIFI' : !!token && phase === 'CONNECTED_BROWSER'
  return <details className="deck-diagnostics">
    <summary>{t("Connection benchmark")}</summary>
    <p>{t("Uses harmless authenticated probes. A route without samples is unavailable. Switch timing starts at the operator marker.")}</p>
    <div className="connection-actions">
      <button disabled={!ready || running} onClick={() => void run()}>{running ? t("Measuring…") : t("Measure latency and cadence")}</button>
      {native && <button disabled={running || !!marker || !ready} onClick={() => {
        const transport = useConnection.getState().activeTransport
        if (transport === 'usb' || transport === 'wifi') setMarker(transport)
      }}>{marker ? t("Waiting for another transport…") : t("Mark upcoming transport switch")}</button>}
      <button onClick={exportResults}>{t("Export sanitized diagnostics")}</button>
    </div>
    {result && <dl>{Object.entries(result).map(([name, value]) => {
      const metrics = value as ReturnType<typeof distribution>
      return <div key={name} className="detail"><dt>{name}</dt><dd>{metrics.samples ?
        t("p50 ") + metrics.p50 + t(" · p95 ") + metrics.p95 + t(" · p99 ") + metrics.p99 + t(" ms (") + metrics.samples + t(" samples)") : t("Unavailable")}</dd></div>
    })}</dl>}
    {Object.entries(switches).map(([name, time]) => <p key={name}>{name}: {time}{t(" ms")}</p>)}
    {error && <p role="alert">{t(error)}</p>}
  </details>
}
