import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { login } from '@/api/auth'
import { isApiError } from '@/api/client'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { loginSchema, type LoginValues } from './schemas'

export function LoginPage() {
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const form = useForm<LoginValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '' },
  })

  return (
    <div className="mx-auto grid max-w-md gap-6 py-6">
      <h1>Log in</h1>
      <form
        className="grid gap-4"
        onSubmit={form.handleSubmit(async (values) => {
          try {
            await login(values.email, values.password)
            const next = params.get('next')
            navigate(next && next.startsWith('/') ? next : '/')
          } catch (error) {
            if (isApiError(error) && error.status === 401) {
              form.setError('root', { message: 'Email or password is not recognised.' })
              return
            }
            form.setError('root', { message: 'Something went wrong. Try again.' })
          }
        })}
      >
        <div className="grid gap-1">
          <Label htmlFor="email">Email</Label>
          <Input id="email" type="email" autoComplete="email" {...form.register('email')} />
          {form.formState.errors.email ? (
            <p className="text-sm text-danger">{form.formState.errors.email.message}</p>
          ) : null}
        </div>
        <div className="grid gap-1">
          <Label htmlFor="password">Password</Label>
          <Input id="password" type="password" autoComplete="current-password" {...form.register('password')} />
          {form.formState.errors.password ? (
            <p className="text-sm text-danger">{form.formState.errors.password.message}</p>
          ) : null}
        </div>
        {form.formState.errors.root ? (
          <p className="text-sm text-danger">{form.formState.errors.root.message}</p>
        ) : null}
        <Button type="submit" variant="primary" disabled={form.formState.isSubmitting}>
          Sign in
        </Button>
      </form>
      <Link to="/register" className="text-sm underline">
        Create an account
      </Link>
    </div>
  )
}
