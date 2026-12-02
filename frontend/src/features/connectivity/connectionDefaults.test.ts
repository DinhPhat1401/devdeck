import { expect, test } from 'vitest'
import { connectionDefaults } from './connectionDefaults'
test('production pairing defaults target loopback USB TLS, independently of HTTP browser port', () => {
  expect(connectionDefaults(false)).toEqual({ pairingBaseUrl: 'https://127.0.0.1:8444', usbBaseUrl: 'https://127.0.0.1:8444' })
})
test('HTTP loopback default is only used for explicit frontend development mode', () => {
  expect(connectionDefaults(true).usbBaseUrl).toBe('http://127.0.0.1:10000')
})
