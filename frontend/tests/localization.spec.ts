import { expect, test } from '@playwright/test'
import { defaultLayout } from '../src/features/dashboard/model'

test('Vietnamese switches live, preserves drafts and user names, and survives reload', async ({ page }, testInfo) => {
  const writes: string[] = []
  await page.route('**/api/v1/**', route => {
    if (route.request().method() !== 'GET') writes.push(route.request().method())
    return route.fulfill({ status: 401, json: { success: false, message: 'Device access required.' } })
  })
  await page.goto('/settings')
  await page.getByLabel('Device token', { exact: true }).fill('unsent-private-draft')
  await page.getByLabel('Language / Ngôn ngữ', { exact: true }).selectOption('vi')
  await expect(page.getByRole('heading', { name: 'Cài đặt', exact: true })).toBeVisible()
  await expect(page.getByLabel('Token thiết bị', { exact: true })).toHaveValue('unsent-private-draft')
  await expect(page.locator('html')).toHaveAttribute('lang', 'vi')
  await page.reload()
  await expect(page.getByRole('heading', { name: 'Cài đặt', exact: true })).toBeVisible()
  await expect(page.getByLabel('Language / Ngôn ngữ', { exact: true })).toHaveValue('vi')
  await expect(page.getByLabel('Token thiết bị', { exact: true })).toHaveValue('')

  const layout = defaultLayout()
  layout.workspaces[0]!.name = 'My Workspace CPU'
  layout.workspaces[0]!.pages[0]!.name = 'Settings'
  layout.workspaces[0]!.pages[0]!.widgets[0]!.title = 'Home'
  await page.evaluate(value => localStorage.setItem('devdeck-layout-v2:browser', JSON.stringify(value)), layout)
  const routes = ['/', '/dashboard', '/apps', '/monitor', '/control', '/workspace', '/media', '/settings', '/macros', '/diagnostics', '/connection']
  for (const route of routes) {
    await page.goto(route)
    await expect(page.locator('h1')).toBeVisible()
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), route).toBe(true)
    if (route === '/dashboard') {
      await expect(page.getByRole('heading', { name: 'Home', exact: true })).toBeVisible()
      await expect(page.getByRole('option', { name: 'My Workspace CPU', exact: true })).toBeAttached()
    }
  }
  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Dashboard chính', exact: true })).toBeVisible()
  await expect(page.getByText('Mức sử dụng CPU', { exact: true })).toBeVisible()
  await page.screenshot({ path: testInfo.outputPath('vietnamese.png'), fullPage: true })
  await page.goto('/settings')
  await page.getByLabel('Language / Ngôn ngữ', { exact: true }).selectOption('en')
  await expect(page.getByRole('heading', { name: 'Settings', exact: true })).toBeVisible()
  expect(writes).toEqual([])
})
