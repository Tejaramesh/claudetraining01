import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ChatWindow from '../src/components/ChatWindow'
import { bodyOf, streamed } from './helpers'

function sessionIdOf(call: unknown[]): string {
  return bodyOf(call).sessionId
}

describe('new chat (US7)', () => {
  const fetchMock = vi.fn()

  beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    fetchMock.mockReset()
    vi.unstubAllGlobals()
  })

  it('is only offered once there is a conversation', async () => {
    fetchMock.mockImplementation(() => Promise.resolve(streamed(['hi'])))
    const user = userEvent.setup()
    render(<ChatWindow />)

    expect(screen.queryByRole('button', { name: /new chat/i })).not.toBeInTheDocument()

    await user.type(screen.getByRole('textbox'), 'hello')
    await user.click(screen.getByRole('button', { name: /send/i }))
    await screen.findByText('hi')

    expect(screen.getByRole('button', { name: /new chat/i })).toBeInTheDocument()
  })

  it('clears the messages and the draft, and the next request uses a different sessionId', async () => {
    fetchMock.mockImplementation(() => Promise.resolve(streamed(['answer'])))
    const user = userEvent.setup()
    render(<ChatWindow />)

    await user.type(screen.getByRole('textbox'), 'first topic')
    await user.click(screen.getByRole('button', { name: /send/i }))
    await screen.findByText('answer')
    await user.type(screen.getByRole('textbox'), 'half typed')

    await user.click(screen.getByRole('button', { name: /new chat/i }))

    expect(screen.queryAllByTestId('message')).toHaveLength(0)
    expect(screen.getByRole('textbox')).toHaveValue('')
    expect(screen.queryByRole('status')).not.toBeInTheDocument()

    await user.type(screen.getByRole('textbox'), 'second topic')
    await user.click(screen.getByRole('button', { name: /send/i }))
    await screen.findByText('answer')

    expect(fetchMock).toHaveBeenCalledTimes(2)
    expect(sessionIdOf(fetchMock.mock.calls[0])).not.toBe(sessionIdOf(fetchMock.mock.calls[1]))
  })

  it('ignores a reply that arrives after New chat was clicked', async () => {
    let resolveFetch: (r: Response) => void = () => {}
    fetchMock.mockReturnValueOnce(new Promise<Response>((res) => (resolveFetch = res)))
    const user = userEvent.setup()
    render(<ChatWindow />)

    await user.type(screen.getByRole('textbox'), 'slow question')
    await user.click(screen.getByRole('button', { name: /send/i }))
    await screen.findByRole('status')

    await user.click(screen.getByRole('button', { name: /new chat/i }))
    expect(screen.queryByRole('status')).not.toBeInTheDocument()

    resolveFetch(streamed(['late reply from the old chat']))
    await waitFor(() => expect(fetchMock).toHaveBeenCalledTimes(1))
    await new Promise((resolve) => setTimeout(resolve, 50))

    expect(screen.queryByText('late reply from the old chat')).not.toBeInTheDocument()
    expect(screen.queryAllByTestId('message')).toHaveLength(0)
    // and the new chat can be used straight away
    expect(screen.getByRole('button', { name: /send/i })).toBeEnabled()
  })
})
