import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { ApiError, request } from '../api'

interface IndexingStatus {
  waiting: number
  failed: number
  oldestWaitingSeconds: number
  problems: { productId: number; attempts: number; failed: boolean; lastError: string; requestedAt: string }[]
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

  async function run<T>(path: string, describe: (answer: T) => string) {
    setBusy(true)
    setResult(undefined)
    try {
      setResult(describe(await request<T>(path, { method: 'POST' })))
    } catch (cause) {
      setResult(messageOf(cause))
    }
    setBusy(false)
  }

  return (
    <>
      <h1>Search indexing</h1>
      <p>Product changes are saved first, then copied to the search index in the background.</p>
      {error && <p role="alert" className="error">{error}</p>}
      {!status && !error && <p>Loading status…</p>}
      {status && (
        <dl className="stats">
          <div><dt>Waiting</dt><dd>{status.waiting}</dd></div>
          <div><dt>Longest wait</dt><dd>{status.oldestWaitingSeconds} s</dd></div>
          <div><dt>Failed</dt><dd>{status.failed}</dd></div>
        </dl>
      )}

      <div className="actions">
        <button type="button" disabled={busy}
          onClick={() => run<CheckResult>('/api/admin/reconcile', (check) =>
            `Check finished: ${check.missing} missing, ${check.outdated} outdated, ${check.removed} removed.`)}>
          Check index
        </button>
        <button type="button" className="secondary" disabled={busy || !status?.failed}
          onClick={() => run<{ retried: number }>('/api/admin/indexing/retry', (answer) =>
            `${answer.retried} failed updates will be tried again.`)}>
          Retry failed
        </button>
        <button type="button" className="secondary" disabled={busy}
          onClick={() => run<{ indexed: number }>('/api/admin/reindex', (answer) =>
            `Rebuilt the index with ${answer.indexed} products.`)}>
          Rebuild index
        </button>
      </div>
      <p role="status">{busy ? 'Working…' : result}</p>

      {status && status.problems.length > 0 && (
        <div className="table-scroll">
          <table>
            <caption>Updates with problems</caption>
            <thead>
              <tr><th>Product</th><th>State</th><th>Rejected</th><th>Changed at</th><th>Last error</th></tr>
            </thead>
            <tbody>
              {status.problems.map((problem) => (
                <tr key={problem.productId}>
                  <td><Link to={`/products/${problem.productId}`}>{problem.productId}</Link></td>
                  <td>{problem.failed ? 'Failed' : 'Will retry'}</td>
                  <td>{problem.attempts} times</td>
                  <td>{new Date(problem.requestedAt).toLocaleString()}</td>
                  <td>{problem.lastError}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  )
}
