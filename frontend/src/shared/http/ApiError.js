// One error shape for every failed request, matching the contract's Error type:
// { code, message, details[] }. Pages only ever handle this shape.

export class ApiError extends Error {
  constructor({ status, code, message, details = [] }) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.details = details
  }
}

export function toApiError(error) {
  if (error instanceof ApiError) return error

  const response = error?.response
  if (!response) {
    return new ApiError({
      status: 0,
      code: 'NETWORK_ERROR',
      message: 'Cannot reach the server. Check your connection and try again.',
    })
  }

  const body = response.data ?? {}
  return new ApiError({
    status: response.status,
    code: body.code ?? `HTTP_${response.status}`,
    message: body.message ?? 'Something went wrong. Please try again.',
    details: Array.isArray(body.details) ? body.details : [],
  })
}
