import { useEffect, useState } from 'react'
import { Navigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext.jsx'
import { getJson } from '../api.js'
import AdminUsers from '../components/AdminUsers.jsx'

const when = (t) => (t ? new Date(t).toLocaleTimeString() : 'not yet')

export default function AdminPage() {
  const { user, ready } = useAuth()
  const [status, setStatus] = useState(null)
  const [archive, setArchive] = useState(null)
  const [error, setError] = useState(null)

  useEffect(() => {
    if (!user?.admin) return
    const load = () => {
      getJson('/api/feed/status').then(setStatus).catch((e) => setError(e.message))
      getJson('/api/feed/history').then(setArchive).catch(() => {})
    }
    load()
    const t = setInterval(load, 5000)
    return () => clearInterval(t)
  }, [user])

  if (!ready) return <p className="panel on" role="status">Loading…</p>
  // The server checks the admin role on every request too, so this redirect is only for convenience.
  if (!user?.admin) return <Navigate to="/" replace />

  return (
    <section className="admin-page">
      <h1>Admin</h1>
      <AdminUsers />
      <h2 className="gap">Live feed status</h2>
      {error && <p className="banner err" role="alert">{error}</p>}
      {!status && !error && <p className="panel on" role="status">Loading…</p>}
      {status && (
        <div className="card-flat">
          <dl className="details">
            <div><dt>Provider token set</dt><dd>{status.configured ? 'Yes' : 'No'}</dd></div>
            <div><dt>Live matches</dt><dd>{status.liveMatches}</dd></div>
            <div><dt>API calls since start</dt><dd>{status.apiCalls}</dd></div>
            <div><dt>Last match list refresh</dt><dd>{when(status.lastMatchesPoll)}</dd></div>
            <div><dt>Last ball refresh</dt><dd>{when(status.lastBallsPoll)}</dd></div>
            <div><dt>Last error</dt><dd>{status.lastError || 'none'}</dd></div>
            {archive && <div><dt>Archive</dt><dd>Last sync {when(archive.lastSync)}, saved {archive.lastSavedInRound} in the last round, looking back {archive.windowDays} days{archive.lastError ? `, error: ${archive.lastError}` : ''}</dd></div>}
          </dl>
        </div>
      )}
    </section>
  )
}
