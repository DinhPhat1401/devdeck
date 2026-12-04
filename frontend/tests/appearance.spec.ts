import { expect, test } from '@playwright/test'

test('keyboard access, mobile shortcuts and theme layouts stay usable', async ({ page }, testInfo) => {
  // This fixture has no device credentials or fabricated hardware values.
  await page.route('**/api/v1/**', route => route.fulfill({ status: 401, json: { success: false, message: 'Device access required' } }))
  await page.goto('/')
  // React's initial commit may follow the document load event on a cold preview.
  await expect(page.getByRole('heading', { name: 'Home Dashboard', exact: true })).toBeVisible()
  await page.keyboard.press('Tab')
  await expect(page.getByRole('link', { name: 'Skip to content' })).toBeFocused()
  await page.keyboard.press('Enter')
  await expect(page.locator('#main-content')).toBeFocused()
  await page.getByRole('heading', { name: 'Home Dashboard', exact: true }).click()
  await page.screenshot({ path: testInfo.outputPath('overview.png'), fullPage: true })
  const dock = page.getByRole('navigation', { name: 'Quick navigation' })
  if ((page.viewportSize()?.width ?? 0) <= 540) {
    await expect(dock).toBeVisible()
    for (const link of await dock.getByRole('link').all()) {
      const box = await link.boundingBox()
      expect(box?.height).toBeGreaterThanOrEqual(44)
      expect(box?.width).toBeGreaterThanOrEqual(44)
    }
    await dock.getByRole('link', { name: 'Connect', exact: true }).click()
    await expect(page.getByRole('heading', { name: 'Connection Settings', exact: true })).toBeVisible()
  } else await expect(dock).toBeHidden()

  await page.goto('/settings')
  for (const theme of ['light', 'oled', 'dark']) {
    await page.getByLabel('Theme', { exact: true }).selectOption(theme)
    await expect(page.locator('html')).toHaveAttribute('data-theme', theme)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
  }
  for (const viewport of [{ width: 320, height: 568 }, { width: 1440, height: 900 }]) {
    await page.setViewportSize(viewport)
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    await expect(page.getByRole('heading', { name: 'Settings', exact: true })).toBeVisible()
  }
  await page.goto('/')
  await expect(page.getByRole('heading', { name: 'Home Dashboard', exact: true })).toBeVisible()
  await page.screenshot({ path: testInfo.outputPath('desktop.png'), fullPage: true })
})
