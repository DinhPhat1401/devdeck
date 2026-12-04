import { create } from 'zustand'
import vietnamese from '../../shared/localization/vi.json'

export type Language = 'en' | 'vi'
const storageKey = 'devdeck-language-v1'
export function readLanguage(storage: Pick<Storage, 'getItem'> | undefined): Language {
  try { return storage?.getItem(storageKey) === 'vi' ? 'vi' : 'en' } catch { return 'en' }
}
export const useLanguage = create<{ language: Language; change: (language: Language) => void }>(set => ({
  language: readLanguage(typeof localStorage === 'undefined' ? undefined : localStorage),
  change: language => {
    if (language !== 'en' && language !== 'vi') return
    try { localStorage.setItem(storageKey, language) } catch { /* session preference remains usable */ }
    set({ language })
  },
}))
const catalog: Readonly<Record<string, string>> = vietnamese
export function translate(language: Language, source: string, ...values: (string | number)[]): string {
  const trimmed = source.trim()
  if (!trimmed) return source
  const translated = language === 'vi' ? catalog[trimmed] ?? trimmed : trimmed
  const text = translated.replace(/\{(\d+)\}/g, (placeholder, index: string) => String(values[Number(index)] ?? placeholder))
  return source.slice(0, source.length - source.trimStart().length) + text + source.slice(source.trimEnd().length)
}
export const t = (source: string, ...values: (string | number)[]) => translate(useLanguage.getState().language, source, ...values)
export function useT() {
  useLanguage(state => state.language)
  return t
}
