import { useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { formatShowWhen, rupees, secondsLeft } from '@/lib/dates'
import {
  createBooking,
  fetchHold,
  fetchShow,
  idempotencyKey,
  orderIdFrom,
  releaseHold,
  rememberPayment,
} from './api'

export function Countdown({ expiresAt, onExpire }: { expiresAt: string; onExpire: () => void }) {
  const [seconds, setSeconds] = useState(() => secondsLeft(expiresAt))
  useEffect(() => {
    const timer = window.setInterval(() => {
      const left = secondsLeft(expiresAt)
      setSeconds(left)
      if (left === 0) onExpire()
    }, 1000)
    return () => window.clearInterval(timer)
  }, [expiresAt, onExpire])
  if (seconds === 0) return null
  const text = `${String(Math.floor(seconds / 60)).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`
  return (
    <p className={seconds < 60 ? 'font-display text-4xl text-danger' : 'font-display text-4xl'} aria-live="polite">
      {text}
    </p>
  )
}

export function CheckoutPage() {
  const { holdId = '' } = useParams()
  const navigate = useNavigate()
  const hold = useQuery({ queryKey: ['hold', holdId], queryFn: () => fetchHold(holdId) })
  const show = useQuery({
    queryKey: ['show', hold.data?.showId],
    queryFn: () => fetchShow(hold.data?.showId ?? ''),
    enabled: Boolean(hold.data?.showId),
  })
  const [paying, setPaying] = useState(false)
  const [error, setError] = useState('')
  const [ranOut, setRanOut] = useState(false)
  const expired = ranOut

  return (
    <article className="grid max-w-xl gap-6">
      <h1>Checkout</h1>
      {hold.data && show.data ? (
        <>
          <p>
            {show.data.event.title}
            <br />
            {formatShowWhen(show.data.startTime)}
          </p>
          <ul className="grid gap-2">
            {hold.data.seats.map((seat) => (
              <li key={seat.seatId} className="flex justify-between border-b border-rule py-2">
                <span>{seat.label}</span>
                <span>{rupees(seat.price)}</span>
              </li>
            ))}
          </ul>
          <p className="font-display text-3xl">{rupees(hold.data.totalAmount)}</p>
        </>
      ) : (
        <p>Loading the hold.</p>
      )}
      {hold.data && !expired ? <Countdown expiresAt={hold.data.expiresAt} onExpire={() => setRanOut(true)} /> : null}
      {hold.data && expired ? (
        <div className="grid gap-3">
          <p>Your hold expired</p>
          <Link to={`/shows/${hold.data.showId}`} className="inline-flex min-h-12 items-center border border-accent bg-accent px-5 font-display text-lg uppercase text-accent-ink">
            Back to the seats
          </Link>
        </div>
      ) : null}
      {error ? <p className="text-danger">{error}</p> : null}
      {hold.data && !expired ? (
        <div className="flex flex-wrap gap-3">
          <button
            type="button"
            className="min-h-12 border border-ink px-4"
            onClick={() => {
              releaseHold(holdId).finally(() => navigate(`/shows/${hold.data.showId}`))
            }}
          >
            Change seats
          </button>
          <button
            type="button"
            className="min-h-12 border border-accent bg-accent px-5 font-display text-lg uppercase text-accent-ink disabled:opacity-50"
            disabled={paying}
            onClick={() => {
              if (paying) return
              setPaying(true)
              const key = idempotencyKey(holdId)
              createBooking(holdId, key)
                .then((booking) => {
                  const orderId = orderIdFrom(booking.payment?.checkoutUrl ?? '')
                  rememberPayment(booking.bookingId, orderId, Number(booking.payment?.amount ?? hold.data.totalAmount))
                  navigate(`/pay/${booking.bookingId}`)
                })
                .catch(() => {
                  setError('Payment did not start. You can try again.')
                  setPaying(false)
                })
            }}
          >
            Pay
          </button>
        </div>
      ) : null}
    </article>
  )
}
