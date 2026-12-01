import { afterEach, expect, it, vi } from 'vitest'
import { backendOnline } from './health'

afterEach(() => vi.unstubAllGlobals())

it.each([
  [200, { success: true, data: { status: 'UP' } }, true],
  [200, { success: false }, false],
  [503, {}, false],
])('checks HTTP and application health (%s, %j)', async (status, body, expected) => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(Response.json(body, { status })))
  expect(await backendOnline(new AbortController().signal)).toBe(expected)
})
