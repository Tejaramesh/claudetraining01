import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ChatWindow from '../src/components/ChatWindow'
import { bodyOf, streamed } from './helpers'

describe('ChatWindow (US1)', () => {
  const fetchMock = vi.fn()

  beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    fetchMock.mockReset()
    vi.unstubAllGlobals()
  })

  it('shows a loading indicator until the reply arrives, then the reply after the question', async () => {
    let resolveFetch: (r: Response) => void = () => {}
    fetchMock.mockReturnValueOnce(new Promise<Response>((res) => (resolveFetch = res)))
    const user = userEvent.setup()
    render(<ChatWindow />)

    await user.type(screen.getByRole('textbox'), 'What does a 429 mean?')
    await user.click(screen.getByRole('button', { name: /send/i }))

    expect(await screen.findByRole('status')).toBeInTheDocument()
    expect(screen.getByText('What does a 429 mean?')).toBeInTheDocument()

    resolveFetch(streamed(['You are being rate limited.']))

    expect(await screen.findByText('You are being rate limited.')).toBeInTheDocument()
    expect(screen.queryByRole('status')).not.toBeInTheDocument()

    const texts = screen.getAllByTestId('message').map((el) => el.textContent)
    expect(texts).toEqual(['What does a 429 mean?', 'You are being rate limited.'])
  })

  it('posts the sessionId and the message to the streaming endpoint', async () => {
    fetchMock.mockResolvedValueOnce(streamed(['ok']))
    const user = userEvent.setup()
    render(<ChatWindow />)

    await user.type(screen.getByRole('textbox'), 'hello')
    await user.click(screen.getByRole('button', { name: /send/i }))
    await screen.findByText('ok')

    expect(fetchMock).toHaveBeenCalledTimes(1)
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(url).toBe('/api/chat/stream')
    const sent = bodyOf([url, init])
    expect(sent.message).toBe('hello')
    expect(sent.sessionId).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/)
  })

  it('does not send an empty or whitespace-only draft and prompts for a question', async () => {
    const user = userEvent.setup()
    render(<ChatWindow />)

    await user.type(screen.getByRole('textbox'), '   ')
    await user.click(screen.getByRole('button', { name: /send/i }))

    expect(fetchMock).not.toHaveBeenCalled()
    expect(screen.getByText(/please type a question/i)).toBeInTheDocument()
  })

  it('disables sending while a reply is pending', async () => {
    fetchMock.mockReturnValueOnce(new Promise<Response>(() => {}))
    const user = userEvent.setup()
    render(<ChatWindow />)

    await user.type(screen.getByRole('textbox'), 'first')
    await user.click(screen.getByRole('button', { name: /send/i }))

    await waitFor(() => expect(screen.getByRole('button', { name: /send/i })).toBeDisabled())
    await user.type(screen.getByRole('textbox'), 'second')
    await user.keyboard('{Enter}')
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })
})
