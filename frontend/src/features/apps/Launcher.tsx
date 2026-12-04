import { useT } from '../../i18n'
import { useMutation, useQuery } from '@tanstack/react-query'
import { ArrowUpRight, AppWindow, BookOpen, Code2, Globe, LayoutGrid, Terminal, FileText } from 'lucide-react'
import { Link } from 'react-router-dom'
import { api, CommandOutcomeUnknownError, type Application } from '../../api'
import { DataMessage, Heading } from '../../components/Panels'
import { useApps } from '../queries'
import { useSession } from '../session'
import { useControlAccess } from '../connectivity/useControlAccess'
import { useState } from 'react'

const icons = { globe: Globe, notebook: FileText, terminal: Terminal, book: BookOpen, code: Code2 }

export function Launcher({ quick = false }: { quick?: boolean }) {
  const t = useT()
  const apps = useApps()
  const token = useSession(s => s.token)
  const canControl = useControlAccess('FULL_CONTROL')
  const [outcome, setOutcome] = useState<{ id: string; operation: 'app.launch' } | null>(null)
  const status = useQuery({ queryKey: ['command-status', outcome], enabled: !!outcome,
    queryFn: ({ signal }) => api.commandStatus(outcome!.id, outcome!.operation, token, signal), retry: false })
  const launch = useMutation({ mutationFn: (app: Application) => api.launch(app.id, token),
    onMutate: () => setOutcome(null),
    onError: error => setOutcome(error instanceof CommandOutcomeUnknownError ? { id: error.commandId, operation: 'app.launch' } : null) })
  const entries = quick ? apps.data?.filter(a => a.enabled).slice(0, 6) : apps.data
  return <section className="panel">
    <Heading title={quick ? t("Quick launch") : t("Application library")}>{quick &&
      <Link className="text-link" to="/apps">{t("View all ")}<ArrowUpRight size={14}/></Link>}</Heading>
    <DataMessage pending={apps.isPending} error={apps.error}/>
    {!apps.isError && entries && (entries.length ? <div className="app-grid">{entries.map(app => {
      const Icon = Object.hasOwn(icons, app.icon) ? icons[app.icon as keyof typeof icons] : AppWindow
      return <button key={app.id} className="app-tile" disabled={!app.enabled || !canControl || launch.isPending}
        onClick={() => launch.mutate(app)}><Icon size={23}/><strong>{app.name}</strong>
        <small>{!app.enabled ? t("Disabled") : launch.isPending && launch.variables.id === app.id ? t("Dispatching…") : t("Launch application")}</small></button>
    })}</div> : <div className="empty"><LayoutGrid/><strong>{quick ? t("No enabled applications") : t("Application registry is empty")}</strong>
      <small>{t("Configure applications in your local apps.json registry.")}</small></div>)}
    {!token && quick && <div className="registry-art" aria-hidden="true"><LayoutGrid size={34}/></div>}
    {launch.isSuccess && <p role="status" className="message">{t("Launch dispatched for ")}{launch.variables.name}.</p>}
    {launch.isError && <p role="alert" className="message warning">{launch.error.message}</p>}
    {outcome && <div className="detail"><span>{t("Command status: ")}{status.data?.state ?? t("unknown")}</span>
      <button disabled={status.isFetching} onClick={() => void status.refetch()}>{t("Check status")}</button></div>}
  </section>
}
