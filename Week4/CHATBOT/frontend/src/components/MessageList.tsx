import type { ChatMessage } from '../types'

interface Props {
  messages: ChatMessage[]
}

export default function MessageList({ messages }: Props) {
  return (
    <div className="message-list" aria-live="polite" aria-label="Conversation">
      {messages.map((message) => (
        <div
          key={message.id}
          data-testid="message"
          className={`message message--${message.role}`}
          role={message.role === 'error' ? 'alert' : undefined}
        >
          {message.text}
        </div>
      ))}
    </div>
  )
}
