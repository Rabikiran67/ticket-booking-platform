import { http, HttpResponse } from 'msw'
import { expect, test } from 'vitest'
import userEvent from '@testing-library/user-event'
import { screen } from '@testing-library/react'
import { setToken } from '@/lib/session'
import { renderRoute } from '@/test/render'
import { server } from '@/test/server'

function signIn() {
  const payload = btoa(JSON.stringify({ exp: Math.floor(Date.now() / 1000) + 600, roles: ['USER'] }))
  setToken(`aaa.${payload}.bbb`)
}

const hold = {
  holdId: 'hold-1',
  showId: 'show-1',
  seats: [{ seatId: 'seat-2', label: 'A-2', seatType: 'REGULAR', price: 200 }],
  totalAmount: 200,
  expiresAt: new Date(Date.now() + 1500).toISOString(),
}

test('the countdown reaches zero', async () => {
  signIn()
  server.use(
    http.get('*/api/v1/holds/hold-1', () => HttpResponse.json(hold)),
    http.get('*/api/v1/shows/show-1', () =>
      HttpResponse.json({
        id: 'show-1',
        startTime: '2026-12-11T18:00:00Z',
        event: { title: 'The Last Screening' },
        venueName: 'PVR',
        screenName: 'Screen 1',
      }),
    ),
  )
  renderRoute('/checkout/hold-1')
  expect(await screen.findByText(/00:0/)).toBeInTheDocument()
  expect(await screen.findByText('Your hold expired', {}, { timeout: 4000 })).toBeInTheDocument()
})

test('the idempotency key is reused when pay is retried', async () => {
  signIn()
  const keys: string[] = []
  let calls = 0
  server.use(
    http.get('*/api/v1/holds/hold-1', () =>
      HttpResponse.json({ ...hold, expiresAt: new Date(Date.now() + 60_000).toISOString() }),
    ),
    http.get('*/api/v1/shows/show-1', () =>
      HttpResponse.json({
        id: 'show-1',
        startTime: '2026-12-11T18:00:00Z',
        event: { title: 'The Last Screening' },
        venueName: 'PVR',
        screenName: 'Screen 1',
      }),
    ),
    http.post('*/api/v1/bookings', ({ request }) => {
      keys.push(request.headers.get('Idempotency-Key') ?? '')
      calls += 1
      if (calls === 1) return HttpResponse.json({ detail: 'down' }, { status: 503 })
      return HttpResponse.json({
        bookingId: 'booking-1',
        status: 'PENDING_PAYMENT',
        expiresAt: hold.expiresAt,
        payment: { paymentId: 'pay-1', checkoutUrl: 'http://localhost:8084/mock-gateway/orders/order-1/pay', amount: 200 },
      })
    }),
  )
  const user = userEvent.setup()
  const { router } = renderRoute('/checkout/hold-1')
  await user.click(await screen.findByRole('button', { name: 'Pay' }))
  expect(await screen.findByText('Payment did not start. You can try again.')).toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'Pay' }))
  expect(router.state.location.pathname).toBe('/pay/booking-1')
  expect(keys).toHaveLength(2)
  expect(keys[0]).toBe(keys[1])
  expect(keys[0]).not.toBe('')
})
