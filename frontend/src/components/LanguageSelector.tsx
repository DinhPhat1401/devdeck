import { useLanguage } from '../i18n'

export function LanguageSelector({ id = 'ui-language' }: { id?: string }) {
  const language = useLanguage(s => s.language)
  const change = useLanguage(s => s.change)
  return <label htmlFor={id}>Language / Ngôn ngữ <select id={id} aria-label="Language / Ngôn ngữ" value={language}
    onChange={e => change(e.target.value === 'vi' ? 'vi' : 'en')}>
    <option value="en">English</option><option value="vi">Tiếng Việt</option>
  </select></label>
}
