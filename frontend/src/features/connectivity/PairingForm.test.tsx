// @vitest-environment jsdom
import { cleanup, fireEvent, render, waitFor } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import { PairingForm } from './PairingForm'
import { nativeConnection } from './transport'

vi.mock('./transport', () => ({ nativeConnection: { scanQr: vi.fn(), discover: vi.fn(), pair: vi.fn(),
  addListener: vi.fn().mockResolvedValue({ remove: vi.fn() }) }, connectionManager: { reconnect: vi.fn() } }))
afterEach(() => { cleanup(); vi.clearAllMocks() })
test('discovery remains untrusted and cannot enable pairing without a Windows QR', async () => {
  vi.mocked(nativeConnection.discover).mockResolvedValue({ hosts: [{ serverId: 'unverified', name: 'Nearby PC', address: '192.168.1.5', hostname: 'unverified.local', port: 8443, trusted: false }] })
  const view = render(<PairingForm/>)
  const pair = view.getByRole('button', { name: 'Verify Host and request pairing' }) as HTMLButtonElement
  expect(pair.disabled).toBe(true)
  fireEvent.click(view.getByRole('button', { name: 'Discover hosts' }))
  await waitFor(() => expect(view.getByRole('button', { name: /Nearby PC.*Unverified/ })).toBeTruthy())
  fireEvent.click(view.getByRole('button', { name: /Nearby PC.*Unverified/ }))
  expect(pair.disabled).toBe(true)
  expect(nativeConnection.pair).not.toHaveBeenCalled()
})
test('requests minimum permissions by default and preserves explicit owner approval flow', async () => {
  vi.mocked(nativeConnection.scanQr).mockResolvedValue({ payload: 'trusted-qr-fixture' })
  vi.mocked(nativeConnection.pair).mockRejectedValue(new Error('Windows rejected this request'))
  const view = render(<PairingForm/>)
  fireEvent.click(view.getByRole('button', { name: 'Scan Windows QR' }))
  await waitFor(() => expect((view.getByRole('button', { name: 'Verify Host and request pairing' }) as HTMLButtonElement).disabled).toBe(false))
  fireEvent.click(view.getByRole('button', { name: 'Verify Host and request pairing' }))
  await waitFor(() => expect(nativeConnection.pair).toHaveBeenCalledWith({ payload: 'trusted-qr-fixture', route: 'usb', requestedProfile: 'MONITOR_ONLY', address: '' }))
  await waitFor(() => expect(view.getByText('Windows rejected this request')).toBeTruthy())
})
