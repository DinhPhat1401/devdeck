import { test, expect } from '@playwright/test'

test('recovers when the backend becomes available', async ({ page }) => {
  let online = false
  await page.route('**/api/v1/health', route => route.fulfill({
    status: online ? 200 : 503, json: { success: online, data: { status: online ? 'UP' : 'DOWN' } },
  }))
  await page.goto('/')
  await expect(page.getByRole('status')).toHaveText('Offline')
  online = true
  await page.getByRole('button', { name: 'Check again' }).click()
  await expect(page.getByRole('status')).toHaveText('Connected')
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
})
