import { useT } from '../../i18n'
import { useEffect, useState, type FormEvent } from 'react'
import { Camera, Search, Shield } from 'lucide-react'
import { connectionManager, nativeConnection, type DiscoveredHost, type PermissionProfile, type Route } from './transport'
import { useSession } from '../session'

export function PairingForm() {
  const t = useT()
  const [payload, setPayload] = useState('')
  const [address, setAddress] = useState('')
  const [route, setRoute] = useState<Route>('usb')
  const [profile, setProfile] = useState<PermissionProfile>('MONITOR_ONLY')
  const [hosts, setHosts] = useState<DiscoveredHost[]>([])
  const [busy, setBusy] = useState(false)
  const [verification, setVerification] = useState('')
  const [message, setMessage] = useState('')
  useEffect(() => {
    const listener = nativeConnection.addListener('pairingProgress', event => {
      setVerification(event.verification ?? '')
      setMessage('Compare this verification value on Windows, then explicitly approve this phone there.')
    })
    return () => { void listener.then(handle => handle.remove()) }
  }, [])
  async function scan() {
    try { setPayload((await nativeConnection.scanQr()).payload); setMessage('Windows QR loaded. Choose a route and verify to request approval.') }
    catch { setMessage('Scan cancelled or QR invalid/expired. Open Pair Device on Windows and try again.') }
  }
  async function discover() {
    setBusy(true)
    try { setHosts((await nativeConnection.discover()).hosts); setMessage('Results are untrusted address hints. A trusted Windows QR is still required.') }
    catch { setMessage('Discovery unavailable. Check Wi-Fi or enter a private address/hostname manually.') }
    finally { setBusy(false) }
  }
  async function pair(event: FormEvent) {
    event.preventDefault(); setBusy(true); setVerification('')
    setMessage('Verifying TLS Host identity before sending the one-time secret…')
    try {
      const paired = await nativeConnection.pair({ payload, route, requestedProfile: profile, address })
      setPayload(''); setVerification(''); useSession.getState().replace('__native_device__')
      setMessage(t('Paired with {0}.', paired.serverName))
      await connectionManager.reconnect()
    } catch (error) { setMessage(error instanceof Error ? error.message : 'Pairing failed.') }
    finally { setBusy(false) }
  }
  return <form onSubmit={event => void pair(event)}>
    <h3><Shield size={18}/>{t(" Connect your computer")}</h3>
    <p>{t("On your Windows computer, open DEVDECK tray → Pair Android Device. Scan its short-lived QR, verify the matching value and approve on Windows.")}</p>
    <details><summary>{t("USB setup and troubleshooting")}</summary><p>{t("Use a data-capable USB cable. On Android, enable Developer options and USB debugging; approve only your own computer. In Windows Tray, set the official Platform Tools location, select your physical phone explicitly and register its tunnel. Wi-Fi-only pairing does not require USB debugging. Discovery supplies address hints, never trust.")}</p><p>{t("When replacing a Host, approve the new trusted Windows QR explicitly. Previous credentials are not sent to it. Only one Host is active; to return, pair that Host again.")}</p></details>
    <div className="actions"><button type="button" disabled={busy} onClick={() => void scan()}><Camera size={16}/>{t(" Scan Windows QR")}</button>
      <button type="button" disabled={busy} onClick={() => void discover()}><Search size={16}/>{t(" Discover hosts")}</button></div>
    {hosts.length > 0 && <ul>{hosts.map(host => <li key={host.serverId}><button type="button" disabled={busy} onClick={() => { setAddress(host.address); setRoute('wifi') }}>
      {host.name} · {host.address}{t(" · Unverified")}</button></li>)}</ul>}
    <label htmlFor="pair-route">{t("Pairing route")}</label><select id="pair-route" value={route} disabled={busy} onChange={e => setRoute(e.target.value as Route)}><option value="usb">{t("Approved USB tunnel")}</option><option value="wifi">{t("Private Wi-Fi LAN")}</option></select>
    <label htmlFor="pair-address">{t("Manual LAN IP or hostname (optional discovery hint)")}</label><input id="pair-address" value={address} maxLength={253} disabled={busy} autoCapitalize="none" onChange={e => setAddress(e.target.value)} placeholder={t("Use the QR address or select a discovered host")}/>
    <label htmlFor="pair-profile">{t("Requested permissions")}</label><select id="pair-profile" value={profile} disabled={busy} onChange={e => setProfile(e.target.value as PermissionProfile)}>
      <option value="MONITOR_ONLY">{t("Monitor only")}</option><option value="BASIC_CONTROL">{t("Basic controls")}</option><option value="FULL_CONTROL">{t("Full allowlisted controls")}</option></select>
    <details><summary>{t("Secure alternative: paste the full payload from the trusted Windows pairing window")}</summary>
      <textarea aria-label={t("Trusted Windows pairing payload")} value={payload} onChange={e => setPayload(e.target.value)} maxLength={8192} autoComplete="off" spellCheck={false}/>
    </details>
    <button className="primary" disabled={busy || !payload}>{busy ? t("Waiting for Windows approval…") : t("Verify Host and request pairing")}</button>
    {verification && <p role="status">{t("Compare on Windows: ")}<strong>{verification}</strong></p>}
    {message && <p role="status">{t(message)}</p>}
  </form>
}
