import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useParams } from 'react-router'
import { formatShowWhen, rupees } from '@/lib/dates'
import { cancelBooking, fetchBooking, fetchShow } from './api'
import { TicketImage } from './TicketImage'

export function BookingDetailPage() {
  const { id = '' } = useParams()
  const queryClient = useQueryClient()
  const booking = useQuery({ queryKey: ['booking', id], queryFn: () => fetchBooking(id) })
  const show = useQuery({
    queryKey: ['show', booking.data?.showId],
    queryFn: () => fetchShow(booking.data?.showId ?? ''),
    enabled: Boolean(booking.data?.showId),
  })
  const [ask, setAsk] = useState(false)
  const [error, setError] = useState('')
  const [now] = useState(() => Date.now())
  const start = show.data?.startTime
  const beforeShow = start ? new Date(start).getTime() > now : false
  const canCancel = beforeShow && (booking.data?.status === 'CONFIRMED' || booking.data?.status === 'PENDING_PAYMENT')

  return (
    <article className="grid max-w-xl gap-4">
      <h1>{show.data?.event.title ?? 'Booking'}</h1>
      {show.data ? <p>{formatShowWhen(show.data.startTime)}</p> : null}
      <ul className="grid gap-1">
        {booking.data?.seats.map((seat) => (
          <li key={seat.seatId}>
            {seat.label} {rupees(seat.price)}
          </li>
        ))}
      </ul>
      <p>{booking.data ? rupees(booking.data.totalAmount) : ''}</p>
      <p className="w-fit border border-ink px-2 text-sm">{booking.data?.status}</p>
      {booking.data?.status === 'CONFIRMED' ? <TicketImage bookingId={id} /> : null}
      {canCancel && !ask ? (
        <button type="button" className="min-h-12 w-fit border border-ink px-4" onClick={() => setAsk(true)}>
          Cancel booking
        </button>
      ) : null}
      {ask ? (
        <div role="dialog" aria-labelledby="cancel-title" className="grid gap-3 border border-ink p-4">
          <h2 id="cancel-title">Cancel this booking?</h2>
          {booking.data?.status === 'CONFIRMED' ? <p>A refund is on its way.</p> : null}
          <div className="flex gap-3">
            <button
              type="button"
              className="min-h-12 border border-accent bg-accent px-4 text-accent-ink"
              onClick={() => {
                cancelBooking(id)
                  .then((next) => {
                    queryClient.setQueryData(['booking', id], next)
                    setAsk(false)
                  })
                  .catch(() => setError('The booking was not cancelled.'))
              }}
            >
              Cancel booking
            </button>
            <button type="button" className="min-h-12 border border-ink px-4" onClick={() => setAsk(false)}>
              Keep it
            </button>
          </div>
        </div>
      ) : null}
      {error ? <p className="text-danger">{error}</p> : null}
    </article>
  )
}
