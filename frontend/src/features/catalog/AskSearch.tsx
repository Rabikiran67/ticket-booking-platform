import { useMutation, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { askAiSearch, categoryLabel, searchEvents, type AppliedFilters, type EventPage } from '@/api/catalog'
import { isApiError } from '@/api/client'
import { EventCard } from '@/components/common/event-card'
import { Skeleton } from '@/components/common/skeleton'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { formatDay, rupees } from '@/lib/dates'

const EXAMPLES = [
  'comedy shows in Bengaluru this weekend under 500',
  'kal raat Hyderabad mein movie under 300',
  'concerts in Mumbai tonight',
]

type Chip = { id: string; label: string; remove: (filters: AppliedFilters) => AppliedFilters }

function chipsFor(filters: AppliedFilters): Chip[] {
  const chips: Chip[] = []
  if (filters.city) {
    chips.push({
      id: 'city',
      label: filters.city,
      remove: (current) => ({ ...current, city: null }),
    })
  }
  for (const category of filters.categories) {
    chips.push({
      id: `category-${category}`,
      label: categoryLabel(category),
      remove: (current) => ({
        ...current,
        categories: current.categories.filter((item) => item !== category),
      }),
    })
  }
  if (filters.dateFrom || filters.dateTo) {
    const from = filters.dateFrom ? formatDay(filters.dateFrom) : ''
    const to = filters.dateTo ? formatDay(filters.dateTo) : ''
    const label = from && to && from !== to ? `${from} – ${to}` : from || to
    chips.push({
      id: 'dates',
      label,
      remove: (current) => ({ ...current, dateFrom: null, dateTo: null }),
    })
  }
  if (filters.maxPrice != null) {
    chips.push({
      id: 'price',
      label: `Under ${rupees(filters.maxPrice)}`,
      remove: (current) => ({ ...current, maxPrice: null }),
    })
  }
  if (filters.language) {
    chips.push({
      id: 'language',
      label: filters.language,
      remove: (current) => ({ ...current, language: null }),
    })
  }
  if (filters.text) {
    chips.push({
      id: 'text',
      label: filters.text,
      remove: (current) => ({ ...current, text: null }),
    })
  }
  return chips
}

export function AskSearch() {
  const [draft, setDraft] = useState('')
  const [filters, setFilters] = useState<AppliedFilters | null>(null)
  const [aiPage, setAiPage] = useState<EventPage | null>(null)
  const [warnings, setWarnings] = useState<string[]>([])
  const [source, setSource] = useState<'AI' | 'FALLBACK' | null>(null)
  const [refined, setRefined] = useState(false)
  const [limitMessage, setLimitMessage] = useState('')

  const ask = useMutation({
    mutationFn: askAiSearch,
    onSuccess: (response) => {
      setLimitMessage('')
      setFilters(response.appliedFilters)
      setAiPage(response.results)
      setWarnings(response.warnings)
      setSource(response.source)
      setRefined(false)
    },
    onError: (error) => {
      if (isApiError(error) && error.status === 429) {
        const wait = error.retryAfterSeconds ?? 60
        setLimitMessage(`Too many AI searches, try again in ${wait} seconds`)
      }
    },
  })

  const refinedResults = useQuery({
    queryKey: ['events', 'ai-refine', filters],
    queryFn: () =>
      searchEvents({
        city: filters?.city || undefined,
        category: filters?.categories.length === 1 ? filters.categories[0] : undefined,
        dateFrom: filters?.dateFrom || undefined,
        dateTo: filters?.dateTo || undefined,
        maxPrice: filters?.maxPrice ?? undefined,
        language: filters?.language || undefined,
        q: filters?.text || undefined,
        size: 12,
      }),
    enabled: refined && filters != null,
  })

  const page = refined ? refinedResults.data : aiPage
  const loading = ask.isPending || (refined && refinedResults.isLoading)

  function submit(query: string) {
    const trimmed = query.trim()
    if (trimmed.length < 3) return
    setDraft(trimmed)
    setLimitMessage('')
    ask.mutate(trimmed)
  }

  function removeChip(chip: Chip) {
    if (!filters) return
    setFilters(chip.remove(filters))
    setRefined(true)
    setSource(null)
  }

  return (
    <section className="grid gap-4 border border-rule p-4">
      <div className="flex items-baseline justify-between gap-4">
        <h2>Ask in plain English</h2>
        <span className="border border-rule px-2 py-1 text-xs uppercase tracking-wide">AI</span>
      </div>
      <form
        className="flex flex-wrap gap-2"
        onSubmit={(event) => {
          event.preventDefault()
          submit(draft)
        }}
      >
        <label className="sr-only" htmlFor="plain-english">
          Ask in plain English
        </label>
        <Input
          id="plain-english"
          value={draft}
          onChange={(event) => setDraft(event.target.value)}
          placeholder="comedy shows in Bengaluru this weekend under 500"
          className="min-w-0 flex-1"
        />
        <Button type="submit" variant="primary" disabled={ask.isPending}>
          Search
        </Button>
      </form>
      <div className="flex flex-wrap gap-2">
        {EXAMPLES.map((example) => (
          <button
            key={example}
            type="button"
            className="border border-rule px-3 py-2 text-left text-sm"
            onClick={() => submit(example)}
          >
            {example}
          </button>
        ))}
      </div>
      {limitMessage ? <p>{limitMessage}</p> : null}
      {source === 'FALLBACK' ? <p>Showing keyword results</p> : null}
      {warnings.map((warning) => (
        <p key={warning}>{warning}</p>
      ))}
      {filters ? (
        <div className="flex flex-wrap gap-2">
          {chipsFor(filters).map((chip) => (
            <button key={chip.id} type="button" className="border border-rule px-3 py-2 text-sm" onClick={() => removeChip(chip)}>
              {chip.label} ×
            </button>
          ))}
        </div>
      ) : null}
      {loading ? (
        <div className="grid grid-cols-2 gap-4 md:grid-cols-4">
          {Array.from({ length: 4 }, (_, index) => (
            <Skeleton key={index} className="aspect-[3/4]" />
          ))}
        </div>
      ) : null}
      {page && page.content.length > 0 ? (
        <div className="grid grid-cols-2 gap-4 md:grid-cols-4">
          {page.content.map((event) => (
            <EventCard key={event.id} event={event} />
          ))}
        </div>
      ) : null}
    </section>
  )
}
