import { useT } from '../i18n'
import { useState, type FormEvent } from 'react'
import { KeyRound } from 'lucide-react'
import { api } from '../api'
import { Heading } from '../components/Panels'
import { useSession } from './session'
import { Capacitor } from '@capacitor/core'
import { Link } from 'react-router-dom'

export function Settings() {
  const t = useT()
  const { token, replace } = useSession()
  const [input, setInput] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  async function connect(e: FormEvent) {
    e.preventDefault()
    const value = input.trim()
    setBusy(true); setError('')
    try {
      await api.apps(value, new AbortController().signal)
      replace(value)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Connection failed.')
    } finally { setBusy(false) }
  }
  if (Capacitor.isNativePlatform()) return <section className="panel settings"><Heading title={t("Device access")}><KeyRound size={18}/></Heading>
    <p>{t("Manage your trusted Host in Connection. Paired credentials stay encrypted in Android Keystore; do not paste a browser token here.")}</p>
    <Link className="primary" to="/connection">{t("Manage connection")}</Link>
    <p>{t("The Windows owner assigns permissions and can revoke this Controller from Trusted Devices.")}</p>
  </section>
  return <section className="panel settings"><Heading title={t("Device access")}><KeyRound size={18}/></Heading>
    <p>{t("On Windows, open DEVDECK Host → Open dashboard to create temporary local browser access. Paste that token here; it expires automatically and stays in memory only.")}</p>
    <p>{t("Configured development tokens are for local development. Android uses secure pairing instead.")}</p>
    {token && <div className="detail"><strong>{t("Device authenticated")}</strong><button onClick={() => replace('')}>{t("Disconnect")}</button></div>}
    <form onSubmit={connect}><label htmlFor="device">{t("Device token")}</label><input type="password" id="device" autoComplete="off"
      autoCapitalize="none" spellCheck={false} required minLength={32} value={input} onChange={e => setInput(e.target.value)}/>
      <button className="primary" disabled={busy || input.trim().length < 32}>{busy ? t("Connecting…") : t("Connect device")}</button></form>
    {error && <p className="message warning" role="alert">{t(error)}</p>}
  </section>
}
