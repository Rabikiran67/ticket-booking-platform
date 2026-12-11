import { useQuery } from '@tanstack/react-query'
import { useSearchParams } from 'react-router'
import { categories, searchEvents } from '@/api/catalog'
import { AskSearch } from '@/features/catalog/AskSearch'
import { EmptyState } from '@/components/common/empty-state'
import { EventCard } from '@/components/common/event-card'
import { useCity } from '@/components/common/shell'
import { Skeleton } from '@/components/common/skeleton'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'

export function SearchPage() {
  const { city } = useCity()
  const [params, setParams] = useSearchParams()
  const category = params.get('category') ?? ''
  const date = params.get('date') ?? ''
  const q = params.get('q') ?? ''
  const page = Math.max(Number(params.get('page') ?? '1') || 1, 1)

  const results = useQuery({
    queryKey: ['events', 'search', city, category, date, q, page],
    queryFn: () =>
      searchEvents({
        city: city || undefined,
        category: category || undefined,
        date: date || undefined,
        q: q || undefined,
        page: page - 1,
        size: 12,
      }),
    enabled: Boolean(city),
  })

  function update(next: Record<string, string>) {
    const paramsNext = new URLSearchParams(params)
    for (const [key, value] of Object.entries(next)) {
      if (value) paramsNext.set(key, value)
      else paramsNext.delete(key)
    }
    if (!('page' in next)) paramsNext.delete('page')
    setParams(paramsNext)
  }

  const totalPages = results.data?.totalPages ?? 0

  return (
    <div className="grid gap-8">
      <h1>Search</h1>
      <AskSearch />
      <form
        className="grid gap-4 border border-rule p-4 md:grid-cols-4"
        onSubmit={(event) => {
          event.preventDefault()
          const data = new FormData(event.currentTarget)
          update({
            q: String(data.get('q') ?? ''),
            category: String(data.get('category') ?? ''),
            date: String(data.get('date') ?? ''),
          })
        }}
      >
        <div className="grid gap-1">
          <Label htmlFor="q">Title</Label>
          <Input id="q" name="q" defaultValue={q} key={q} />
        </div>
        <div className="grid gap-1">
          <Label htmlFor="category">Category</Label>
          <select
            id="category"
            name="category"
            aria-label="Category"
            className="min-h-12 border border-muted bg-paper px-3"
            value={category}
            onChange={(event) => update({ category: event.target.value })}
          >
            <option value="">Any</option>
            {categories.map((item) => (
              <option key={item.value} value={item.value}>
                {item.label}
              </option>
            ))}
          </select>
        </div>
        <div className="grid gap-1">
          <Label htmlFor="date">Date</Label>
          <Input
            id="date"
            name="date"
            type="date"
            aria-label="Date"
            value={date}
            onChange={(event) => update({ date: event.target.value })}
          />
        </div>
        <div className="flex items-end">
          <Button type="submit" variant="primary">
            Apply
          </Button>
        </div>
      </form>

      {results.isLoading ? (
        <div className="grid grid-cols-2 gap-4 md:grid-cols-4">
          {Array.from({ length: 4 }, (_, index) => (
            <Skeleton key={index} className="aspect-[3/4]" />
          ))}
        </div>
      ) : null}

      {results.data && results.data.content.length === 0 ? (
        <EmptyState figure="search" title="Search found nothing">
          <button type="button" className="underline" onClick={() => update({ q: '', category: '', date: '' })}>
            Clear filters
          </button>
        </EmptyState>
      ) : null}

      <div className="grid grid-cols-2 gap-4 md:grid-cols-4">
        {results.data?.content.map((event) => (
          <EventCard key={event.id} event={event} />
        ))}
      </div>

      {totalPages > 1 ? (
        <div className="flex gap-2">
          <Button type="button" disabled={page <= 1} onClick={() => update({ page: String(page - 1) })}>
            Previous
          </Button>
          <Button
            type="button"
            disabled={page >= totalPages}
            onClick={() => update({ page: String(page + 1) })}
          >
            Next
          </Button>
        </div>
      ) : null}
    </div>
  )
}
