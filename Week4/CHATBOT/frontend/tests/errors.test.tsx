import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ChatWindow from '../src/components/ChatWindow'
import { problem, streamed } from './helpers'

const GENERIC = 'Something went wrong. Please try again.'

describe('friendly errors (US5)', () => {
  const fetchMock = vi.fn()

  beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    fetchMock.mockReset()
    vi.unstubAllGlobals()
  })

  async function sendFailing(text: string) {
    const user = userEvent.setup()
    render(<ChatWindow />)
    await user.type(screen.getByRole('textbox'), text)
    await user.click(screen.getByRole('button', { name: /send/i }))
    return user
  }

  it('shows the problem detail as an error message', async () => {
    fetchMock.mockResolvedValueOnce(
      problem(503, 'UNAVAILABLE', 'The assistant cannot respond right now. Please try again shortly.'),
    )
    await sendFailing('hello')

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('The assistant cannot respond right now. Please try again shortly.')
  })

  it('shows a generic friendly message when the failure body is not problem+json', async () => {
    fetchMock.mockResolvedValueOnce(
      new Response('<html>502 Bad Gateway</html>', { status: 502, headers: { 'Content-Type': 'text/html' } }),
    )
    await sendFailing('hello')

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent(GENERIC)
    expect(alert).not.toHaveTextContent('Bad Gateway')
  })

  it('shows a generic friendly message when the network fails', async () => {
    fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'))
    await sendFailing('hello')

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent(GENERIC)
    expect(alert).not.toHaveTextContent('Failed to fetch')
  })

  it('hides the loading indicator, restores the message to the input and allows resending', async () => {
    fetchMock
      .mockResolvedValueOnce(problem(429, 'RATE_LIMITED', 'The assistant is busy right now. Please wait a moment and try again.'))
      .mockResolvedValueOnce(streamed(['Here you go.']))
    const user = await sendFailing('please help')

    await screen.findByRole('alert')
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
    expect(screen.getByRole('textbox')).toHaveValue('please help')

    await user.click(screen.getByRole('button', { name: /send/i }))

    expect(await screen.findByText('Here you go.')).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledTimes(2)
  })
})
