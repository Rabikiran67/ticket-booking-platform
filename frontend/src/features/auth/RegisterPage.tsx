import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { Link, useNavigate } from 'react-router'
import { register as registerAccount } from '@/api/auth'
import { isApiError } from '@/api/client'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { registerSchema, type RegisterValues } from './schemas'

export function RegisterPage() {
  const navigate = useNavigate()
  const form = useForm<RegisterValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: { email: '', password: '', fullName: '' },
  })

  return (
    <div className="mx-auto grid max-w-md gap-6 py-6">
      <h1>Create an account</h1>
      <form
        className="grid gap-4"
        onSubmit={form.handleSubmit(async (values) => {
          try {
            await registerAccount(values.email, values.password, values.fullName)
            navigate('/login')
          } catch (error) {
            if (isApiError(error) && error.status === 409) {
              form.setError('email', { message: error.detail || 'Email is already registered' })
              return
            }
            form.setError('root', { message: 'Something went wrong. Try again.' })
          }
        })}
      >
        <div className="grid gap-1">
          <Label htmlFor="fullName">Full name</Label>
          <Input id="fullName" autoComplete="name" {...form.register('fullName')} />
          {form.formState.errors.fullName ? (
            <p className="text-sm text-danger">{form.formState.errors.fullName.message}</p>
          ) : null}
        </div>
        <div className="grid gap-1">
          <Label htmlFor="email">Email</Label>
          <Input id="email" type="email" autoComplete="email" {...form.register('email')} />
          {form.formState.errors.email ? (
            <p className="text-sm text-danger">{form.formState.errors.email.message}</p>
          ) : null}
        </div>
        <div className="grid gap-1">
          <Label htmlFor="password">Password</Label>
          <Input id="password" type="password" autoComplete="new-password" {...form.register('password')} />
          {form.formState.errors.password ? (
            <p className="text-sm text-danger">{form.formState.errors.password.message}</p>
          ) : null}
        </div>
        {form.formState.errors.root ? (
          <p className="text-sm text-danger">{form.formState.errors.root.message}</p>
        ) : null}
        <Button type="submit" variant="primary" disabled={form.formState.isSubmitting}>
          Register
        </Button>
      </form>
      <Link to="/login" className="text-sm underline">
        Already have an account
      </Link>
    </div>
  )
}
