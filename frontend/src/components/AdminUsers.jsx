import { useEffect, useState } from 'react'
import { getJson, putJson } from '../api.js'

const FILTERS = {
  Registered: () => true,
  Online: (u) => u.online,
  Offline: (u) => !u.online && !u.blocked,
  Blocked: (u) => u.blocked,
}

export default function AdminUsers() {
  const [users, setUsers] = useState(null)
  const [filter, setFilter] = useState('Registered')
  const [error, setError] = useState('')

  const load = () =>
    getJson('/api/admin/users').then((u) => (setUsers(u), setError(''))).catch((e) => setError(e.message))

  useEffect(() => {
    load()
    const t = setInterval(load, 10000)
    return () => clearInterval(t)
  }, [])

  const setBlocked = async (uid, blocked) => {
    try {
      setUsers(await putJson(`/api/admin/users/${uid}/blocked`, { blocked }))
      setError('')
    } catch (e) {
      setError(e.message)
    }
  }

  return (
    <>
      <h2>Admin: users</h2>
      <div className="panel on">
        {error && <p className="err" role="alert">{error}</p>}
        {!users && !error && <p role="status">Loading…</p>}
        {users && (
          <>
            <div className="row">
              {Object.entries(FILTERS).map(([label, test]) => (
                <button key={label} className={filter === label ? 'go' : ''} onClick={() => setFilter(label)}>
                  {label} ({users.filter(test).length})
                </button>
              ))}
            </div>
            <div className="tablewrap">
              <table className="sc admin">
                <thead>
                  <tr><th>UID</th><th>Username</th><th>Email</th><th>Status</th><th>Action</th></tr>
                </thead>
                <tbody>
                  {users.filter(FILTERS[filter]).map((u) => (
                    <tr key={u.uid}>
                      <td>{u.uid}</td>
                      <td>{u.username}{u.role === 'admin' && ' (admin)'}</td>
                      <td>{u.email}{!u.verified && <span className="mute"> (unverified)</span>}</td>
                      <td>{u.blocked ? 'Blocked' : u.online ? 'Online' : 'Offline'}</td>
                      <td>
                        {u.role !== 'admin' && (
                          <button onClick={() => setBlocked(u.uid, !u.blocked)}>{u.blocked ? 'Unblock' : 'Block'}</button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        )}
      </div>
    </>
  )
}
