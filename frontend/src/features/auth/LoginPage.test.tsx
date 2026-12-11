import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { renderRoute } from '@/test/render'
import { server } from '@/test/server'

describe('login', () => {
  it('shows a validation message and a generic server error', async () => {
    const user = userEvent.setup()
    renderRoute('/login')

    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByText('Enter a valid email')).toBeInTheDocument()

    server.use(
      http.post('*/api/v1/auth/login', () =>
        HttpResponse.json({ title: 'Unauthorized', status: 401, detail: 'Bad credentials' }, { status: 401 }),
      ),
    )
    await user.type(screen.getByLabelText('Email'), 'ada@example.com')
    await user.type(screen.getByLabelText('Password'), 'correct-horse')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByText('Email or password is not recognised.')).toBeInTheDocument()
    expect(screen.queryByText('Bad credentials')).not.toBeInTheDocument()
  })
})

describe('protected route', () => {
  it('sends an anonymous visitor to login', async () => {
    const { router } = renderRoute('/me')
    expect(await screen.findByRole('heading', { name: 'Log in' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/login')
  })
})
