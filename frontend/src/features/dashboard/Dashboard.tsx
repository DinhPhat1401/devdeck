import { useT } from '../../i18n'
import { useEffect, useState, type CSSProperties, type ChangeEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { DndContext, KeyboardSensor, PointerSensor, closestCenter, useDraggable, useDroppable, useSensor, useSensors } from '@dnd-kit/core'
import { Activity, AppWindow, Clock, Command, Monitor, Volume2, Wifi, Grip, Grid2X2 } from 'lucide-react'
import { Capacitor } from '@capacitor/core'
import { deviceWindow } from './preferences'
import { ApiError, request } from '../../api'
import { useConnection } from '../connectivity/transport'
import { useControlAccess } from '../connectivity/useControlAccess'
import { useSession } from '../session'
import { createWidget, defaultLayout, icons, moveWidget, parseLayout, registry, resizeWidget,
  type Kind, type Layout, type Page, type Widget } from './model'
import { metricKinds, TelemetrySubscription, WidgetContent } from './Widgets'

const symbols = { activity: Activity, app: AppWindow, clock: Clock, command: Command, monitor: Monitor, volume: Volume2, wifi: Wifi }
const layoutKey = (server: string | null) => 'devdeck-layout-v2:' + (server ?? 'browser')
const pageKey = (server: string | null) => layoutKey(server) + ':selection'

function cached(server: string | null): Layout {
  try {
    const data = localStorage.getItem(layoutKey(server))
    return data ? parseLayout(JSON.parse(data)) : defaultLayout()
  } catch { return defaultLayout() }
}
function store(server: string | null, layout: Layout) {
  try { localStorage.setItem(layoutKey(server), JSON.stringify(layout)) } catch { /* offline cache is optional */ }
}
function selection(server: string | null): { workspace?: string; page?: string } {
  try { return JSON.parse(localStorage.getItem(pageKey(server)) ?? '{}') ?? {} } catch { return {} }
}

export function Dashboard() {
  const server = useConnection(s => s.serverId)
  return <DashboardEditor key={server ?? 'browser'} server={server}/>
}

function DashboardEditor({ server }: { server: string | null }) {
  const t = useT()
  const token = useSession(s => s.token)
  const ready = useControlAccess('FULL_CONTROL')
  const generation = useConnection(s => s.generation)
  const cache = useQueryClient()
  const [offline] = useState(() => cached(server))
  const [selected, select] = useState(() => selection(server))
  const [draft, setDraft] = useState<Layout>()
  const [type, setType] = useState<Kind>('app')
  const [error, setError] = useState('')
  const [settings, setSettings] = useState<string>()
  const query = useQuery({ queryKey: ['dashboard', server], enabled: ready, staleTime: 10_000,
    queryFn: async ({ signal }) => {
      const routeGeneration = useConnection.getState().generation
      const result = parseLayout(await request<unknown>('dashboard', token, signal))
      if (signal.aborted || useConnection.getState().generation !== routeGeneration)
        throw new Error('Connection changed while reading dashboard')
      store(server, result)
      return result
    } })
  useEffect(() => { if (ready) void cache.invalidateQueries({ queryKey: ['dashboard', server] }, { cancelRefetch: false }) },
    [cache, generation, ready, server])
  const save = useMutation({
    mutationFn: async (value: Layout) => {
      const result = await request<unknown>('dashboard', token, undefined, 'PUT', parseLayout(value))
      return parseLayout(result)
    },
    onSuccess: value => { store(server, value); cache.setQueryData(['dashboard', server], value); setDraft(undefined); setError('') },
    onError: error => setError(error instanceof ApiError && error.status === 409 ?
      'Another device saved a newer layout. Cancel this draft and reload before editing again.' : error.message),
  })
  const layout = draft ?? query.data ?? offline
  const workspace = layout.workspaces.find(w => w.id === selected.workspace) ?? layout.workspaces[0]!
  const page = workspace.pages.find(p => p.id === selected.page) ?? workspace.pages[0]!
  const sensors = useSensors(useSensor(PointerSensor, { activationConstraint: { distance: 6 } }), useSensor(KeyboardSensor))
  const edit = !!draft

  function choose(workspaceId: string, pageId?: string) {
    const next = { workspace: workspaceId, page: pageId }
    select(next)
    setSettings(undefined)
    try { localStorage.setItem(pageKey(server), JSON.stringify(next)) } catch { /* selection stays in memory */ }
  }
  function replacePage(next: Page) {
    setDraft({ ...layout, workspaces: layout.workspaces.map(w => w.id === workspace.id ? {
      ...w, pages: w.pages.map(p => p.id === page.id ? next : p),
    } : w) })
  }
  function replaceWidgets(widgets: Widget[]) { replacePage({ ...page, widgets }) }
  function revise(widget: Widget) { replaceWidgets(page.widgets.map(item => item.id === widget.id ? widget : item)) }
  function modifyName(kind: 'workspace' | 'page', add: boolean) {
    const current = kind === 'workspace' ? workspace.name : page.name
    const name = window.prompt(t(add ? kind === 'workspace' ? 'New workspace name' : 'New page name' : kind === 'workspace' ? 'Rename workspace prompt' : 'Rename page prompt'), add ? '' : current)?.trim()
    if (!name || name.length > 50) return
    const id = crypto.randomUUID()
    if (kind === 'workspace') {
      setDraft({ ...layout, workspaces: add ? [...layout.workspaces, { id, name, pages: [{ id: 'overview', name: 'Overview', widgets: [] }] }]
        : layout.workspaces.map(w => w.id === workspace.id ? { ...w, name } : w) })
      if (add) choose(id)
    } else if (add) {
      setDraft({ ...layout, workspaces: layout.workspaces.map(w => w.id === workspace.id ?
        { ...w, pages: [...w.pages, { id, name, widgets: [] }] } : w) })
      choose(workspace.id, id)
    } else replacePage({ ...page, name })
  }
  function remove(kind: 'workspace' | 'page') {
    if (!window.confirm(t(kind === 'workspace' ? 'Remove this workspace and its widgets?' : 'Remove this page and its widgets?'))) return
    setDraft({ ...layout, workspaces: kind === 'workspace' ? layout.workspaces.filter(w => w.id !== workspace.id)
      : layout.workspaces.map(w => w.id === workspace.id ? { ...w, pages: w.pages.filter(p => p.id !== page.id) } : w) })
  }
  async function importFile(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return
    try {
      if (file.size > 65536) throw new Error('Choose a layout file smaller than 64 KiB.')
      const imported = parseLayout(JSON.parse(await file.text()))
      setDraft({ ...imported, revision: layout.revision })
      setSettings(undefined)
      setError('')
    } catch (reason) { setError(reason instanceof Error ? reason.message : 'Import failed') }
  }
  function exportFile() {
    const json = JSON.stringify(layout, null, 2)
    if (Capacitor.isNativePlatform()) {
      void deviceWindow.exportLayout({ json: JSON.stringify(layout) }).catch(() => setError('Could not export layout.'))
      return
    }
    const url = URL.createObjectURL(new Blob([json], { type: 'application/json' }))
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = 'devdeck-dashboard.json'
    anchor.click()
    setTimeout(() => URL.revokeObjectURL(url), 500)
  }

  return <section className="deck-board">
    {!draft && page.widgets.some(item => metricKinds.includes(item.type)) && <TelemetrySubscription/>}
    <div className="panel deck-tools">
      <label>{t("Workspace layout ")}<select value={workspace.id} onChange={e => choose(e.target.value)}>
        {layout.workspaces.map(w => <option key={w.id} value={w.id}>{w.name}</option>)}</select></label>
      <label>{t("Dashboard page ")}<select value={page.id} onChange={e => choose(workspace.id, e.target.value)}>
        {workspace.pages.map(p => <option key={p.id} value={p.id}>{p.name}</option>)}</select></label>
      {!draft ? <button onClick={() => { setDraft(layout); setError('') }}>{t("Edit layout")}</button> : <>
        <button disabled={!ready || save.isPending} onClick={() => save.mutate(draft)}>{save.isPending ? t("Saving…") : t("Save layout")}</button>
        <button disabled={save.isPending} onClick={() => { setDraft(undefined); setSettings(undefined); setError('') }}>{t("Cancel editing")}</button>
      </>}
      <button onClick={exportFile}>{t("Export layout")}</button>
      {!ready && <small>{t("Viewing saved or default layout offline. Connect to save changes.")}</small>}
      {query.isError && ready && <small>{t("Shared layout unavailable. Showing last known layout.")}</small>}
    </div>
    {edit && <div className="panel deck-tools" inert={save.isPending}>
      <button disabled={layout.workspaces.length >= 8} onClick={() => modifyName('workspace', true)}>{t("Add workspace")}</button>
      <button onClick={() => modifyName('workspace', false)}>{t("Rename workspace")}</button>
      <button disabled={layout.workspaces.length <= 1} onClick={() => remove('workspace')}>{t("Remove workspace")}</button>
      <button disabled={workspace.pages.length >= 8} onClick={() => modifyName('page', true)}>{t("Add page")}</button>
      <button onClick={() => modifyName('page', false)}>{t("Rename page")}</button>
      <button disabled={workspace.pages.length <= 1} onClick={() => remove('page')}>{t("Remove page")}</button>
      <label>{t("Widget ")}<select value={type} onChange={e => setType(e.target.value as Kind)}>
        {Object.entries(registry).map(([id, item]) => <option value={id} key={id}>{t(item.title)}</option>)}</select></label>
      <button disabled={page.widgets.length >= 24} onClick={() => {
        const item = createWidget(type)
        replaceWidgets([...page.widgets, item]); setSettings(item.id)
      }}>{t("Add widget")}</button>
      <label>{t("Import layout ")}<input type="file" accept=".json,application/json" onChange={e => void importFile(e)}/></label>
      <button onClick={() => { if (window.confirm(t('Reset the draft to the default layout?'))) {
        setDraft({ ...defaultLayout(), revision: layout.revision }); setSettings(undefined)
      } }}>{t("Reset layout")}</button>
    </div>}
    {error && <p className="panel" role="alert">{t(error)}</p>}
    <DndContext sensors={sensors} collisionDetection={closestCenter} onDragEnd={({ active, over }) => {
      if (edit && over) replaceWidgets(moveWidget(page.widgets, String(active.id), String(over.id)))
    }}>
      <div className="deck-grid" aria-label={page.name} inert={save.isPending}>
        {page.widgets.map((widget, index) => <Tile key={widget.id} widget={widget} edit={edit}
          optionsOpen={settings === widget.id}
          settings={() => setSettings(settings === widget.id ? undefined : widget.id)}
          revise={revise} remove={() => replaceWidgets(page.widgets.filter(item => item.id !== widget.id))}
          duplicate={page.widgets.length >= 24 ? undefined : () => {
            const copy = { ...widget, id: crypto.randomUUID() }
            const widgets = [...page.widgets]
            widgets.splice(index + 1, 0, copy)
            replaceWidgets(widgets)
          }}
          move={offset => {
            const target = page.widgets[index + offset]
            if (target) replaceWidgets(moveWidget(page.widgets, widget.id, target.id))
          }}/>)}
      </div>
    </DndContext>
    {!page.widgets.length && <div className="panel"><Grid2X2 size={20}/><p>{t("No widgets on this page.")}</p></div>}
  </section>
}

function Tile({ widget, edit, optionsOpen, settings, revise, remove, duplicate, move }: {
  widget: Widget; edit: boolean; optionsOpen: boolean; settings: () => void; revise: (widget: Widget) => void
  remove: () => void; duplicate?: () => void; move: (direction: number) => void
}) {
  const t = useT()
  const { setNodeRef, setActivatorNodeRef, attributes, listeners, transform, isDragging } = useDraggable({ id: widget.id, disabled: !edit })
  const { setNodeRef: dropRef, isOver } = useDroppable({ id: widget.id, disabled: !edit })
  const Icon = symbols[widget.icon ?? registry[widget.type].icon]
  const style = { '--widget-columns': widget.width, '--widget-rows': widget.height,
    '--widget-color': widget.color ?? 'var(--deck-accent)',
    transform: transform ? 'translate3d(' + transform.x + 'px,' + transform.y + 'px,0)' : undefined,
    zIndex: isDragging ? 2 : undefined } as CSSProperties
  return <article className={'panel deck-tile' + (isOver && edit ? ' deck-drop' : '')} style={style}
    ref={node => { setNodeRef(node); dropRef(node) }}>
    <div className="deck-title"><Icon size={18}/><h2>{widget.title}</h2></div>
    {edit ? <>
      <div className="deck-tools">
        <button className="deck-drag" aria-label={t("Drag ") + widget.title} ref={setActivatorNodeRef} {...attributes} {...listeners}><Grip size={18}/></button>
        <button aria-label={t("Move ") + widget.title + t(" earlier")} onClick={() => move(-1)}>↑</button>
        <button aria-label={t("Move ") + widget.title + t(" later")} onClick={() => move(1)}>↓</button>
        <button aria-expanded={optionsOpen} onClick={settings}>{t("Widget settings")}</button>
        <button onClick={duplicate} disabled={!duplicate}>{t("Duplicate")}</button><button onClick={remove}>{t("Remove widget")}</button>
      </div>
      {optionsOpen && <div className="deck-fields">
        <label>{t("Title ")}<input maxLength={60} value={widget.title} onChange={e => revise({ ...widget, title: e.target.value })}/></label>
        <label>{t("Icon ")}<select value={widget.icon ?? registry[widget.type].icon} onChange={e => revise({ ...widget, icon: e.target.value as Widget['icon'] })}>
          {icons.map(icon => <option key={icon}>{icon}</option>)}</select></label>
        <label>{t("Color ")}<input type="color" value={widget.color ?? '#94b8ff'} onChange={e => revise({ ...widget, color: e.target.value })}/></label>
        <label>{t("Width in columns ")}<select value={widget.width} onChange={e => revise(resizeWidget(widget, Number(e.target.value), widget.height))}>
          {[1, 2, 3, 4].map(size => <option key={size}>{size}</option>)}</select></label>
        <label>{t("Height in rows ")}<select value={widget.height} onChange={e => revise(resizeWidget(widget, widget.width, Number(e.target.value)))}>
          {[1, 2, 3].map(size => <option key={size}>{size}</option>)}</select></label>
        {registry[widget.type].source && <label>{t(registry[widget.type].source)}<input value={widget.source ?? ''} maxLength={160}
          onChange={e => revise({ ...widget, source: e.target.value || null })}/></label>}
        <label>{t("Refresh interval ")}<select value={widget.refreshMs ?? ''} onChange={e => revise({ ...widget, refreshMs: Number(e.target.value) || null })}>
          <option value="">{t("Default")}</option>{[1000, 2000, 3000, 5000, 10000, 30000].map(ms => <option value={ms} key={ms}>{ms / 1000}{t("s")}</option>)}</select></label>
      </div>}
    </> : <div className="deck-value"><WidgetContent widget={widget}/></div>}
  </article>
}
