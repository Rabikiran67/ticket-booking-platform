import { http, HttpResponse } from 'msw'
import { expect, it } from 'vitest'
import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { renderRoute } from '@/test/render'
import { server } from '@/test/server'

it('writes the category filter into the url', async () => {
  server.use(
    http.get('*/api/v1/events', () =>
      HttpResponse.json({
        content: [
          {
            id: 'e1',
            title: 'The Last Screening',
            category: 'MOVIE',
            language: 'Hindi',
            durationMinutes: 120,
            posterUrl: null,
          },
        ],
        page: 0,
        size: 12,
        totalElements: 1,
        totalPages: 1,
      }),
    ),
  )
  const user = userEvent.setup()
  const { router } = renderRoute('/events')
  await user.selectOptions(await screen.findByLabelText('Category'), 'MOVIE')
  expect(router.state.location.search).toContain('category=MOVIE')
})
