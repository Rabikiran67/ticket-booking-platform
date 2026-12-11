import { http, HttpResponse } from 'msw'
import { expect, it } from 'vitest'
import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { renderRoute } from '@/test/render'
import { server } from '@/test/server'

const eventPage = {
  content: [
    {
      id: 'e1',
      title: 'Open Mic',
      category: 'COMEDY',
      language: 'English',
      durationMinutes: 90,
      posterUrl: null,
    },
  ],
  page: 0,
  size: 12,
  totalElements: 1,
  totalPages: 1,
}

const intent = {
  intent: {
    city: 'Bengaluru',
    categories: ['COMEDY'],
    dateFrom: '2026-12-13',
    dateTo: '2026-12-14',
    maxPrice: 500,
    language: null,
    text: null,
    confidence: 0.9,
  },
  appliedFilters: {
    city: 'Bengaluru',
    categories: ['COMEDY'],
    dateFrom: '2026-12-13',
    dateTo: '2026-12-14',
    maxPrice: 500,
    language: null,
    text: null,
  },
  warnings: ["We don't have shows in Pune yet"],
  results: eventPage,
  source: 'AI',
}

it('renders filter chips from the intent and drops one without another AI call', async () => {
  const aiCalls: string[] = []
  const eventQueries: string[] = []
  server.use(
    http.post('*/api/v1/search/ai', async ({ request }) => {
      aiCalls.push(await request.text())
      return HttpResponse.json(intent)
    }),
    http.get('*/api/v1/events', ({ request }) => {
      eventQueries.push(new URL(request.url).search)
      return HttpResponse.json(eventPage)
    }),
  )
  const user = userEvent.setup()
  renderRoute('/')
  await user.click(await screen.findByRole('button', { name: 'comedy shows in Bengaluru this weekend under 500' }))
  expect(await screen.findByRole('button', { name: 'Bengaluru ×' })).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Comedy ×' })).toBeInTheDocument()
  expect(screen.getByText("We don't have shows in Pune yet")).toBeInTheDocument()
  await user.click(screen.getByRole('button', { name: 'Bengaluru ×' }))
  expect(eventQueries.some((query) => !query.includes('city=Bengaluru') && query.includes('category=COMEDY'))).toBe(true)
  expect(aiCalls).toHaveLength(1)
})

it('shows keyword results when the model falls back', async () => {
  server.use(
    http.post('*/api/v1/search/ai', () =>
      HttpResponse.json({
        ...intent,
        source: 'FALLBACK',
        warnings: ['The AI search is unavailable, so this is a keyword search'],
        appliedFilters: {
          city: null,
          categories: [],
          dateFrom: null,
          dateTo: null,
          maxPrice: null,
          language: null,
          text: 'late show',
        },
      }),
    ),
  )
  const user = userEvent.setup()
  renderRoute('/events')
  await user.click(await screen.findByRole('button', { name: 'concerts in Mumbai tonight' }))
  expect(await screen.findByText('Showing keyword results')).toBeInTheDocument()
})

it('shows how long to wait after too many AI searches', async () => {
  server.use(
    http.post('*/api/v1/search/ai', () =>
      HttpResponse.json(
        { title: 'Too Many Requests', status: 429, detail: 'Too many AI searches' },
        { status: 429, headers: { 'Retry-After': '12' } },
      ),
    ),
  )
  const user = userEvent.setup()
  renderRoute('/events')
  await user.click(await screen.findByRole('button', { name: 'kal raat Hyderabad mein movie under 300' }))
  expect(await screen.findByText('Too many AI searches, try again in 12 seconds')).toBeInTheDocument()
})
