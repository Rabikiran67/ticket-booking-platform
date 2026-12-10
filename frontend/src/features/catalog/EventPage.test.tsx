import { http, HttpResponse } from 'msw'
import { expect, it } from 'vitest'
import { screen } from '@testing-library/react'
import { renderRoute } from '@/test/render'
import { server } from '@/test/server'

const event = {
  id: '33371fcf-f5a1-4e61-8b8a-d4d4787bfc8c',
  title: 'The Last Screening',
  description: 'A late show.',
  category: 'MOVIE',
  language: 'Hindi',
  durationMinutes: 120,
  ageRating: 'UA',
}

it('groups shows under their venues', async () => {
  server.use(
    http.get('*/api/v1/events/:id/shows', () =>
      HttpResponse.json({
        eventId: event.id,
        venues: [
          {
            venueId: 'v1',
            venueName: 'PVR Forum Mall',
            city: 'Bengaluru',
            shows: [
              {
                id: 's1',
                startTime: '2026-12-10T18:00:00Z',
                endTime: '2026-12-10T20:00:00Z',
                screenName: 'Screen 1',
                status: 'SCHEDULED',
              },
            ],
          },
          {
            venueId: 'v2',
            venueName: 'INOX',
            city: 'Bengaluru',
            shows: [
              {
                id: 's2',
                startTime: '2026-12-10T19:30:00Z',
                endTime: '2026-12-10T21:30:00Z',
                screenName: 'Screen 2',
                status: 'SCHEDULED',
              },
            ],
          },
        ],
      }),
    ),
    http.get('*/api/v1/events/:id', () => HttpResponse.json(event)),
  )

  renderRoute(`/events/${event.id}`)
  expect(await screen.findByRole('heading', { name: 'PVR Forum Mall' })).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'INOX' })).toBeInTheDocument()
  expect(screen.getAllByRole('link', { name: /pm|am/i }).length).toBe(2)
})
