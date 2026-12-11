import type { components } from '@/api/generated/catalog'
import { apiClient } from '@/api/client'

export type Cities = components['schemas']['Cities']
export type EventSummary = components['schemas']['EventSummary']
export type EventPage = components['schemas']['EventPage']
export type EventDetails = components['schemas']['EventDetails']
export type EventShows = components['schemas']['EventShows']
export type VenueShows = components['schemas']['VenueShows']

export const categories = [
  { value: 'MOVIE', label: 'Movies' },
  { value: 'CONCERT', label: 'Concerts' },
  { value: 'COMEDY', label: 'Comedy' },
  { value: 'SPORTS', label: 'Sports' },
  { value: 'THEATRE', label: 'Theatre' },
] as const

export function categoryLabel(value: string): string {
  return categories.find((item) => item.value === value)?.label ?? value
}

export function fetchCities() {
  return apiClient<Cities>('/api/v1/cities')
}

export type AppliedFilters = {
  city: string | null
  categories: string[]
  dateFrom: string | null
  dateTo: string | null
  maxPrice: number | null
  language: string | null
  text: string | null
}

export type AiSearchResponse = {
  intent: AppliedFilters & { confidence: number }
  appliedFilters: AppliedFilters
  warnings: string[]
  results: EventPage
  source: 'AI' | 'FALLBACK'
}

export function searchEvents(query: {
  city?: string
  category?: string
  date?: string
  dateFrom?: string
  dateTo?: string
  maxPrice?: number
  language?: string
  q?: string
  page?: number
  size?: number
}) {
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== '') params.set(key, String(value))
  }
  const suffix = params.size ? `?${params}` : ''
  return apiClient<EventPage>(`/api/v1/events${suffix}`)
}

export function askAiSearch(query: string) {
  return apiClient<AiSearchResponse>('/api/v1/search/ai', {
    method: 'POST',
    body: JSON.stringify({ query }),
  })
}

export function fetchEvent(id: string) {
  return apiClient<EventDetails>(`/api/v1/events/${id}`)
}

export function fetchShows(id: string, query: { city?: string; date?: string }) {
  const params = new URLSearchParams()
  if (query.city) params.set('city', query.city)
  if (query.date) params.set('date', query.date)
  const suffix = params.size ? `?${params}` : ''
  return apiClient<EventShows>(`/api/v1/events/${id}/shows${suffix}`)
}
