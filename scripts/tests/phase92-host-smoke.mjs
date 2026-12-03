// Local, harmless protocol smoke. Provisioning and credentials enter through stdin and are never logged.
import http from 'node:http'
import https from 'node:https'
import { readFileSync } from 'node:fs'
import assert from 'node:assert/strict'
let input = ''
for await (const chunk of process.stdin) input += chunk
const settings = JSON.parse(input)
const config = JSON.parse(readFileSync(settings.dataRoot + '/production.json', 'utf8'))
const ca = readFileSync(settings.dataRoot + '/server-public.pem')
const normal = `http://127.0.0.1:${config.httpPort}`
const secure = `https://127.0.0.1:${config.usbPort}`
const results = []
async function request(base, path, token, body, method = body ? 'POST' : 'GET') {
  const payload = body === undefined ? undefined : JSON.stringify(body)
  return await new Promise((resolve, reject) => {
    const headers = { ...(token && { Authorization: 'Bearer ' + token }), ...(payload && { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(payload) }) }
    const call = (base.startsWith('https:') ? https : http).request(base + '/api/v1/' + path,
      { method, headers, ca, rejectUnauthorized: true, agent: false, timeout: 5000 }, response => {
        let raw = ''; response.setEncoding('utf8'); response.on('data', chunk => { raw += chunk });
        response.on('end', () => { try { resolve({ status: response.statusCode, data: raw ? JSON.parse(raw).data : null }) } catch (error) { reject(error) } })
      })
    call.on('error', reject); call.on('timeout', () => call.destroy(new Error('timeout')))
    if (payload) call.write(payload); call.end()
  })
}
let device
let stream
try {
  assert.equal((await request(normal, 'health')).status, 200); results.push('loopback health')
  assert.equal((await request(secure, 'connection/status')).status, 401); results.push('anonymous TLS API denied')
  const browser = (await request(normal, 'local/browser-session', settings.ownerToken, {})).data
  assert.equal((await request(normal, 'connection/status', browser.token)).status, 200)
  assert.equal((await request(secure, 'connection/status', browser.token)).status, 403)
  assert.equal((await request(normal, 'local/devices', browser.token)).status, 403); results.push('short-lived browser grant stays local and cannot administer')
  const qr = (await request(normal, 'local/pairing/open', settings.ownerToken, {})).data
  const begin = await request(secure, 'pairing/exchange', null, { sessionId: qr.sessionId, pairingCode: qr.pairingCode, deviceName: 'Isolated host smoke', requestedProfile: 'FULL_CONTROL' })
  assert.equal(begin.status, 200); assert.equal(begin.data.token, undefined)
  const claim = { requestId: begin.data.requestId, ticket: begin.data.ticket }
  assert.equal((await request(secure, 'pairing/claim', null, claim)).data.state, 'PENDING'); results.push('no grant before owner approval')
  assert.equal((await request(normal, `local/pairing/${claim.requestId}/decision`, settings.ownerToken, { approve: true, profile: 'MONITOR_ONLY' })).status, 200)
  device = (await request(secure, 'pairing/claim', null, claim)).data
  assert.equal(device.profile, 'MONITOR_ONLY')
  assert.equal((await request(normal, 'connection/status', device.token)).status, 403); results.push('production controller token requires TLS')
  const status = await request(secure, 'connection/status', device.token)
  assert.equal(status.status, 200); assert.equal(status.data.usbClientAttribution, 'UNAVAILABLE_GLOBAL_TUNNEL_ONLY')
  const terminal = new Promise((resolve, reject) => {
    let telemetrySeen = false
    const timeout = setTimeout(() => { stream?.destroy(); reject(new Error('SSE timeout')) }, 10000)
    stream = https.get(secure + '/api/v1/system/events', { ca, rejectUnauthorized: true, agent: false, headers: { Authorization: 'Bearer ' + device.token } }, response => {
      assert.equal(response.statusCode, 200); let raw = ''
      response.on('data', chunk => {
        raw += chunk.toString()
        if (!telemetrySeen && raw.includes('\n\n')) {
          const match = raw.match(/data:(.*)/); if (!match) return
          const metrics = JSON.parse(match[1]); assert.ok(metrics.sampledAt); assert.ok('cpuPercent' in metrics); assert.equal(metrics.metrics, undefined)
          telemetrySeen = true
          void request(normal, `local/devices/${device.deviceId}/revoke`, settings.ownerToken, {}).then(reply => assert.equal(reply.status, 200)).catch(reject)
        }
      })
      response.on('end', () => { clearTimeout(timeout); telemetrySeen ? resolve() : reject(new Error('no telemetry')) })
      response.on('error', reject)
    })
    stream.on('error', error => { clearTimeout(timeout); reject(error) })
  })
  await terminal; results.push('real flat SSE delivered and terminated after revocation')
  assert.equal((await request(secure, 'connection/status', device.token)).status, 401)
  assert.equal((await request(secure, 'pairing/refresh', null, { deviceId: device.deviceId, refreshToken: device.refreshToken })).status, 401)
  results.push('access and refresh rejected after revocation')
  console.log(JSON.stringify({ status: 'PASS', checks: results }))
} finally {
  stream?.destroy()
  if (device?.deviceId) await request(normal, `local/devices/${device.deviceId}/revoke`, settings.ownerToken, {}).catch(() => {})
  await request(normal, 'local/pairing/cancel', settings.ownerToken, {}).catch(() => {})
}
