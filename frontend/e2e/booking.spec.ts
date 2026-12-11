import { expect, test, type Page } from '@playwright/test'

async function registerAndLogin(page: Page, name: string) {
  const email = `${name}-${Date.now()}@example.com`
  await page.goto('/register')
  await page.getByLabel('Full name').fill(name)
  await page.getByLabel('Email').fill(email)
  await page.getByLabel('Password').fill('correct-horse')
  await page.getByRole('button', { name: 'Register' }).click()
  await expect(page.getByRole('heading', { name: 'Log in' })).toBeVisible()
  await page.getByLabel('Email').fill(email)
  await page.getByLabel('Password').fill('correct-horse')
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.getByRole('link', { name: 'Bookings' })).toBeVisible()
}

async function openShow(page: Page) {
  await page.goto('/')
  await page.getByRole('link', { name: /The Last Screening/ }).first().click()
  const days = page.getByRole('button', { name: /Dec/ })
  await expect(days.first()).toBeVisible()
  const count = await days.count()
  for (let i = 0; i < count; i += 1) {
    await days.nth(i).click()
    const show = page.getByRole('link', { name: /am|pm/i }).first()
    try {
      await show.waitFor({ state: 'visible', timeout: 2500 })
      await show.click()
      await expect(page).toHaveURL(/\/shows\//)
      return
    } catch {
      continue
    }
  }
  throw new Error('No show was listed')
}

test('a customer holds two seats, pays, and sees the ticket', async ({ page }) => {
  await registerAndLogin(page, 'Ada')
  await openShow(page)
  const openSeats = page.locator('button[data-seat]:not([disabled])')
  await expect(openSeats.first()).toBeVisible()
  const ids = await openSeats.evaluateAll((nodes) =>
    nodes.slice(0, 2).map((node) => node.getAttribute('data-seat') ?? ''),
  )
  for (const id of ids) {
    await page.locator(`button[data-seat="${id}"]`).click()
  }
  await expect(page.getByRole('button', { name: 'Hold seats' })).toBeEnabled()
  await page.getByRole('button', { name: 'Hold seats' }).click()
  await page.getByRole('button', { name: 'Pay' }).click()
  await page.getByRole('button', { name: 'Pay successfully' }).click()
  await expect(page.getByRole('img', { name: 'QR ticket' })).toBeVisible({ timeout: 20_000 })
})

test('a hold shows up on another open seat map', async ({ browser }) => {
  const ada = await browser.newContext()
  const bob = await browser.newContext()
  const pageA = await ada.newPage()
  const pageB = await bob.newPage()
  await registerAndLogin(pageA, 'Ada')
  await registerAndLogin(pageB, 'Bob')
  await openShow(pageA)
  await pageB.goto(pageA.url())
  const seat = pageA.getByRole('button', { name: /available/ }).first()
  const label = (await seat.getAttribute('aria-label')) ?? ''
  const row = label.match(/Row (\w+), seat (\d+)/)
  await seat.click()
  await pageA.getByRole('button', { name: 'Hold seats' }).click()
  await expect(pageA).toHaveURL(/\/checkout\//)
  const watched = pageB.getByRole('button', { name: new RegExp(`Row ${row?.[1]}, seat ${row?.[2]},`) })
  await expect(watched).toBeDisabled({ timeout: 10_000 })
  await ada.close()
  await bob.close()
})
