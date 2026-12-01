import { useState, type FormEvent } from 'react'
import { KeyRound } from 'lucide-react'
import { api } from '../api'
import { Heading } from '../components/Panels'
import { useSession } from './session'

export function Settings() {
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
  return <section className="panel settings"><Heading title="Device access"><KeyRound size={18}/></Heading>
    <p>Use the device token configured on your backend. Access lasts until you reload or disconnect.</p>
    {token && <div className="detail"><strong>Device authenticated</strong><button onClick={() => replace('')}>Disconnect</button></div>}
    <form onSubmit={connect}><label htmlFor="device">Device token</label><input type="password" id="device" autoComplete="off"
      autoCapitalize="none" spellCheck={false} required minLength={32} value={input} onChange={e => setInput(e.target.value)}/>
      <button className="primary" disabled={busy || input.trim().length < 32}>{busy ? 'Connecting…' : 'Connect device'}</button></form>
    {error && <p className="message warning" role="alert">{error}</p>}
  </section>
}
