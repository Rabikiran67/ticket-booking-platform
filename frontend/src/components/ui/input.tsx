import type { InputHTMLAttributes } from 'react'
import { cn } from '@/lib/utils'

export function Input({ className, ...props }: InputHTMLAttributes<HTMLInputElement>) {
  return (
    <input
      className={cn(
        'min-h-12 w-full border border-muted bg-paper px-3 text-ink placeholder:text-muted',
        className,
      )}
      {...props}
    />
  )
}
