// @vitest-environment jsdom
import { afterEach, expect, test } from 'vitest'
import { readLanguage, translate, useLanguage } from './i18n'
import catalog from '../../shared/localization/vi.json'
import rawCatalog from '../../shared/localization/vi.json?raw'

afterEach(() => { useLanguage.getState().change('en'); localStorage.clear() })
test('persists only a supported nonsecret language preference and restores safely', () => {
  localStorage.setItem('devdeck-display-v1', '{"theme":"oled"}')
  useLanguage.getState().change('vi')
  expect(readLanguage(localStorage)).toBe('vi')
  expect(localStorage.getItem('devdeck-display-v1')).toBe('{"theme":"oled"}')
  expect(readLanguage({ getItem: () => 'unknown' })).toBe('en')
  expect(readLanguage({ getItem: () => { throw new Error('blocked') } })).toBe('en')
  useLanguage.getState().change('en')
  expect(readLanguage(localStorage)).toBe('en')
})
test('preserves technical terms, whitespace, placeholders and unknown hardware data', () => {
  expect(translate('vi', ' Settings ')).toBe(' Cài đặt ')
  expect(translate('vi', 'CPU')).toBe('CPU')
  expect(translate('vi', 'NVIDIA RTX 4050')).toBe('NVIDIA RTX 4050')
  expect(translate('vi', 'MONITOR_ONLY')).toBe('MONITOR_ONLY')
  expect(translate('vi', 'Run {0} on the PC?', 'Home {0}')).toBe('Chạy Home {0} trên PC?')
  expect(translate('en', 'Run {0} on the PC?', 'Settings')).toBe('Run Settings on the PC?')
  expect(translate('vi', '   ')).toBe('   ')
})
test('every translation preserves the exact set of template placeholders', () => {
  const keys = [...rawCatalog.matchAll(/^ {2}("(?:[^"\\]|\\.)*"):/gm)].map(match => JSON.parse(match[1]!))
  expect(new Set(keys).size).toBe(keys.length)
  for (const [key, value] of Object.entries(catalog)) {
    expect(value.trim(), key).not.toBe('')
    expect(value.match(/\{\d+\}/g)?.sort() ?? [], key).toEqual(key.match(/\{\d+\}/g)?.sort() ?? [])
  }
})
