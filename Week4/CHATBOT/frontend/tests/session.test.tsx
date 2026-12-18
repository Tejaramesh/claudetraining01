import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ChatWindow from '../src/components/ChatWindow'
import { bodyOf, streamed } from './helpers'

async function ask(user: ReturnType<typeof userEvent.setup>, text: string, reply: string) {
  await user.type(screen.getByRole('textbox'), text)
  await user.click(screen.getByRole('button', { name: /send/i }))
  await screen.findByText(reply)
}

function sessionIdOf(call: unknown[]): string {
  return bodyOf(call).sessionId
}

describe('sessionId handling (US2)', () => {
  const fetchMock = vi.fn()

  beforeEach(() => {
    vi.stubGlobal('fetch', fetchMock)
  })

  afterEach(() => {
    fetchMock.mockReset()
    vi.unstubAllGlobals()
  })

  it('sends the same sessionId on every request within one mounted chat', async () => {
    fetchMock.mockResolvedValueOnce(streamed(['first'])).mockResolvedValueOnce(streamed(['second']))
    const user = userEvent.setup()
    render(<ChatWindow />)

    await ask(user, 'one', 'first')
    await ask(user, 'two', 'second')

    expect(sessionIdOf(fetchMock.mock.calls[0])).toBe(sessionIdOf(fetchMock.mock.calls[1]))
  })

  it('uses a different sessionId after a fresh mount (a reload)', async () => {
    // A fresh Response per call: a body can only be read once.
    fetchMock.mockImplementation(() => Promise.resolve(streamed(['hi'])))
    const user = userEvent.setup()

    const first = render(<ChatWindow />)
    await ask(user, 'hello', 'hi')
    first.unmount()

    render(<ChatWindow />)
    await user.type(screen.getByRole('textbox'), 'hello again')
    await user.click(screen.getByRole('button', { name: /send/i }))
    await screen.findAllByText('hi')

    expect(sessionIdOf(fetchMock.mock.calls[0])).not.toBe(sessionIdOf(fetchMock.mock.calls[1]))
  })

  it('never writes the sessionId to browser storage', async () => {
    fetchMock.mockResolvedValueOnce(streamed(['stored?']))
    const local = vi.spyOn(Storage.prototype, 'setItem')
    const user = userEvent.setup()
    render(<ChatWindow />)

    await ask(user, 'hello', 'stored?')

    expect(local).not.toHaveBeenCalled()
    expect(window.localStorage.length).toBe(0)
    expect(window.sessionStorage.length).toBe(0)
    local.mockRestore()
  })
})
