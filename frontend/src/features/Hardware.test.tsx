// @vitest-environment jsdom
import React from 'react'
import { act, cleanup, fireEvent, render } from '@testing-library/react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { Slider } from './Hardware'
import { useLanguage } from '../i18n'

beforeEach(() => vi.useFakeTimers())
afterEach(() => { cleanup(); useLanguage.getState().change('en'); vi.useRealTimers() })

test('a language change preserves one pending slider command without replay', () => {
  const send = vi.fn()
  const view = render(<Slider label="Volume" value={30} min={0} busy={false} scope="usb:1" send={send}/>)
  fireEvent.change(view.getByRole('slider'), { target: { value: '40' } })
  act(() => useLanguage.getState().change('vi'))
  act(() => vi.advanceTimersByTime(350))
  expect(send).toHaveBeenCalledExactlyOnceWith(40)
})

test('coalesces changes and waits 350ms before dispatching the last requested value', () => {
  const send = vi.fn()
  const view = render(React.createElement(Slider, { label: 'Volume', value: 30, min: 0, busy: false, scope: 'usb:1', send }))
  fireEvent.change(view.getByRole('slider'), { target: { value: '40' } })
  act(() => vi.advanceTimersByTime(200))
  fireEvent.change(view.getByRole('slider'), { target: { value: '60' } })
  act(() => vi.advanceTimersByTime(349))
  expect(send).not.toHaveBeenCalled()
  act(() => vi.advanceTimersByTime(1))
  expect(send).toHaveBeenCalledExactlyOnceWith(60)
})

test.each(['switch', 'disabled', 'unmount'])('discards queued values on %s; reconnect does not replay them', reason => {
  const send = vi.fn()
  const view = render(<Slider label="Volume" value={30} min={0} busy={false} scope="usb:1" send={send}/>)
  fireEvent.change(view.getByRole('slider'), { target: { value: '90' } })
  act(() => vi.advanceTimersByTime(100))
  if (reason === 'unmount') view.unmount()
  else {
    view.rerender(<Slider label="Volume" value={30} min={0} busy={reason === 'disabled'} scope="wifi:2" send={send}/>)
    view.rerender(<Slider label="Volume" value={30} min={0} busy={false} scope="wifi:2" send={send}/>)
    expect((view.getByRole('slider') as HTMLInputElement).value).toBe('30')
  }
  act(() => vi.advanceTimersByTime(1000))
  expect(send).not.toHaveBeenCalled()
})
