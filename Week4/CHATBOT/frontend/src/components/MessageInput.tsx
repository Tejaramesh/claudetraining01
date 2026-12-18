import type { KeyboardEvent } from 'react'
import { MAX_MESSAGE_LENGTH } from '../config'

interface Props {
  draft: string
  hint: string
  loading: boolean
  onChange: (value: string) => void
  onSend: () => void
}

export default function MessageInput({ draft, hint, loading, onChange, onSend }: Props) {
  function handleKeyDown(event: KeyboardEvent<HTMLTextAreaElement>) {
    // Enter sends, Shift+Enter inserts a new line. Nothing is sent while a reply is pending.
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault()
      if (!loading) onSend()
    }
  }

  const over = draft.length > MAX_MESSAGE_LENGTH

  return (
    <div className="message-input">
      <textarea
        aria-label="Your message"
        placeholder="Ask a question about Caramel AI inferencing"
        rows={3}
        value={draft}
        onChange={(event) => onChange(event.target.value)}
        onKeyDown={handleKeyDown}
      />
      <div className="message-input__row">
        <span
          className={`message-input__hint${hint ? ' message-input__hint--visible' : ''}`}
          role={hint ? 'alert' : undefined}
        >
          {hint}
        </span>
        <span className={`message-input__counter${over ? ' message-input__counter--over' : ''}`}>
          {draft.length}/{MAX_MESSAGE_LENGTH}
        </span>
        <button type="button" onClick={onSend} disabled={loading}>
          Send
        </button>
      </div>
    </div>
  )
}
