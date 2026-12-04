import { useT } from '../i18n'
import { type ReactNode } from 'react'
import { Activity, LockKeyhole, type LucideIcon } from 'lucide-react'
import { Link } from 'react-router-dom'
import { ApiError } from '../api'
import { useSession } from '../features/session'

export function Heading({ title, children }: { title: string; children?: ReactNode }) {
  return <div className="section-head"><h2>{title}</h2>{children}</div>
}
export function DataMessage({ pending, error }: { pending: boolean; error: Error | null }) {
  const t = useT()
  const token = useSession(s => s.token)
  if (!token) return <p className="message"><LockKeyhole size={16} />{t("Device access required.")}<Link to="/settings">{t("Open settings")}</Link></p>
  if (error) return <p className="message warning" role="alert">{error instanceof ApiError ? t(error.message) : t("Backend connection failed.")}</p>
  return pending ? <p className="message"><Activity size={16} />{t("Loading…")}</p> : null
}
export function DisabledControl({ icon: Icon, title, detail }: { icon: LucideIcon; title: string; detail: string }) {
  return <button className="control-row" disabled><span className="icon-box"><Icon size={19}/></span>
    <span><strong>{title}</strong><small>{detail}</small></span><LockKeyhole size={15} className="ml-auto shrink-0"/></button>
}
