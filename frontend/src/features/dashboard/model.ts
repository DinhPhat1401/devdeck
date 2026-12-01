const entry = (title: string, icon: Icon, source: string = '', capability: string = '') =>
  ({ title, icon, source, capability })

export const icons = ['activity', 'app', 'clock', 'command', 'monitor', 'volume', 'wifi'] as const
export type Icon = typeof icons[number]
export const registry = {
  app: entry('Application launcher', 'app', 'Registered application ID'),
  website: entry('Website launcher', 'app', 'Registered website ID'),
  macro: entry('Macro button', 'command', 'Macro ID'),
  workspace: entry('Workspace selector', 'command', 'Optional workspace ID'),
  cpu: entry('CPU usage', 'activity'),
  cpuTemperature: entry('CPU temperature', 'activity', 'Optional sensor ID', 'cpuTemperature'),
  gpu: entry('GPU usage', 'activity', 'Optional sensor ID', 'gpuUtilization'),
  gpuTemperature: entry('GPU temperature', 'activity', 'Optional sensor ID', 'gpuTemperature'),
  gpuMemory: entry('GPU memory', 'activity', 'Optional sensor ID', 'gpuMemoryUsage'),
  ram: entry('RAM usage', 'monitor'),
  disk: entry('Disk usage', 'monitor', 'Optional mount name'),
  network: entry('Network usage', 'wifi', 'Optional interface ID'),
  cpuFan: entry('CPU fan RPM', 'activity', 'Optional sensor ID', 'cpuFanRpm'),
  gpuFan: entry('GPU fan RPM', 'activity', 'Optional sensor ID', 'gpuFanRpm'),
  battery: entry('Battery status', 'activity'),
  volume: entry('Master volume', 'volume', '', 'playback'),
  appVolume: entry('Application volume', 'volume', 'Optional audio session ID', 'audioSessions'),
  brightness: entry('Display brightness', 'monitor', 'Optional display ID', 'brightness'),
  performance: entry('Performance profile', 'activity', '', 'performanceProfiles'),
  media: entry('Media controller', 'volume', '', 'mediaControls'),
  microphone: entry('Microphone mute', 'volume', '', 'microphoneMute'),
  process: entry('Managed process', 'command', 'Managed process ID'),
  service: entry('Service health', 'activity', 'Managed process ID'),
  clock: entry('Clock', 'clock'),
  connection: entry('Connection status', 'wifi'),
  latency: entry('Connection latency', 'wifi'),
} as const

export type Kind = keyof typeof registry
export type Widget = { id: string; type: Kind; title: string; icon?: Icon | null; color?: string | null;
  width: number; height: number; source?: string | null; refreshMs?: number | null }
export type Page = { id: string; name: string; widgets: Widget[] }
export type Workspace = { id: string; name: string; pages: Page[] }
export type Layout = { version: 2; revision: number; workspaces: Workspace[] }

export function createWidget(type: Kind, id: string = crypto.randomUUID()): Widget {
  return { id, type, title: registry[type].title, icon: registry[type].icon, width: 1, height: 1 }
}

export function defaultLayout(): Layout {
  const defaults = ['connection', 'clock', 'cpu', 'ram', 'volume', 'gpu'] as const
  return { version: 2, revision: 0, workspaces: [{ id: 'desk', name: 'Desk', pages: [{
    id: 'overview', name: 'Overview', widgets: defaults.map(type => createWidget(type, type)),
  }] }] }
}

function fail(): never { throw new Error('Invalid dashboard layout.') }
function fields(value: unknown, allowed: string[]): Record<string, unknown> {
  if (typeof value !== 'object' || value === null || Array.isArray(value) || Object.keys(value).some(key => !allowed.includes(key))) fail()
  return value as Record<string, unknown>
}
function list(value: unknown, min: number, max: number): unknown[] {
  if (!Array.isArray(value) || value.length < min || value.length > max) fail()
  return value
}
function label(value: unknown, max: number): string {
  if (typeof value !== 'string' || !value.trim() || value.length > max) fail()
  return value
}
function unique(value: unknown, used: Set<string>): string {
  if (typeof value !== 'string' || !/^[a-z0-9][a-z0-9_-]{0,63}$/.test(value) || used.has(value)) fail()
  used.add(value)
  return value
}
function integer(value: unknown, min: number, max: number): number {
  if (typeof value !== 'number' || !Number.isSafeInteger(value) || value < min || value > max) fail()
  return value
}

export function parseLayout(value: unknown): Layout {
  const root = fields(value, ['version', 'revision', 'workspaces'])
  if (root.version !== 1 && root.version !== 2) fail()
  const revision = integer(root.revision ?? 0, 0, Number.MAX_SAFE_INTEGER)
  const workspaceIds = new Set<string>()
  let total = 0
  const workspaces = list(root.workspaces, 1, 8).map(value => {
    const workspace = fields(value, ['id', 'name', 'pages'])
    const pageIds = new Set<string>()
    const pages = list(workspace.pages, 1, 8).map(value => {
      const page = fields(value, ['id', 'name', 'widgets'])
      const widgetIds = new Set<string>()
      const widgets = list(page.widgets, 0, 24).map(value => {
        const widget = fields(value, ['id', 'title', 'type', 'icon', 'color', 'width', 'height', 'source', 'refreshMs'])
        const { type, icon, color, source, refreshMs } = widget
        if (++total > 256 || typeof type !== 'string' || !Object.hasOwn(registry, type)) fail()
        if (icon != null && !icons.includes(icon as Icon)) fail()
        if (color != null && (typeof color !== 'string' || !/^#[a-f0-9]{6}$/i.test(color))) fail()
        if (source != null && (typeof source !== 'string' || !/^[A-Za-z0-9_./:-]{1,160}$/.test(source))) fail()
        return { id: unique(widget.id, widgetIds), title: label(widget.title, 60), type: type as Kind, icon: icon as Icon | null | undefined,
          color: color as string | null | undefined, source: source as string | null | undefined,
          width: integer(widget.width ?? (root.version === 1 ? 1 : undefined), 1, 4),
          height: integer(widget.height ?? (root.version === 1 ? 1 : undefined), 1, 3),
          refreshMs: refreshMs == null ? null : integer(refreshMs, 1000, 30000) }
      })
      return { id: unique(page.id, pageIds), name: label(page.name, 50), widgets }
    })
    return { id: unique(workspace.id, workspaceIds), name: label(workspace.name, 50), pages }
  })
  return { version: 2, revision, workspaces }
}

export function moveWidget(widgets: Widget[], active: string, target: string): Widget[] {
  const from = widgets.findIndex(item => item.id === active)
  const to = widgets.findIndex(item => item.id === target)
  if (from < 0 || to < 0 || from === to) return widgets
  const next = [...widgets]
  const [item] = next.splice(from, 1)
  if (item) next.splice(to, 0, item)
  return next
}
export function resizeWidget(widget: Widget, width: number, height: number): Widget {
  return { ...widget, width: Math.max(1, Math.min(4, Math.round(width))), height: Math.max(1, Math.min(3, Math.round(height))) }
}
