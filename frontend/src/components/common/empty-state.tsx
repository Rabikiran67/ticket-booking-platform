import { Loupe, Rail, Sieve } from '@lucasmarkes/hairline/react'
import type { ReactNode } from 'react'

const figures = {
  search: Loupe,
  shows: Sieve,
  missing: Rail,
} as const

export function EmptyState({
  figure,
  title,
  children,
}: {
  figure: keyof typeof figures
  title: string
  children?: ReactNode
}) {
  const Figure = figures[figure]
  const still =
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(prefers-reduced-motion: reduce)').matches
  return (
    <div className="grid justify-items-center gap-3 px-4 py-16 text-center">
      <Figure style={{ width: 200 }} intensity={still ? 0 : 0.4} label={title} />
      <h2>{title}</h2>
      {children}
    </div>
  )
}
