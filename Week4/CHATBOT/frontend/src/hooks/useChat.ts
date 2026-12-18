import { useCallback, useRef, useState } from 'react'
import { ApiError, GENERIC_ERROR, streamMessage } from '../api/chatApi'
import { MAX_MESSAGE_LENGTH } from '../config'
import type { ChatMessage, ChatStatus } from '../types'

function newId(): string {
  return crypto.randomUUID()
}

export interface UseChat {
  messages: ChatMessage[]
  status: ChatStatus
  /** True once the first part of the reply has arrived, until the reply is complete. */
  streaming: boolean
  draft: string
  /** Inline hint shown next to the input (blank draft, message too long). */
  hint: string
  setDraft: (value: string) => void
  send: () => Promise<void>
  /** Clears the conversation and starts a new one with a new sessionId. */
  startNewChat: () => void
}

/**
 * Conversation state for one browser session.
 *
 * The sessionId lives in memory only. It is never written to localStorage or sessionStorage, so a
 * page reload starts a new conversation, matching the backend, which keeps no history across
 * sessions. "New chat" works the same way: a new sessionId means the assistant has no access to the
 * old conversation, and the backend lets the old one expire.
 */
export function useChat(): UseChat {
  const [sessionId, setSessionId] = useState<string>(newId)
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [status, setStatus] = useState<ChatStatus>('idle')
  const [streaming, setStreaming] = useState(false)
  const [draft, setDraftState] = useState('')
  const [hint, setHint] = useState('')
  // A ref guards against a second send before React has re-rendered with status === 'loading'.
  const pending = useRef(false)
  // Bumped by "New chat". A reply that belongs to an older conversation is ignored.
  const conversation = useRef(0)

  const setDraft = useCallback((value: string) => {
    setDraftState(value)
    setHint('')
  }, [])

  const send = useCallback(async () => {
    if (pending.current) return

    const text = draft.trim()
    if (text.length === 0) {
      setHint('Please type a question.')
      return
    }
    if (text.length > MAX_MESSAGE_LENGTH) {
      setHint(`Your message is too long. Please shorten it to ${MAX_MESSAGE_LENGTH} characters or fewer.`)
      return
    }

    const turn = conversation.current
    pending.current = true
    setHint('')
    setDraftState('')
    setStatus('loading')
    setMessages((prev) => [...prev, { id: newId(), role: 'user', text }])

    const assistantId = newId()
    let started = false
    try {
      await streamMessage(sessionId, text, (token) => {
        if (turn !== conversation.current) return
        if (!started) {
          started = true
          setStreaming(true)
          setMessages((prev) => [...prev, { id: assistantId, role: 'assistant', text: token }])
        } else {
          setMessages((prev) =>
            prev.map((m) => (m.id === assistantId ? { ...m, text: m.text + token } : m)),
          )
        }
      })
      if (turn !== conversation.current) return
      setStreaming(false)
      setStatus('idle')
    } catch (error) {
      if (turn !== conversation.current) return
      const friendly = error instanceof ApiError ? error.message : GENERIC_ERROR
      // A partial reply is never left on screen as if it were complete.
      setMessages((prev) => [
        ...prev.filter((m) => m.id !== assistantId),
        { id: newId(), role: 'error', text: friendly },
      ])
      // Put the customer's text back so it can be sent again without retyping.
      setDraftState(text)
      setStreaming(false)
      setStatus('error')
    } finally {
      // Only the current conversation owns the pending flag; a stale reply must not clear it.
      if (turn === conversation.current) pending.current = false
    }
  }, [draft, sessionId])

  const startNewChat = useCallback(() => {
    conversation.current += 1
    pending.current = false
    setSessionId(newId())
    setMessages([])
    setDraftState('')
    setHint('')
    setStreaming(false)
    setStatus('idle')
  }, [])

  return { messages, status, streaming, draft, hint, setDraft, send, startNewChat }
}
