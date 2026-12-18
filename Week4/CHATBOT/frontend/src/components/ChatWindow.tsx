import { useChat } from '../hooks/useChat'
import MessageInput from './MessageInput'
import MessageList from './MessageList'

export default function ChatWindow() {
  const { messages, status, streaming, draft, hint, setDraft, send, startNewChat } = useChat()
  const loading = status === 'loading'

  return (
    <section className="chat-window" aria-label="Caramel AI support chat">
      <header className="chat-window__header">
        <h1>Caramel AI Support</h1>
        {messages.length > 0 && (
          <button type="button" className="chat-window__new" onClick={startNewChat}>
            New chat
          </button>
        )}
      </header>

      <MessageList messages={messages} />

      {loading && !streaming && (
        <div className="loading" role="status">
          Assistant is typing…
        </div>
      )}

      <MessageInput
        draft={draft}
        hint={hint}
        loading={loading}
        onChange={setDraft}
        onSend={send}
      />
    </section>
  )
}
