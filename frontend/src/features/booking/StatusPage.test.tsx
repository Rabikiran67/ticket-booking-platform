import { http, HttpResponse } from 'msw'
import { expect, test } from 'vitest'
import { screen, waitFor } from '@testing-library/react'
import { setToken } from '@/lib/session'
import { renderRoute } from '@/test/render'
import { server } from '@/test/server'

test('polling stops once the booking is confirmed', async () => {
  const payload = btoa(JSON.stringify({ exp: Math.floor(Date.now() / 1000) + 600, roles: ['USER'] }))
  setToken(`aaa.${payload}.bbb`)
  let reads = 0
  server.use(
    http.get('*/api/v1/bookings/booking-1/ticket.png', () => new HttpResponse(new Uint8Array([1, 2, 3]))),
    http.get('*/api/v1/bookings/booking-1', () => {
      reads += 1
      const status = reads < 2 ? 'PENDING_PAYMENT' : 'CONFIRMED'
      return HttpResponse.json({
        id: 'booking-1',
        showId: 'show-1',
        status,
        totalAmount: 200,
        seats: [],
        createdAt: '2026-12-10T18:00:00Z',
      })
    }),
  )
  renderRoute('/bookings/booking-1/status')
  expect(await screen.findByText('Payment received. This is your ticket.', {}, { timeout: 4000 })).toBeInTheDocument()
  const settled = reads
  await new Promise((resolve) => setTimeout(resolve, 1500))
  await waitFor(() => expect(reads).toBe(settled))
})
