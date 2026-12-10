import { http, HttpResponse } from 'msw'
import { beforeEach, expect, test } from 'vitest'
import userEvent from '@testing-library/user-event'
import { screen } from '@testing-library/react'
import { pushSeatUpdate } from '@/lib/realtime'
import { renderRoute } from '@/test/render'
import { server } from '@/test/server'

const showId = 'show-1'
const seats = Array.from({ length: 12 }, (_, index) => ({
  id: `seat-${index + 1}`,
  seatNumber: index + 1,
  seatType: index === 0 ? 'PREMIUM' : 'REGULAR',
  price: index === 0 ? 350 : 200,
}))

beforeEach(() => {
  sessionStorage.clear()
  server.use(
    http.get('*/api/v1/shows/:id/seats', () =>
      HttpResponse.json({ showId, screenName: 'Screen 1', rows: [{ rowLabel: 'A', seats }] }),
    ),
    http.get('*/api/v1/shows/:id/availability', () =>
      HttpResponse.json({
        showId,
        seats: seats.map((seat) => ({
          seatId: seat.id,
          label: `A-${seat.seatNumber}`,
          seatType: seat.seatType,
          price: seat.price,
          status: seat.id === 'seat-1' ? 'BOOKED' : 'AVAILABLE',
        })),
      }),
    ),
    http.get('*/api/v1/shows/:id', () =>
      HttpResponse.json({
        id: showId,
        startTime: '2026-12-11T18:00:00Z',
        endTime: '2026-12-11T21:00:00Z',
        event: { id: 'event-1', title: 'The Last Screening' },
        venueName: 'PVR Forum Mall',
        screenName: 'Screen 1',
        prices: [],
      }),
    ),
  )
})

test('seat selection stops at 10, skips booked seats, and moves with the keyboard', async () => {
  const user = userEvent.setup()
  renderRoute(`/shows/${showId}`)
  const booked = await screen.findByRole('button', { name: /Row A, seat 1, PREMIUM/ })
  expect(booked).toBeDisabled()
  for (let number = 2; number <= 12; number += 1) {
    await user.click(screen.getByRole('button', { name: new RegExp(`seat ${number},`) }))
  }
  expect(screen.getAllByRole('button', { pressed: true })).toHaveLength(10)
  const seat2 = screen.getByRole('button', { name: /seat 2,/ })
  seat2.focus()
  seat2.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }))
  expect(screen.getByRole('button', { name: /seat 3,/ })).toHaveFocus()
})

test('a live hold unselects the seat', async () => {
  const user = userEvent.setup()
  renderRoute(`/shows/${showId}`)
  const seat = await screen.findByRole('button', { name: /seat 2,/ })
  await user.click(seat)
  pushSeatUpdate({
    showId,
    occurredAt: '2026-12-10T18:00:00Z',
    changes: [{ seatId: 'seat-2', status: 'HELD' }],
  })
  expect(await screen.findByRole('status')).toHaveTextContent('Seat A2 was just taken')
  expect(screen.getByRole('button', { name: /seat 2,/ })).not.toHaveAttribute('aria-pressed', 'true')
})

test('holding seats while logged out keeps the selection', async () => {
  const user = userEvent.setup()
  const { router } = renderRoute(`/shows/${showId}`)
  await user.click(await screen.findByRole('button', { name: /seat 3,/ }))
  await user.click(screen.getByRole('button', { name: 'Hold seats' }))
  expect(router.state.location.pathname).toBe('/login')
  expect(sessionStorage.getItem(`tb.seats.${showId}`)).toContain('seat-3')
})
