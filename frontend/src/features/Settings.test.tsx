// @vitest-environment jsdom
import { cleanup, render } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import { MemoryRouter } from 'react-router-dom'
import { Capacitor } from '@capacitor/core'
import { Settings } from './Settings'

afterEach(() => { cleanup(); vi.restoreAllMocks() })
test('Android offers Host connection management instead of a browser credential field', () => {
  vi.spyOn(Capacitor, 'isNativePlatform').mockReturnValue(true)
  const view = render(<MemoryRouter><Settings/></MemoryRouter>)
  expect(view.queryByLabelText('Device token')).toBeNull()
  expect(view.getByRole('link', { name: 'Manage connection' }).getAttribute('href')).toBe('/connection')
  expect(view.getByText(/Android Keystore/)).toBeTruthy()
})
test('browser explains explicit Windows owner access and keeps its input private', () => {
  vi.spyOn(Capacitor, 'isNativePlatform').mockReturnValue(false)
  const view = render(<MemoryRouter><Settings/></MemoryRouter>)
  expect(view.getByText(/temporary local browser access/)).toBeTruthy()
  expect(view.getByLabelText('Device token').getAttribute('type')).toBe('password')
  expect(view.getByLabelText('Device token').getAttribute('autocomplete')).toBe('off')
})
