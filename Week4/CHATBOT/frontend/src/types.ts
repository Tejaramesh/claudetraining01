export type ChatRole = 'user' | 'assistant' | 'error'

export interface ChatMessage {
  /** Local id, used only for list keys. */
  id: string
  /** `error` messages render the friendly problem detail inside the message list. */
  role: ChatRole
  text: string
}

export type ChatStatus = 'idle' | 'loading' | 'error'

export type ChatErrorCode =
  | 'INVALID_REQUEST'
  | 'RATE_LIMITED'
  | 'UNAVAILABLE'
  | 'TIMEOUT'
  | 'EMPTY_REPLY'
  | 'INTERNAL'

/** `application/problem+json` body returned by the backend on failure. */
export interface ChatErrorBody {
  status: number
  title: string
  /** Friendly, non-technical text that is safe to show to the customer. */
  detail: string
  code: ChatErrorCode
}
