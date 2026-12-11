import { useQueries, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { formatShowWhen } from '@/lib/dates'
import { fetchMyBookings, fetchShow } from './api'

export function BookingsPage() {
  const bookings = useQuery({ queryKey: ['bookings'], queryFn: fetchMyBookings })
  const [tab, setTab] = useState<'upcoming' | 'past'>('upcoming')
  const [now] = useState(() => Date.now())
  const ids = Array.from(new Set((bookings.data?.content ?? []).map((booking) => booking.showId)))
  const shows = useQueries({
    queries: ids.map((showId) => ({
      queryKey: ['show', showId],
      queryFn: () => fetchShow(showId),
    })),
  })
  const byShow = new Map(shows.map((query) => [query.data?.id, query.data]))
  const rows = (bookings.data?.content ?? []).filter((booking) => {
    const start = byShow.get(booking.showId)?.startTime
    const upcoming =
      (booking.status === 'CONFIRMED' || booking.status === 'PENDING_PAYMENT') &&
      (!start || new Date(start).getTime() > now)
    return tab === 'upcoming' ? upcoming : !upcoming
  })

  return (
    <article className="grid gap-6">
      <h1>My bookings</h1>
      <div className="flex gap-2">
        <button type="button" aria-pressed={tab === 'upcoming'} className="min-h-11 border border-ink px-3" onClick={() => setTab('upcoming')}>
          Upcoming
        </button>
        <button type="button" aria-pressed={tab === 'past'} className="min-h-11 border border-ink px-3" onClick={() => setTab('past')}>
          Past
        </button>
      </div>
      {rows.length === 0 ? <p>Nothing in this list.</p> : null}
      <ul className="grid gap-4">
        {rows.map((booking) => {
          const show = byShow.get(booking.showId)
          return (
            <li key={booking.id} className="border border-rule p-4">
              <Link to={`/bookings/${booking.id}`} className="grid gap-1">
                <span className="font-display text-2xl uppercase">{show?.event.title ?? 'Show'}</span>
                <span>{show ? formatShowWhen(show.startTime) : ''}</span>
                <span>{booking.seats.map((seat) => seat.label).join(', ')}</span>
                <span className="w-fit border border-ink px-2 text-sm">{booking.status}</span>
              </Link>
            </li>
          )
        })}
      </ul>
    </article>
  )
}
