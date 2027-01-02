// One error shape for every failed request, matching the contract's Error type:
// { code, message, details[] }, plus the HTTP status and, when the server sends Retry-After
// (e.g. 423 ACCOUNT_LOCKED), how many seconds to wait. Pages only ever handle this shape.

export class ApiError extends Error {
  // notApplied: the request was refused before it could change anything, even if the status says 5xx (for example
  // a 401 for an expired token whose refresh then failed). Callers may then say "try again" without reading first.
  constructor({ status, code, message, details = [], retryAfterSeconds = null, notApplied = false }) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.details = details
    this.retryAfterSeconds = retryAfterSeconds // null when the server did not say
    this.notApplied = notApplied
  }
}

// Retry-After is either whole seconds ("60") or an HTTP date. Missing or malformed → null.
export function parseRetryAfter(value, now = Date.now()) {
  if (value == null) return null
  const text = String(value).trim()
  if (text === '') return null
  if (/^\d+$/.test(text)) return Number(text)
  const at = Date.parse(text)
  if (Number.isNaN(at)) return null
  return Math.max(0, Math.ceil((at - now) / 1000))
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
    retryAfterSeconds: parseRetryAfter(response.headers?.['retry-after']),
  })
}
