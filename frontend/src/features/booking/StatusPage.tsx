import { useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import { fetchBooking } from './api'
import { TicketImage } from './TicketImage'

export function StatusPage() {
  const { id = '' } = useParams()
  const [gaveUp, setGaveUp] = useState(false)
  useEffect(() => {
    const timer = window.setTimeout(() => setGaveUp(true), 30_000)
    return () => window.clearTimeout(timer)
  }, [])
  const booking = useQuery({
    queryKey: ['booking', id],
    queryFn: () => fetchBooking(id),
    refetchInterval: (query) => {
      if (query.state.data?.status && query.state.data.status !== 'PENDING_PAYMENT') return false
      if (gaveUp) return false
      return 1000
    },
  })
  const status = booking.data?.status
  const waiting = !status || status === 'PENDING_PAYMENT'

  return (
    <article className="grid max-w-xl gap-4">
      <h1>Booking</h1>
      {status === 'CONFIRMED' ? (
        <>
          <p>Payment received. This is your ticket.</p>
          <TicketImage bookingId={id} />
          <Link to={`/bookings/${id}`} className="underline">
            Booking details
          </Link>
        </>
      ) : null}
      {status === 'CANCELLED' ? (
        <>
          <p>Payment failed</p>
          <Link to="/bookings" className="underline">
            Try again
          </Link>
        </>
      ) : null}
      {status === 'EXPIRED' ? <p>Time ran out</p> : null}
      {waiting && !gaveUp ? <p>Waiting for the payment.</p> : null}
      {gaveUp ? <p>Still waiting. Open My bookings in a moment and refresh this page.</p> : null}
    </article>
  )
}
