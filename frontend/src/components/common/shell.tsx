/* eslint-disable react-refresh/only-export-components */
import { useQuery } from '@tanstack/react-query'
import { createContext, useContext, useState, type ReactNode } from 'react'
import { Link, NavLink, useNavigate } from 'react-router'
import { fetchCities } from '@/api/catalog'
import { useSession } from '@/app/session'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'

const CITY_KEY = 'tb.city'

type CityValue = {
  city: string
  choose: (next: string) => void
  cities: string[]
  loading: boolean
}

const CityContext = createContext<CityValue | null>(null)

export function CityProvider({ children }: { children: ReactNode }) {
  const cities = useQuery({ queryKey: ['cities'], queryFn: fetchCities })
  const [chosen, setChosen] = useState(() => localStorage.getItem(CITY_KEY) ?? '')
  const list = cities.data?.cities ?? []
  const city = chosen && (list.length === 0 || list.includes(chosen)) ? chosen : (list[0] ?? '')

  function choose(next: string) {
    setChosen(next)
    localStorage.setItem(CITY_KEY, next)
  }

  const value: CityValue = {
    city,
    choose,
    cities: cities.data?.cities ?? [],
    loading: cities.isLoading,
  }
  return <CityContext.Provider value={value}>{children}</CityContext.Provider>
}

export function useCity() {
  const value = useContext(CityContext)
  if (!value) throw new Error('useCity must be used inside CityProvider')
  return value
}

function ShellFrame({ children }: { children: ReactNode }) {
  const { city, choose, cities } = useCity()
  const { token, claims, logout } = useSession()
  const navigate = useNavigate()
  const [dark, setDark] = useState(() => document.documentElement.classList.contains('dark'))

  function toggleTheme() {
    const next = !dark
    setDark(next)
    document.documentElement.classList.toggle('dark', next)
    localStorage.setItem('tb.theme', next ? 'dark' : 'light')
  }

  return (
    <div className="flex min-h-screen flex-col">
      <header className="border-b border-rule">
        <div className="mx-auto grid w-full max-w-[var(--content)] gap-4 px-4 py-4 md:grid-cols-[auto_1fr_auto] md:items-center">
          <Link to="/" className="display text-xl">
            House
          </Link>
          <form
            className="flex gap-2"
            role="search"
            onSubmit={(event) => {
              event.preventDefault()
              const data = new FormData(event.currentTarget)
              const q = String(data.get('q') ?? '')
              const params = new URLSearchParams()
              if (city) params.set('city', city)
              if (q) params.set('q', q)
              navigate(`/events?${params}`)
            }}
          >
            <label className="sr-only" htmlFor="site-search">
              Search titles
            </label>
            <Input id="site-search" name="q" placeholder="Search titles" />
            <Button type="submit" variant="primary">
              Search
            </Button>
          </form>
          <div className="flex flex-wrap items-center gap-2">
            <label className="sr-only" htmlFor="city">
              City
            </label>
            <select
              id="city"
              aria-label="City"
              className="min-h-12 border border-muted bg-paper px-3"
              value={city}
              onChange={(event) => choose(event.target.value)}
            >
              {cities.map((name) => (
                <option key={name} value={name}>
                  {name}
                </option>
              ))}
            </select>
            <Button type="button" onClick={toggleTheme} aria-pressed={dark}>
              {dark ? 'Light' : 'Dark'}
            </Button>
            {token ? (
              <>
                <NavLink to="/bookings" className="px-2 text-sm">
                  Bookings
                </NavLink>
                <NavLink to="/me" className="px-2 text-sm">
                  Account
                </NavLink>
                {claims?.roles.some((role) => role === 'ADMIN' || role === 'ROLE_ADMIN') ? (
                  <NavLink to="/admin/check-in" className="px-2 text-sm">
                    Check in
                  </NavLink>
                ) : null}
                <Button
                  type="button"
                  onClick={() => {
                    logout()
                    navigate('/')
                  }}
                >
                  Log out
                </Button>
              </>
            ) : (
              <NavLink
                to="/login"
                className="inline-flex min-h-12 items-center border border-accent bg-accent px-5 font-display text-lg uppercase text-accent-ink"
              >
                Log in
              </NavLink>
            )}
          </div>
        </div>
      </header>
      <main className="mx-auto w-full max-w-[var(--content)] flex-1 px-4 py-8">{children}</main>
      <footer className="border-t border-rule">
        <div className="mx-auto flex w-full max-w-[var(--content)] flex-wrap gap-x-6 gap-y-2 px-4 py-6 text-sm text-muted">
          <span>House is a placeholder name.</span>
          <a href="https://hairline.lucasmarkes.com/">Empty states use Hairline, MIT.</a>
        </div>
      </footer>
    </div>
  )
}

export function Shell({ children }: { children: ReactNode }) {
  return (
    <CityProvider>
      <ShellFrame>{children}</ShellFrame>
    </CityProvider>
  )
}
