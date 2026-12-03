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
    <Heading title="Computer connection"><Link2 size={18}/></Heading>
    <div className="connection-grid">
      <div className="detail"><small>Active transport</small><strong>{status.state === 'CONNECTED_USB' ? 'USB connected' :
        status.state === 'CONNECTED_WIFI' ? 'Wi-Fi connected' : status.state === 'SWITCHING' ? 'Switching' :
          status.state === 'UNAUTHORIZED' ? 'Unauthorized' : status.state === 'CONNECTED_BROWSER' ? 'Browser connected' : status.state === 'CONNECTING' ? 'Connecting' : status.state === 'AUTHENTICATING' ? 'Authenticating' : status.state === 'RECONNECTING' ? 'Reconnecting' : status.state === 'ERROR' ? 'Error' : 'Offline'}</strong></div>
      <div className="detail"><small>Paired computer</small><strong>{status.serverName ?? 'Not paired'}</strong></div>
      <div className="detail"><small>Active server address</small><strong>{status.address ?? 'Unavailable'}</strong></div>
      <div className="detail"><small>Request RTT</small><strong>{status.rttMs === null ? 'Unavailable' : `${status.rttMs} ms`}</strong></div>
      <div className="detail"><small>Last successful request</small><strong>{status.lastSuccessAt ? new Date(status.lastSuccessAt).toLocaleTimeString() : 'Never'}</strong></div>
      <div className="detail"><small>USB tunnel</small><strong>{status.usbTunnelAvailable ? 'Verified by Windows host' : 'Not verified'}</strong></div>
      <div className="detail"><small>Wi-Fi network</small><strong>{status.wifiAvailable ? 'Available' : 'Unavailable'}</strong></div>
      <div className="detail"><small>Host identity</small><strong>{native && status.authenticated ? "Provisioned key and hostname verified" : "Not verified on a native route"}</strong></div>
      <div className="detail"><small>Authentication</small><strong>{status.authenticated ? 'Authenticated' : status.paired ? 'Not verified' : 'Not paired'}</strong></div>
      <div className="detail"><small>Last telemetry</small><strong>{status.lastTelemetryAt ? new Date(status.lastTelemetryAt).toLocaleTimeString() : 'Unavailable'}</strong></div>
    </div>
    <details className="deck-diagnostics"><summary>Diagnostics</summary><dl>
      <dt>Paired server ID</dt><dd>{status.serverId ?? "Unavailable"}</dd>
      <dt>Verified USB route</dt><dd>{status.usbReady ? "Ready" : "Unavailable"}</dd>
      <dt>Verified Wi-Fi route</dt><dd>{status.wifiReady ? "Ready" : "Unavailable"}</dd>
      <dt>Last successful health check</dt><dd>{status.lastSuccessAt ? new Date(status.lastSuccessAt).toLocaleString() : "Never"}</dd>
      <dt>Connection uptime</dt><dd>{status.connectedSince ? Math.max(0, Math.floor((now - status.connectedSince) / 1000)) + " s" : "Unavailable"}</dd>
      <dt>Reconnections</dt><dd>{status.reconnectCount}</dd>
      <dt>Last transport switch reason</dt><dd>{status.lastSwitchReason ?? "Unavailable"}</dd>
    </dl></details>
    <div className="detail-group">
      <label htmlFor="connection-mode">Connection preference</label>
      <select id="connection-mode" value={status.preference} disabled={!native || busy}
        onChange={event => void connectionManager.setPreference(event.target.value as Preference)}>
        {modes.map(mode => <option key={mode.id} value={mode.id}>{mode.label}</option>)}
      </select>
      <div className="connection-actions">
        <button className="primary" disabled={busy} onClick={() => { if (native) { setChangingHost(false); void connectionManager.resumeConnection() } else void health.refetch() }}><RefreshCw size={16}/> Reconnect</button>
        {native && status.paired && <><button disabled={busy || status.paused} onClick={() => void connectionManager.disconnect()}>Disconnect</button><button disabled={busy} onClick={() => { void connectionManager.disconnect().then(() => setChangingHost(true)).catch(() => setError('Could not suspend the current Host.')) }}>Change computer</button></>}
        {native && status.paired && <button disabled={busy} onClick={() => { if (window.confirm("Forget this Host on this phone? Server revocation may require owner action if disconnected.")) void unpair() }}><Unplug size={16}/> Unpair</button>}
      </div>
    </div>
    {native && (!status.paired || (changingHost && status.paused) || status.state === "UNAUTHORIZED") && <PairingForm/>}
    <p>USB uses authenticated loopback TLS and an approved tunnel. Exact physical client attribution is unavailable.</p>
    <div className="detail"><small>Granted permission</small><strong>{status.permissionProfile ?? 'Unverified'}</strong></div>
    <DiagnosticsBenchmark/>
    {!native && <p>Browser development uses the same-origin Vite proxy. Use Settings to authenticate this browser session.</p>}
    {message && <p role="status" className="message"><Check size={15}/>{message}</p>}
    {(error || status.error) && <p role="alert" className="message warning">{error || status.error}</p>}
  </section>
}
