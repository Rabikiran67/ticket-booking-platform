import { cva, type VariantProps } from 'class-variance-authority'
import type { ButtonHTMLAttributes } from 'react'
import { cn } from '@/lib/utils'

const buttonVariants = cva(
  'inline-flex min-h-12 items-center justify-center border border-ink bg-transparent px-5 font-display text-lg font-normal uppercase text-ink transition-colors duration-150 disabled:opacity-50',
  {
    variants: {
      variant: {
        primary: 'border-accent bg-accent text-accent-ink',
        ghost: 'border-transparent px-3',
      },
    },
    defaultVariants: { variant: 'ghost' },
  },
)

type Props = ButtonHTMLAttributes<HTMLButtonElement> & VariantProps<typeof buttonVariants>

export function Button({ className, variant, type = 'button', ...props }: Props) {
  return <button type={type} className={cn(buttonVariants({ variant }), className)} {...props} />
}
