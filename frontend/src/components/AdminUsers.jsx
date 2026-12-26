import { useEffect, useState } from 'react'
import { getJson, putJson } from '../api.js'
import Avatar from './Avatar.jsx'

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
  const [query, setQuery] = useState('')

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

  const needle = query.trim().toLowerCase()
  const shown = (users || []).filter(FILTERS[filter])
    .filter((u) => !needle || `${u.uid} ${u.username} ${u.email}`.toLowerCase().includes(needle))

  return (
    <>
      <h2>Users</h2>
      {error && <p className="banner err" role="alert">{error}</p>}
      {!users && !error && <p className="panel on" role="status">Loading…</p>}
      {users && (
        <div className="card-flat">
          <div className="toolbar">
            <div className="seg" role="group" aria-label="Filter users">
              {Object.entries(FILTERS).map(([label, test]) => (
                <button key={label} aria-pressed={filter === label} onClick={() => setFilter(label)}>
                  {label} <b>{users.filter(test).length}</b>
                </button>
              ))}
            </div>
            <input type="search" aria-label="Search users" placeholder="Search name, email or UID" value={query} onChange={(e) => setQuery(e.target.value)} />
          </div>
          <div className="tablewrap">
            <table className="users">
              <thead>
                <tr><th scope="col">UID</th><th scope="col">User</th><th scope="col">Email</th><th scope="col">Status</th><th scope="col">Action</th></tr>
              </thead>
              <tbody>
                {shown.map((u) => {
                  const state = u.blocked ? 'Blocked' : u.online ? 'Online' : 'Offline'
                  return (
                    <tr key={u.uid}>
                      <td data-label="UID">{u.uid}</td>
                      <td data-label="User">
                        <span className="person">
                          <Avatar uid={u.uid} version={u.avatar} name={u.username} />
                          <b>{u.username}</b>
                          {u.role === 'admin' && <span className="pill">Admin</span>}
                        </span>
                      </td>
                      <td data-label="Email"><span>{u.email}{!u.verified && <span className="mute"> (unverified)</span>}</span></td>
                      <td data-label="Status"><span className={`status ${state.toLowerCase()}`}>{state}</span></td>
                      <td data-label="Action">
                        {u.role !== 'admin'
                          ? <button className={u.blocked ? 'unblock' : 'danger'} aria-label={`${u.blocked ? 'Unblock' : 'Block'} ${u.username}`} onClick={() => setBlocked(u.uid, !u.blocked)}>{u.blocked ? 'Unblock' : 'Block'}</button>
                          : <span className="mute">Protected</span>}
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
          {shown.length === 0 && <p className="mute empty" role="status">No users match.</p>}
        </div>
      )}
    </>
  )
}
