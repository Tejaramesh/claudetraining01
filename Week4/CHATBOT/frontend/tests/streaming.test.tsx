import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { readSse } from '../src/api/sse'
import type { SseEvent } from '../src/api/sse'
import ChatWindow from '../src/components/ChatWindow'
import { chunkedStream, streamed, streamedThenError } from './helpers'

async function collect(chunks: string[]): Promise<SseEvent[]> {
  const events: SseEvent[] = []
  for await (const event of readSse(chunkedStream(chunks))) events.push(event)
  return events
}

describe('SSE parser (US6)', () => {
  it('parses events delivered whole', async () => {
    const events = await collect(['event:token\ndata:{"text":"a"}\n\nevent:done\ndata:{}\n\n'])
    expect(events).toEqual([
      { event: 'token', data: '{"text":"a"}' },
      { event: 'done', data: '{}' },
    ])
  })

  it('reassembles an event that is split in the middle of a field, a value and the blank line', async () => {
    const events = await collect(['eve', 'nt:tok', 'en\ndata:{"te', 'xt":"hello"}\n', '\nevent:done\nda', 'ta:{}\n\n'])
    expect(events).toEqual([
      { event: 'token', data: '{"text":"hello"}' },
      { event: 'done', data: '{}' },
    ])
  })

  it('handles CRLF line endings, even when the CR and LF arrive in separate chunks', async () => {
    const events = await collect(['event:token\r', '\ndata:{"text":"x"}\r\n\r', '\n'])
    expect(events).toEqual([{ event: 'token', data: '{"text":"x"}' }])
  })

  it('ignores comments and tolerates a space after the colon', async () => {
    const events = await collect([': keep-alive\n\nevent: token\ndata: {"text":"y"}\n\n'])
    expect(events).toEqual([{ event: 'token', data: '{"text":"y"}' }])
  })

  it('does not break a multi-byte character that is split across chunks', async () => {
    const bytes = new TextEncoder().encode('event:token\ndata:{"text":"héllo"}\n\n')
    const cut = bytes.indexOf(0xc3) + 1 // between the two bytes of "é"
    const stream = new ReadableStream<Uint8Array>({
      start(controller) {
        controller.enqueue(bytes.slice(0, cut))
        controller.enqueue(bytes.slice(cut))
        controller.close()
      },
    })
    const events: SseEvent[] = []
    for await (const event of readSse(stream)) events.push(event)
    expect(events).toEqual([{ event: 'token', data: '{"text":"héllo"}' }])
  })
})

describe('streamed replies in the chat window (US6)', () => {
  const fetchMock = vi.fn()

  beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    fetchMock.mockReset()
    vi.unstubAllGlobals()
  })

  async function ask(text: string) {
    const user = userEvent.setup()
    render(<ChatWindow />)
    await user.type(screen.getByRole('textbox'), text)
    await user.click(screen.getByRole('button', { name: /send/i }))
    return user
  }

  it('posts to the streaming endpoint', async () => {
    fetchMock.mockImplementation(() => Promise.resolve(streamed(['ok'])))
    await ask('hello')
    await screen.findByText('ok')

    expect(fetchMock.mock.calls[0][0]).toBe('/api/chat/stream')
  })

  it('appends tokens to one assistant message as they arrive, before the reply is complete', async () => {
    const encoder = new TextEncoder()
    let controller!: ReadableStreamDefaultController<Uint8Array>
    const body = new ReadableStream<Uint8Array>({
      start(c) {
        controller = c
      },
    })
    fetchMock.mockResolvedValueOnce(
      new Response(body, { status: 200, headers: { 'Content-Type': 'text/event-stream' } }),
    )
    await ask('tell me about 429')

    expect(await screen.findByRole('status')).toBeInTheDocument()

    controller.enqueue(encoder.encode('event:token\ndata:{"text":"A 429 means "}\n\n'))
    expect(await screen.findByText('A 429 means')).toBeInTheDocument()
    // The first words are visible while the reply is still incomplete; the "typing" indicator is gone.
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: /send/i })).toBeDisabled()

    controller.enqueue(encoder.encode('event:token\ndata:{"text":"slow down."}\n\n'))
    expect(await screen.findByText('A 429 means slow down.')).toBeInTheDocument()
    expect(screen.getAllByTestId('message').filter((el) => el.className.includes('assistant'))).toHaveLength(1)

    controller.enqueue(encoder.encode('event:done\ndata:{}\n\n'))
    controller.close()
    await vi.waitFor(() => expect(screen.getByRole('button', { name: /send/i })).toBeEnabled())
  })

  it('replaces a partial reply with the friendly message when the stream fails midway', async () => {
    fetchMock.mockResolvedValueOnce(
      streamedThenError(['This is only half of an ans'], 'The assistant cannot respond right now. Please try again shortly.'),
    )
    await ask('please help')

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('The assistant cannot respond right now. Please try again shortly.')
    expect(screen.queryByText(/only half of an ans/)).not.toBeInTheDocument()
    expect(screen.queryAllByTestId('message').filter((el) => el.className.includes('assistant'))).toHaveLength(0)
    expect(screen.getByRole('textbox')).toHaveValue('please help')
  })

  it('never presents a cut-off stream as a complete reply', async () => {
    fetchMock.mockResolvedValueOnce(streamed(['Half a sentence and then'], 'none'))
    await ask('hello')

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Something went wrong. Please try again.')
    expect(screen.queryByText(/Half a sentence/)).not.toBeInTheDocument()
  })
})
