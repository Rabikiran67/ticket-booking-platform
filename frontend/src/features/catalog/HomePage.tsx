import { useQueries } from '@tanstack/react-query'
import { Link } from 'react-router'
import { categories, searchEvents, type EventSummary } from '@/api/catalog'
import { AskSearch } from '@/features/catalog/AskSearch'
import { useCity } from '@/components/common/shell'
import { EventCard } from '@/components/common/event-card'
import { Skeleton } from '@/components/common/skeleton'
import { addDays, kolkataDate } from '@/lib/dates'

export function HomePage() {
  const { city } = useCity()
  const start = kolkataDate()
  const days = Array.from({ length: 7 }, (_, index) => addDays(start, index))
  const week = useQueries({
    queries: days.map((date) => ({
      queryKey: ['events', 'week', city, date],
      queryFn: () => searchEvents({ city, date, size: 12 }),
      enabled: Boolean(city),
    })),
  })

  const seen = new Set<string>()
  const events: EventSummary[] = []
  for (const query of week) {
    for (const event of query.data?.content ?? []) {
      if (seen.has(event.id)) continue
      seen.add(event.id)
      events.push(event)
    }
  }
  const loading = Boolean(city) && week.some((query) => query.isLoading)

  return (
    <div className="grid gap-12">
      <section className="grid gap-6 pt-4 md:grid-cols-12 md:items-end">
        <div className="grid gap-4 md:col-span-8">
          <h1>{city ? `On in ${city}` : 'On this week'}</h1>
          <p className="max-w-xl">Films, concerts and the rest, with a seat you can hold.</p>
        </div>
        <Link to={city ? `/events?city=${encodeURIComponent(city)}` : '/events'} className="md:col-span-4 md:justify-self-end">
          <span className="inline-flex min-h-12 items-center border border-accent bg-accent px-5 font-display text-lg uppercase text-accent-ink">
            Browse the week
          </span>
        </Link>
      </section>

      <AskSearch />

      <div className="flex flex-wrap gap-2">
        {categories.map((item) => (
          <Link
            key={item.value}
            to={`/events?category=${item.value}${city ? `&city=${encodeURIComponent(city)}` : ''}`}
            className="border border-rule px-3 py-2 text-sm"
          >
            {item.label}
          </Link>
        ))}
      </div>

      <section className="grid gap-4">
        <h2>{city ? `This week in ${city}` : 'This week'}</h2>
        {loading ? (
          <div className="grid grid-cols-2 gap-4 md:grid-cols-4">
            {Array.from({ length: 4 }, (_, index) => (
              <Skeleton key={index} className="aspect-[3/4]" />
            ))}
          </div>
        ) : (
          <div className="grid grid-cols-2 gap-4 md:grid-cols-4">
            {events.map((event) => (
              <EventCard key={event.id} event={event} />
            ))}
          </div>
        )}
        {!loading && events.length === 0 ? (
          <p className="text-muted">Nothing is scheduled in this city for the next seven days.</p>
        ) : null}
      </section>
    </div>
  )
}
