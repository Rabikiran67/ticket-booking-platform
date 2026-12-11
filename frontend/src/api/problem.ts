export type ProblemDetail = {
  type?: string
  title?: string
  status?: number
  detail?: string
  instance?: string
  takenSeatIds?: string[]
}

export class ApiError extends Error {
  readonly status: number
  readonly title: string
  readonly detail: string
  readonly takenSeatIds: string[]

  constructor(status: number, title: string, detail: string, takenSeatIds: string[] = []) {
    super(detail || title)
    this.name = 'ApiError'
    this.status = status
    this.title = title
    this.detail = detail
    this.takenSeatIds = takenSeatIds
  }
}

export async function problemFrom(response: Response): Promise<ApiError> {
  let title = 'Request failed'
  let detail = ''
  let takenSeatIds: string[] = []
  try {
    const body = (await response.json()) as ProblemDetail
    if (typeof body.title === 'string' && body.title) title = body.title
    if (typeof body.detail === 'string') detail = body.detail
    if (Array.isArray(body.takenSeatIds)) {
      takenSeatIds = body.takenSeatIds.filter((id): id is string => typeof id === 'string')
    }
  } catch {
    detail = ''
  }
  return new ApiError(response.status, title, detail, takenSeatIds)
}
