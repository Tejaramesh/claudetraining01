/** Test helpers: responses shaped like the backend's, for a mocked fetch. */

const encoder = new TextEncoder()

export function sseText(tokens: string[], terminal: 'done' | 'none' = 'done'): string {
  const events = tokens.map((text) => `event:token\ndata:${JSON.stringify({ text })}\n\n`)
  if (terminal === 'done') events.push('event:done\ndata:{}\n\n')
  return events.join('')
}

/** A streamed reply: token events then `done`. A fresh Response per call (a body is read once). */
export function streamed(tokens: string[], terminal: 'done' | 'none' = 'done'): Response {
  return new Response(sseText(tokens, terminal), {
    status: 200,
    headers: { 'Content-Type': 'text/event-stream' },
  })
}

/** A stream that delivers some tokens and then the server's `error` event. */
export function streamedThenError(tokens: string[], detail: string, code = 'UNAVAILABLE'): Response {
  const body =
    sseText(tokens, 'none') +
    `event:error\ndata:${JSON.stringify({ status: 503, code, detail })}\n\n`
  return new Response(body, { status: 200, headers: { 'Content-Type': 'text/event-stream' } })
}

/** A refused request: application/problem+json with the backend's friendly detail. */
export function problem(status: number, code: string, detail: string): Response {
  return new Response(JSON.stringify({ status, title: 'x', detail, code }), {
    status,
    headers: { 'Content-Type': 'application/problem+json' },
  })
}

/** A stream built from raw byte chunks, to test events split at awkward places. */
export function chunkedStream(chunks: string[]): ReadableStream<Uint8Array> {
  return new ReadableStream<Uint8Array>({
    start(controller) {
      for (const chunk of chunks) controller.enqueue(encoder.encode(chunk))
      controller.close()
    },
  })
}

export function bodyOf(call: unknown[]): { sessionId: string; message: string } {
  return JSON.parse((call[1] as RequestInit).body as string)
}
