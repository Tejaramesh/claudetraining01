import type { ChatErrorBody } from '../types'
import { readSse } from './sse'

export const GENERIC_ERROR = 'Something went wrong. Please try again.'

/**
 * A failure that is safe to show to the customer. `message` is either the friendly `detail` the
 * backend chose for its failure code, or the generic fallback. Raw network or HTTP error text is
 * never used as the message.
 */
export class ApiError extends Error {
  code: ChatErrorBody['code'] | undefined

  constructor(message: string, code?: ChatErrorBody['code']) {
    super(message)
    this.name = 'ApiError'
    this.code = code
  }
}

function friendlyDetail(body: unknown): { detail: string; code?: ChatErrorBody['code'] } | null {
  if (typeof body !== 'object' || body === null) return null
  const { detail, code } = body as Partial<ChatErrorBody>
  if (typeof detail !== 'string' || detail.trim() === '') return null
  return { detail, code }
}

/** Reads a failed response. Only a well-formed problem+json body is trusted for its text. */
async function toApiError(response: Response): Promise<ApiError> {
  const contentType = response.headers.get('Content-Type') ?? ''
  if (contentType.includes('json')) {
    try {
      const parsed = friendlyDetail(await response.json())
      if (parsed) return new ApiError(parsed.detail, parsed.code)
    } catch {
      // Not parseable: fall through to the generic message.
    }
  }
  return new ApiError(GENERIC_ERROR)
}

/**
 * Sends one customer message and calls `onToken` with each piece of the reply as it is generated
 * (contracts/chat-stream.md). Resolves when the server sends `done`. Rejects with an ApiError when
 * the request is refused, when the server sends an `error` event, or when the stream ends without a
 * terminal event (a cut-off reply is never treated as complete).
 */
export async function streamMessage(
  sessionId: string,
  message: string,
  onToken: (text: string) => void,
): Promise<void> {
  let response: Response
  try {
    response = await fetch('/api/chat/stream', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'text/event-stream, application/problem+json',
      },
      body: JSON.stringify({ sessionId, message }),
    })
  } catch {
    throw new ApiError(GENERIC_ERROR)
  }

  if (!response.ok) {
    throw await toApiError(response)
  }
  if (!response.body) {
    throw new ApiError(GENERIC_ERROR)
  }

  let received = false
  try {
    for await (const event of readSse(response.body)) {
      if (event.event === 'token') {
        const text = (JSON.parse(event.data) as { text?: unknown }).text
        if (typeof text === 'string' && text !== '') {
          received = true
          onToken(text)
        }
      } else if (event.event === 'error') {
        const parsed = friendlyDetail(JSON.parse(event.data))
        throw new ApiError(parsed?.detail ?? GENERIC_ERROR, parsed?.code)
      } else if (event.event === 'done') {
        if (!received) throw new ApiError(GENERIC_ERROR)
        return
      }
    }
  } catch (error) {
    if (error instanceof ApiError) throw error
    throw new ApiError(GENERIC_ERROR)
  }
  // The stream ended without `done` or `error`: the reply was cut off.
  throw new ApiError(GENERIC_ERROR)
}

/**
 * Sends one customer message and returns the whole reply at once (the first contract,
 * POST /api/chat). Kept as the simple fallback next to the streaming call.
 *
 * The URL is relative on purpose: in development Vite proxies /api to the backend, so no host and
 * no credential is ever part of the bundle.
 */
export async function sendMessage(sessionId: string, message: string): Promise<string> {
  let response: Response
  try {
    response = await fetch('/api/chat', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json, application/problem+json',
      },
      body: JSON.stringify({ sessionId, message }),
    })
  } catch {
    // Network failure: never surface the browser's technical message.
    throw new ApiError(GENERIC_ERROR)
  }

  if (!response.ok) {
    throw await toApiError(response)
  }

  try {
    const body = (await response.json()) as { reply?: unknown }
    if (typeof body.reply === 'string' && body.reply.trim() !== '') return body.reply
  } catch {
    // fall through
  }
  throw new ApiError(GENERIC_ERROR)
}
