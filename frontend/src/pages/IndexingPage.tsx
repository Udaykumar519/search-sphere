import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { ApiError, request } from '../api'

interface IndexingStatus {
  unpublished: number
  oldestUnpublishedSeconds: number
  consumerLag: number | null // null: Kafka cannot be reached
  consumerError: string | null
  deadLetterCount: number
  deadLetters: { id: number; productId: number | null; payload: string; error: string | null; failedAt: string }[]
}

interface CheckResult {
  missing: number
  outdated: number
  removed: number
}

const REFRESH_MS = 2000

const messageOf = (cause: unknown) => (cause instanceof ApiError ? cause.message : 'Something went wrong')

export function IndexingPage() {
  const [status, setStatus] = useState<IndexingStatus>()
  const [error, setError] = useState<string>()
  const [result, setResult] = useState<string>()
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    let stopped = false
    let timer: ReturnType<typeof setTimeout>
    const refresh = async () => {
      try {
        const next = await request<IndexingStatus>('/api/admin/indexing')
        if (stopped) return
        setStatus(next)
        setError(undefined)
      } catch (cause) {
        if (stopped) return
        setError(messageOf(cause))
      }
      timer = setTimeout(refresh, REFRESH_MS)
    }
    refresh()
    return () => {
      stopped = true
      clearTimeout(timer)
    }
  }, [])

  async function run<T>(path: string, describe: (answer: T) => string, method = 'POST') {
    setBusy(true)
    setResult(undefined)
    try {
      setResult(describe(await request<T>(path, { method })))
    } catch (cause) {
      setResult(messageOf(cause))
    }
    setBusy(false)
  }

  return (
    <>
      <h1>Search indexing</h1>
      <p>Each product change is saved, published to Kafka, and then copied to the search index by a consumer.</p>
      {error && <p role="alert" className="error">{error}</p>}
      {!status && !error && <p>Loading status…</p>}
      {status && (
        <dl className="stats">
          <div>
            <dt>Not published yet</dt>
            <dd>{status.unpublished}</dd>
            {status.unpublished > 0 && <dd className="note">oldest: {status.oldestUnpublishedSeconds} s</dd>}
          </div>
          <div><dt>Not indexed yet (consumer lag)</dt><dd>{status.consumerLag ?? '–'}</dd></div>
          <div><dt>Dead letters</dt><dd>{status.deadLetterCount}</dd></div>
        </dl>
      )}
      {status?.consumerLag === null && (
        <p role="alert" className="error">Kafka cannot be reached. Changes are kept and published when it is back.</p>
      )}
      {status?.consumerError && (
        <p role="alert" className="error">The consumer is having trouble: {status.consumerError}</p>
      )}

      <div className="actions">
        <button type="button" disabled={busy}
          onClick={() => run<CheckResult>('/api/admin/reconcile', (check) =>
            `Check finished: ${check.missing} missing, ${check.outdated} outdated, ${check.removed} removed.`)}>
          Check index
        </button>
        <button type="button" className="secondary" disabled={busy || !status?.deadLetterCount}
          onClick={() => run<{ retried: number }>('/api/admin/dead-letters/retry', (answer) =>
            `${answer.retried} products will be indexed again.`)}>
          Retry dead letters
        </button>
        <button type="button" className="secondary" disabled={busy}
          onClick={() => run<{ indexed: number }>('/api/admin/reindex', (answer) =>
            `Rebuilt the index with ${answer.indexed} products.`)}>
          Rebuild index
        </button>
      </div>
      <p role="status">{busy ? 'Working…' : result}</p>

      {status && status.deadLetters.length > 0 && (
        <div className="table-scroll">
          <table>
            <caption>Messages the consumer gave up on</caption>
            <thead>
              <tr><th>Product</th><th>Failed at</th><th>Error</th><th>Message</th><th></th></tr>
            </thead>
            <tbody>
              {status.deadLetters.map((letter) => (
                <tr key={letter.id}>
                  <td>
                    {letter.productId === null
                      ? 'Unknown' : <Link to={`/products/${letter.productId}`}>{letter.productId}</Link>}
                  </td>
                  <td>{new Date(letter.failedAt).toLocaleString()}</td>
                  <td>{letter.error}</td>
                  <td><code>{letter.payload}</code></td>
                  <td>
                    <button type="button" className="secondary" disabled={busy}
                      onClick={() => run(`/api/admin/dead-letters/${letter.id}`, () => 'Message discarded.', 'DELETE')}>
                      Discard
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  )
}
