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
    <section>
      <AdminUsers />
      <h2>Admin: live feed status</h2>
      <div className="panel on">
        {error && <p className="err" role="alert">{error}</p>}
        {!status && !error && <p role="status">Loading…</p>}
        {status && (
          <ul>
            <li><b>Provider token set:</b> {status.configured ? 'yes' : 'no'}</li>
            <li><b>Live matches:</b> {status.liveMatches}</li>
            <li><b>API calls since start:</b> {status.apiCalls}</li>
            <li><b>Last match list refresh:</b> {when(status.lastMatchesPoll)}</li>
            <li><b>Last ball refresh:</b> {when(status.lastBallsPoll)}</li>
            <li><b>Last error:</b> {status.lastError || 'none'}</li>
            {archive && <li><b>Archive:</b> last sync {when(archive.lastSync)}, saved {archive.lastSavedInRound} in the last round, looking back {archive.windowDays} days{archive.lastError ? `, error: ${archive.lastError}` : ''}</li>}
          </ul>
        )}
      </div>
    </section>
  )
}
