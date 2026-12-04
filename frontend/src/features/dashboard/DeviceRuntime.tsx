import { useT } from '../../i18n'
import { LanguageSelector } from '../../components/LanguageSelector'
import { useEffect } from 'react'
import { Capacitor } from '@capacitor/core'
import { deskWindow, deviceWindow, usePreferences } from './preferences'
import { useConnection } from '../connectivity/transport'

export function DeviceRuntime({ dashboard }: { dashboard: boolean }) {
  const prefs = usePreferences(s => s.prefs)
  useEffect(() => {
    const root = document.documentElement
    root.dataset.theme = prefs.theme
    root.dataset.density = prefs.density
    root.dataset.motion = prefs.motion ? 'normal' : 'reduced'
    root.style.setProperty('--deck-accent', prefs.accent)
    root.style.setProperty('--deck-radius', prefs.radius + 'px')
    root.style.setProperty('--deck-gap', prefs.gap + 'px')
    root.style.setProperty('--deck-font', prefs.font + '%')
  }, [prefs])
  useEffect(() => {
    if (!Capacitor.isNativePlatform()) return
    let lastActivity = performance.now()
    let previous = ''
    let foreground = !document.hidden
    let timer: ReturnType<typeof setTimeout> | undefined
    const update = () => {
      clearTimeout(timer)
      const active = dashboard && foreground
      const idle = (performance.now() - lastActivity) / 1000
      const options = deskWindow(prefs, active, useConnection.getState().authenticated, idle)
      const encoded = JSON.stringify(options)
      if (encoded !== previous && foreground) {
        previous = encoded
        void deviceWindow.apply(options).catch(() => undefined)
      }
      if (active && prefs.desk) {
        const next = [prefs.dimAfter, prefs.sleepAfter].filter(value => value > idle)
        if (next.length) timer = setTimeout(update, Math.max(30, (Math.min(...next) - idle) * 1000))
      }
    }
    const input = () => { lastActivity = performance.now(); update() }
    const pause = () => { foreground = false; previous = ''; clearTimeout(timer) }
    const resume = () => { foreground = true; input() }
    const visibility = () => { if (document.hidden) pause(); else resume() }
    const stop = useConnection.subscribe((next, old) => {
      if (next.authenticated !== old.authenticated && prefs.dimOffline) update()
    })
    window.addEventListener('pointerdown', input, { passive: true })
    window.addEventListener('keydown', input)
    window.addEventListener('devdeck:resume', resume)
    window.addEventListener('devdeck:suspend', pause)
    document.addEventListener('visibilitychange', visibility)
    update()
    return () => {
      clearTimeout(timer)
      stop()
      window.removeEventListener('pointerdown', input)
      window.removeEventListener('keydown', input)
      window.removeEventListener('devdeck:resume', resume)
      window.removeEventListener('devdeck:suspend', pause)
      document.removeEventListener('visibilitychange', visibility)
    }
  }, [dashboard, prefs])
  return null
}

export function DisplayPreferences() {
  const t = useT()
  const prefs = usePreferences(s => s.prefs)
  const change = usePreferences(s => s.change)
  const toggles = ['desk', 'fullscreen', 'awake', 'haptic', 'dimOffline'] as const
  const labels = { desk: 'Dedicated desk mode', fullscreen: 'Immersive fullscreen', awake: 'Keep screen awake',
    haptic: 'Haptic feedback', dimOffline: 'Dim when Windows is unavailable' }
  return <section className="panel deck-settings"><h2>{t("Appearance and device")}</h2>
    <LanguageSelector/>
    <label htmlFor="appearance-theme">{t("Theme ")}<select id="appearance-theme" aria-label={t("Theme")} value={prefs.theme} onChange={e => change({ theme: e.target.value as typeof prefs.theme })}>
      <option value="dark">{t("Dark")}</option><option value="oled">{t("OLED black")}</option><option value="light">{t("Light")}</option></select></label>
    <label>{t("Accent ")}<input type="color" value={prefs.accent} onChange={e => change({ accent: e.target.value })}/></label>
    <label>{t("Density ")}<select value={prefs.density} onChange={e => change({ density: e.target.value as typeof prefs.density })}>
      <option value="comfortable">{t("Comfortable")}</option><option value="compact">{t("Compact")}</option></select></label>
    <label>{t("Allow motion ")}<input type="checkbox" checked={prefs.motion} onChange={e => change({ motion: e.target.checked })}/></label>
    {([['radius', 'Widget radius', 0, 32, 1], ['gap', 'Grid spacing', 4, 24, 1], ['font', 'Font scale (%)', 85, 135, 5],
      ['telemetryMs', 'Telemetry render interval (ms)', 1000, 10000, 1000]] as const).map(([key, label, min, max, step]) =>
      <label key={key}>{t(label)} · {prefs[key]}<input type="range" min={min} max={max} step={step} value={prefs[key]} onChange={e => change({ [key]: Number(e.target.value) })}/></label>)}
    {Capacitor.isNativePlatform() && <>
      <label>{t("Orientation ")}<select value={prefs.orientation} onChange={e => change({ orientation: e.target.value as typeof prefs.orientation })}>
        <option value="landscape">{t("Landscape")}</option><option value="portrait">{t("Portrait")}</option><option value="auto">{t("Follow rotation")}</option></select></label>
      {toggles.map(key => <label key={key}>{t(labels[key])}<input type="checkbox" checked={prefs[key]} onChange={e => change({ [key]: e.target.checked })}/></label>)}
      <label>{t("Use system brightness")}<input type="checkbox" checked={prefs.brightness < 0} onChange={e => change({ brightness: e.target.checked ? -1 : 60 })}/></label>
      {prefs.brightness >= 0 && <label>{t("App brightness · ")}{prefs.brightness}%<input type="range" min={5} max={100} value={prefs.brightness} onChange={e => change({ brightness: Number(e.target.value) })}/></label>}
      <label>{t("Idle dim delay (seconds, 0 off)")}<input type="number" min={0} max={3600} value={prefs.dimAfter} onChange={e => change({ dimAfter: Math.max(0, Math.min(3600, Number(e.target.value))) })}/></label>
      <label>{t("Release keep-awake after (seconds, 0 off)")}<input type="number" min={0} max={3600} value={prefs.sleepAfter} onChange={e => change({ sleepAfter: Math.max(0, Math.min(3600, Number(e.target.value))) })}/></label>
    </>}
  </section>
}
