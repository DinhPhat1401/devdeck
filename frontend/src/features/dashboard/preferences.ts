import { registerPlugin, Capacitor } from '@capacitor/core'
import { create } from 'zustand'

export const defaults = {
  theme: 'dark' as 'dark' | 'oled' | 'light', accent: '#94b8ff', radius: 14, gap: 12, font: 100,
  density: 'comfortable' as 'compact' | 'comfortable', motion: true, telemetryMs: 1000,
  orientation: 'landscape' as 'landscape' | 'portrait' | 'auto', desk: false, fullscreen: false,
  awake: false, haptic: true, brightness: -1, dimAfter: 60, sleepAfter: 0, dimOffline: false,
}
export type Preferences = typeof defaults
const key = 'devdeck-display-v1'
function restore(): Preferences {
  try {
    const value: Partial<Preferences> = JSON.parse(localStorage.getItem(key) ?? '{}')
    const result = { ...defaults }
    if (value.theme && ['dark', 'oled', 'light'].includes(value.theme)) result.theme = value.theme
    if (value.orientation && ['landscape', 'portrait', 'auto'].includes(value.orientation)) result.orientation = value.orientation
    if (value.density && ['compact', 'comfortable'].includes(value.density)) result.density = value.density
    if (typeof value.accent === 'string' && /^#[0-9a-f]{6}$/i.test(value.accent)) result.accent = value.accent
    for (const name of ['desk', 'fullscreen', 'awake', 'haptic', 'dimOffline', 'motion'] as const) {
      if (typeof value[name] === 'boolean') result[name] = value[name]
    }
    const bounds = { radius: [0, 32], gap: [4, 24], font: [85, 135], telemetryMs: [1000, 10000],
      brightness: [-1, 100], dimAfter: [0, 3600], sleepAfter: [0, 3600] } as const
    for (const name of Object.keys(bounds) as (keyof typeof bounds)[]) {
      const current = value[name]
      const [lo, hi] = bounds[name]
      if (typeof current === 'number' && Number.isFinite(current)) result[name] = Math.max(lo, Math.min(hi, current))
    }
    return result
  } catch { return { ...defaults } }
}
export const usePreferences = create<{ prefs: Preferences; change: (patch: Partial<Preferences>) => void }>(set => ({
  prefs: restore(), change: patch => set(({ prefs }) => {
    const value = { ...prefs, ...patch }
    try { localStorage.setItem(key, JSON.stringify(value)) } catch { /* preferences remain active for this session */ }
    return { prefs: value }
  }),
}))
export type WindowOptions = { orientation: Preferences['orientation']; immersive: boolean; awake: boolean; brightness: number }
export const deviceWindow = registerPlugin<{ apply(options: WindowOptions): Promise<void>; haptic(): Promise<void>; exportLayout(options: { json: string; diagnostic?: boolean }): Promise<void> }>('DevDeckWindow')
export function feedback() {
  if (Capacitor.isNativePlatform() && usePreferences.getState().prefs.haptic) void deviceWindow.haptic().catch(() => undefined)
}

export function deskWindow(prefs: Preferences, active: boolean, online: boolean, idleSeconds: number): WindowOptions {
  const desk = active && prefs.desk
  const dim = desk && ((prefs.dimOffline && !online) || (prefs.dimAfter > 0 && idleSeconds >= prefs.dimAfter))
  const relinquish = desk && prefs.sleepAfter > 0 && idleSeconds >= prefs.sleepAfter
  return {
    orientation: prefs.orientation, immersive: active && (prefs.fullscreen || desk),
    awake: active && !relinquish && (prefs.awake || desk),
    brightness: !active ? -1 : dim ? prefs.brightness < 0 ? 12 : Math.min(prefs.brightness, 12) : prefs.brightness,
  }
}
