import { useT } from '../../i18n'
import { LanguageSelector } from '../../components/LanguageSelector'
import { useEffect, useState } from 'react'
import { Check, Link2, RefreshCw, Unplug } from 'lucide-react'
import { Heading } from '../../components/Panels'
import { Capacitor } from '@capacitor/core'
import { connectionManager, nativeConnection, useConnection, type Preference } from './transport'
import { useSession } from '../session'
import { DiagnosticsBenchmark } from './DiagnosticsBenchmark'
import { useHealth } from '../queries'
import { PairingForm } from './PairingForm'

const modes: { id: Preference; label: string }[] = [
  { id: 'AUTO_USB_FIRST', label: 'Auto (USB first)' },
  { id: 'USB_ONLY', label: 'USB only' },
  { id: 'WIFI_ONLY', label: 'Wi-Fi only' },
]

export function ConnectionSettings() {
  const t = useT()
  const native = Capacitor.isNativePlatform()
  const health = useHealth()
  const status = useConnection()
  const replace = useSession(state => state.replace)
  const [busy, setBusy] = useState(false)
  const [changingHost, setChangingHost] = useState(false)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const timer = setInterval(() => { if (!document.hidden) setNow(Date.now()) }, 1000)
    return () => clearInterval(timer)
  }, [])

  async function unpair() {
    setBusy(true); setError(''); setMessage('')
    try {
      const result = await nativeConnection.unpair()
      replace('')
      await connectionManager.reconnect()
      setMessage(result.serverRevoked ? 'This phone was unpaired and its server credential was revoked.'
        : 'This phone was unpaired locally. Server revocation was not confirmed; revoke it from an authenticated connection when available.')
    }
    catch (reason) { setError(reason instanceof Error ? reason.message : 'Unpairing failed.') }
    finally { setBusy(false) }
  }

  return <section className="panel settings connection-settings">
    <Heading title={t("Computer connection")}><Link2 size={18}/></Heading>
    <LanguageSelector id="connection-language"/>
    <div className="connection-grid">
      <div className="detail"><small>{t("Active transport")}</small><strong>{status.state === 'CONNECTED_USB' ? t("USB connected") :
        status.state === 'CONNECTED_WIFI' ? t("Wi-Fi connected") : status.state === 'SWITCHING' ? t("Switching") :
          status.state === 'UNAUTHORIZED' ? t("Unauthorized") : status.state === 'CONNECTED_BROWSER' ? t("Browser connected") : status.state === 'CONNECTING' ? t("Connecting") : status.state === 'AUTHENTICATING' ? t("Authenticating") : status.state === 'RECONNECTING' ? t("Reconnecting") : status.state === 'ERROR' ? t("Error") : t("Offline")}</strong></div>
      <div className="detail"><small>{t("Paired computer")}</small><strong>{status.serverName ?? t("Not paired")}</strong></div>
      <div className="detail"><small>{t("Active server address")}</small><strong>{status.address ?? t("Unavailable")}</strong></div>
      <div className="detail"><small>{t("Request RTT")}</small><strong>{status.rttMs === null ? t("Unavailable") : t("{0} ms", String(status.rttMs))}</strong></div>
      <div className="detail"><small>{t("Last successful request")}</small><strong>{status.lastSuccessAt ? new Date(status.lastSuccessAt).toLocaleTimeString() : t("Never")}</strong></div>
      <div className="detail"><small>{t("USB tunnel")}</small><strong>{status.usbTunnelAvailable ? t("Verified by Windows host") : t("Not verified")}</strong></div>
      <div className="detail"><small>{t("Wi-Fi network")}</small><strong>{status.wifiAvailable ? t("Available") : t("Unavailable")}</strong></div>
      <div className="detail"><small>{t("Host identity")}</small><strong>{native && status.authenticated ? t("Provisioned key and hostname verified") : t("Not verified on a native route")}</strong></div>
      <div className="detail"><small>{t("Authentication")}</small><strong>{status.authenticated ? t("Authenticated") : status.paired ? t("Not verified") : t("Not paired")}</strong></div>
      <div className="detail"><small>{t("Last telemetry")}</small><strong>{status.lastTelemetryAt ? new Date(status.lastTelemetryAt).toLocaleTimeString() : t("Unavailable")}</strong></div>
    </div>
    <details className="deck-diagnostics"><summary>{t("Diagnostics")}</summary><dl>
      <dt>{t("Paired server ID")}</dt><dd>{status.serverId ?? t("Unavailable")}</dd>
      <dt>{t("Verified USB route")}</dt><dd>{status.usbReady ? t("Ready") : t("Unavailable")}</dd>
      <dt>{t("Verified Wi-Fi route")}</dt><dd>{status.wifiReady ? t("Ready") : t("Unavailable")}</dd>
      <dt>{t("Last successful health check")}</dt><dd>{status.lastSuccessAt ? new Date(status.lastSuccessAt).toLocaleString() : t("Never")}</dd>
      <dt>{t("Connection uptime")}</dt><dd>{status.connectedSince ? Math.max(0, Math.floor((now - status.connectedSince) / 1000)) + t(" s") : t("Unavailable")}</dd>
      <dt>{t("Reconnections")}</dt><dd>{status.reconnectCount}</dd>
      <dt>{t("Last transport switch reason")}</dt><dd>{status.lastSwitchReason ?? t("Unavailable")}</dd>
    </dl></details>
    <div className="detail-group">
      <label htmlFor="connection-mode">{t("Connection preference")}</label>
      <select id="connection-mode" value={status.preference} disabled={!native || busy}
        onChange={event => void connectionManager.setPreference(event.target.value as Preference)}>
        {modes.map(mode => <option key={mode.id} value={mode.id}>{t(mode.label)}</option>)}
      </select>
      <div className="connection-actions">
        <button className="primary" disabled={busy} onClick={() => { if (native) { setChangingHost(false); void connectionManager.resumeConnection() } else void health.refetch() }}><RefreshCw size={16}/>{t(" Reconnect")}</button>
        {native && status.paired && <><button disabled={busy || status.paused} onClick={() => void connectionManager.disconnect()}>{t("Disconnect")}</button><button disabled={busy} onClick={() => { void connectionManager.disconnect().then(() => setChangingHost(true)).catch(() => setError('Could not suspend the current Host.')) }}>{t("Change computer")}</button></>}
        {native && status.paired && <button disabled={busy} onClick={() => { if (window.confirm(t("Forget this Host on this phone? Server revocation may require owner action if disconnected."))) void unpair() }}><Unplug size={16}/>{t(" Unpair")}</button>}
      </div>
    </div>
    {native && (!status.paired || (changingHost && status.paused) || status.state === "UNAUTHORIZED") && <PairingForm/>}
    <p>{t("USB uses authenticated loopback TLS and an approved tunnel. Exact physical client attribution is unavailable.")}</p>
    <div className="detail"><small>{t("Granted permission")}</small><strong>{status.permissionProfile ?? t("Unverified")}</strong></div>
    <DiagnosticsBenchmark/>
    {!native && <p>{t("Browser development uses the same-origin Vite proxy. Use Settings to authenticate this browser session.")}</p>}
    {message && <p role="status" className="message"><Check size={15}/>{t(message)}</p>}
    {(error || status.error) && <p role="alert" className="message warning">{t(error || status.error || '')}</p>}
  </section>
}
