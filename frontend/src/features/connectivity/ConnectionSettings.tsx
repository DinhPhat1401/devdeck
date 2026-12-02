import { useEffect, useState, type FormEvent } from 'react'
import { Check, Link2, RefreshCw, Shield, Unplug, Wifi, Usb } from 'lucide-react'
import { Heading } from '../../components/Panels'
import { Capacitor } from '@capacitor/core'
import { connectionManager, nativeConnection, useConnection, type Preference } from './transport'
import { useSession } from '../session'
import { DiagnosticsBenchmark } from './DiagnosticsBenchmark'
import { useHealth } from '../queries'
import { connectionDefaults } from './connectionDefaults'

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
  const defaults = connectionDefaults(import.meta.env.DEV)
  const [pairingBaseUrl, setPairingBaseUrl] = useState(defaults.pairingBaseUrl)
  const [usbBaseUrl, setUsbBaseUrl] = useState(defaults.usbBaseUrl)
  const [wifiBaseUrl, setWifiBaseUrl] = useState('')
  const [pairingCode, setPairingCode] = useState('')
  const [fingerprint, setFingerprint] = useState('')
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const timer = setInterval(() => { if (!document.hidden) setNow(Date.now()) }, 1000)
    return () => clearInterval(timer)
  }, [])

  async function pair(event: FormEvent) {
    event.preventDefault()
    setBusy(true); setMessage(''); setError('')
    try {
      const paired = await nativeConnection.pair({ pairingBaseUrl: pairingBaseUrl.trim(),
        usbBaseUrl: usbBaseUrl.trim(), wifiBaseUrl: wifiBaseUrl.trim(), pairingCode: pairingCode.trim(),
        certificateSha256: fingerprint.trim() })
      replace('__native_device__')
      setPairingCode('')
      setMessage(`Paired with ${paired.serverName || 'the DEVDECK computer'}.`)
      await connectionManager.reconnect()
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Pairing failed.')
    } finally { setBusy(false) }
  }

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
          status.state === 'UNAUTHORIZED' ? 'Unauthorized' : status.state === 'CONNECTED_BROWSER' ? 'Browser connected' : 'Offline'}</strong></div>
      <div className="detail"><small>Paired computer</small><strong>{status.serverName ?? 'Not paired'}</strong></div>
      <div className="detail"><small>Active server address</small><strong>{status.address ?? 'Unavailable'}</strong></div>
      <div className="detail"><small>Request RTT</small><strong>{status.rttMs === null ? 'Unavailable' : `${status.rttMs} ms`}</strong></div>
      <div className="detail"><small>Last successful request</small><strong>{status.lastSuccessAt ? new Date(status.lastSuccessAt).toLocaleTimeString() : 'Never'}</strong></div>
      <div className="detail"><small>USB tunnel</small><strong>{status.usbTunnelAvailable ? 'Verified by Windows host' : 'Not verified'}</strong></div>
      <div className="detail"><small>Wi-Fi network</small><strong>{status.wifiAvailable ? 'Available' : 'Unavailable'}</strong></div>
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
        <button className="primary" disabled={busy} onClick={() => { if (native) void connectionManager.reconnect(); else void health.refetch() }}><RefreshCw size={16}/> Reconnect</button>
        {native && status.paired && <button disabled={busy} onClick={() => void unpair()}><Unplug size={16}/> Unpair</button>}
      </div>
    </div>
    {native && !status.paired && <form onSubmit={pair}>
      <Heading title="Pair this phone"><Shield size={17}/></Heading>
      <p>For local development, use the debug APK with the loopback USB address. For Wi-Fi or release APKs, configure HTTPS on the computer and compare its certificate fingerprint before pairing.</p>
      <label htmlFor="pairing-base">Pairing address</label><input id="pairing-base" autoCapitalize="none" spellCheck={false} required value={pairingBaseUrl} onChange={event => setPairingBaseUrl(event.target.value)}/>
      <label htmlFor="usb-base"><Usb size={14}/> USB address</label><input id="usb-base" autoCapitalize="none" spellCheck={false} required value={usbBaseUrl} onChange={event => setUsbBaseUrl(event.target.value)}/>
      <label htmlFor="wifi-base"><Wifi size={14}/> Paired Wi-Fi address (optional)</label><input id="wifi-base" autoCapitalize="none" spellCheck={false} value={wifiBaseUrl} onChange={event => setWifiBaseUrl(event.target.value)} placeholder="https://computer.local:8443"/>
      <label htmlFor="pair-code">One-time pairing code</label><input id="pair-code" type="password" autoComplete="off" autoCapitalize="none" required minLength={24} value={pairingCode} onChange={event => setPairingCode(event.target.value)}/>
      <label htmlFor="cert-pin">Server SHA-256 certificate fingerprint</label><input id="cert-pin" autoComplete="off" autoCapitalize="characters" spellCheck={false} value={fingerprint} onChange={event => setFingerprint(event.target.value)} placeholder="Required for HTTPS pairing"/>
      <button className="primary" disabled={busy || pairingCode.trim().length < 24}>{busy ? 'Pairing…' : 'Verify and pair'}</button>
    </form>}
    <DiagnosticsBenchmark/>
    {!native && <p>Browser development uses the same-origin Vite proxy. Use Settings to authenticate this browser session.</p>}
    {message && <p role="status" className="message"><Check size={15}/>{message}</p>}
    {(error || status.error) && <p role="alert" className="message warning">{error || status.error}</p>}
  </section>
}
