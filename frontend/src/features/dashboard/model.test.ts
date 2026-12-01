import { describe, expect, it } from 'vitest'
import { createWidget, defaultLayout, moveWidget, parseLayout, registry, resizeWidget } from './model'
import { defaults, deskWindow } from './preferences'
import { metricValue } from './Widgets'
import type { Metrics } from '../../api'

describe('versioned dashboard layouts', () => {
  it('registers all 26 widget types and gives them valid defaults', () => {
    expect(Object.keys(registry)).toHaveLength(26)
    expect(parseLayout(defaultLayout())).toMatchObject({ version: 2, revision: 0 })
  })

  it('migrates older layouts and rejects executable configuration', () => {
    const layout = defaultLayout()
    const page = layout.workspaces[0]!.pages[0]!
    const old = { ...layout, version: 1 }
    page.widgets = [{ ...page.widgets[0]!, width: undefined!, height: undefined! }]
    expect(parseLayout(old).workspaces[0]!.pages[0]!.widgets[0]!.width).toBe(1)
    expect(() => parseLayout(layout)).toThrow('Invalid dashboard layout')
    page.widgets = [{ ...createWidget('clock', 'clock'), command: 'example' } as ReturnType<typeof createWidget>]
    expect(() => parseLayout(old)).toThrow('Invalid dashboard layout')
  })

  it('snaps size to whole cells and preserves the previous layout on edit', () => {
    const a = createWidget('clock', 'a'), b = createWidget('gpu', 'b')
    expect(moveWidget([a, b], 'a', 'b')).toEqual([b, a])
    expect(resizeWidget(a, 2.7, 99)).toMatchObject({ width: 3, height: 3 })
    expect(a).toMatchObject({ width: 1, height: 1 })
  })

  it('does not invent a sensor reading', () => {
    expect(metricValue(createWidget('gpu', 'gpu'), { hardwareSensors: { value: null } } as Metrics)).toBeNull()
    expect(metricValue(createWidget('cpu', 'cpu'), { cpuPercent: { value: 0 } } as Metrics)).toBe('0%')
  })
})

describe('desk device lifecycle', () => {
  it('dims at idle and releases Android keep-awake at the timeout', () => {
    const settings = { ...defaults, desk: true, brightness: 80, dimOffline: true, dimAfter: 20, sleepAfter: 40 }
    expect(deskWindow(settings, true, true, 0)).toMatchObject({ awake: true, immersive: true, brightness: 80 })
    expect(deskWindow(settings, true, false, 0).brightness).toBe(12)
    expect(deskWindow(settings, true, true, 21).brightness).toBe(12)
    expect(deskWindow(settings, true, true, 41).awake).toBe(false)
    expect(deskWindow(settings, false, true, 0)).toMatchObject({ awake: false, immersive: false, brightness: -1 })
    expect(deskWindow({ ...settings, orientation: 'portrait' }, true, true, 0).orientation).toBe('portrait')
  })
})
