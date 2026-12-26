import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { deleteJson, getJson, putJson } from '../api.js'
import { useAuth } from '../context/AuthContext.jsx'
import Avatar from '../components/Avatar.jsx'
import Icon from '../components/Icon.jsx'
import shrinkImage from '../lib/shrinkImage.js'

export default function ProfilePage() {
  const { user, ready, requireLogin, logout, deleteAccount } = useAuth()
  const navigate = useNavigate()
  const [confirming, setConfirming] = useState(false)
  const [password, setPassword] = useState('')
  const [profile, setProfile] = useState(null)
  const [username, setUsername] = useState('')
  const [note, setNote] = useState({ text: '', error: false })
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    setProfile(null)
    setConfirming(false)
    setPassword('')
    setNote({ text: '', error: false })
    if (!user) return
    let active = true
    getJson('/api/profile')
      .then((p) => active && (setProfile(p), setUsername(p.username)))
      .catch((e) => active && setNote({ text: e.message, error: true }))
    return () => {
      active = false
    }
  }, [user?.id])

  const save = async (action, done) => {
    setBusy(true)
    setNote({ text: '', error: false })
    try {
      const p = await action()
      setProfile(p)
      setUsername(p.username)
      setNote({ text: done, error: false })
    } catch (e) {
      setNote({ text: e.message, error: true })
    }
    setBusy(false)
  }

  const pick = (e) => {
    const file = e.target.files[0]
    e.target.value = ''
    if (file) save(async () => putJson('/api/profile/avatar', { image: await shrinkImage(file) }), 'Picture updated.')
  }

  const signOut = () => {
    logout()
    navigate('/')
  }

  const remove = async (e) => {
    e.preventDefault()
    setBusy(true)
    setNote({ text: '', error: false })
    try {
      await deleteAccount(password)
      navigate('/')
    } catch (err) {
      setNote({ text: err.message, error: true })
    }
    setBusy(false)
  }

  if (!ready) return <p className="panel on" role="status">Loading…</p>
  if (!user)
    return <p className="panel on">Log in to see your profile. <button onClick={requireLogin}>Log in</button></p>
  if (!profile) return <p className="panel on" role="status">{note.text || 'Loading profile…'}</p>

  return (
    <section className="centre profile">
      <h1 className="sr">Your profile</h1>
      <div className="card-flat hero">
        <div className="cover" />
        <div className="hero-body">
          <div className="photo">
            <Avatar big uid={profile.uid} version={profile.avatar} name={profile.username} />
            <label className="photo-btn" title="Change picture">
              <Icon name="camera" />
              <span className="sr">Change picture</span>
              <input className="sr" type="file" accept="image/jpeg,image/png,image/webp" onChange={pick} disabled={busy} />
            </label>
          </div>
          <div className="who">
            <h2>{profile.name}</h2>
            <p className="mute">@{profile.username}</p>
            <div className="row">
              <span className="pill">UID {profile.uid}</span>
              <span className="pill role">{profile.role}</span>
            </div>
          </div>
          {profile.avatar && (
            <button className="remove-photo" disabled={busy} onClick={() => save(() => deleteJson('/api/profile/avatar'), 'Picture removed.')}>Remove picture</button>
          )}
        </div>
      </div>

      {note.text && <p className={`banner${note.error ? ' err' : ''}`} role="status">{note.text}</p>}

      <div className="card-flat">
        <h2>Edit profile</h2>
        <form
          onSubmit={(e) => {
            e.preventDefault()
            save(() => putJson('/api/profile', { username }), 'Username saved.')
          }}
        >
          <label className="field">Username
            <span className="inline">
              <input value={username} maxLength={20} onChange={(e) => setUsername(e.target.value)} />
              <button className="go" disabled={busy || username.trim() === profile.username}>Save</button>
            </span>
          </label>
        </form>
        <p className="mute">Your picture is cropped to a square and shrunk to 128×128, at most 20 KB.</p>
      </div>

      <div className="card-flat">
        <h2>Account details</h2>
        <dl className="details">
          <div><dt>Name</dt><dd>{profile.name}</dd></div>
          <div><dt>Email</dt><dd>{profile.email}<span className="mute">Only you can see this</span></dd></div>
          <div><dt>Player ID (UID)</dt><dd>{profile.uid}<span className="mute">Permanent</span></dd></div>
          <div><dt>Role</dt><dd className="role">{profile.role}</dd></div>
        </dl>
      </div>

      <div className="card-flat">
        <h2>Account actions</h2>
        <div className="row between">
          <button onClick={signOut}><Icon name="logout" />Sign out</button>
          {profile.role !== 'admin' && !confirming && <button className="danger" onClick={() => setConfirming(true)}>Delete account</button>}
        </div>
        {confirming && (
          <form className="confirm" onSubmit={remove}>
            <p className="err">This permanently deletes your profile, picture, predictions and points. Your UID stays reserved for this email.</p>
            <label className="field">Password <input type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} required /></label>
            <div className="row">
              <button className="danger" disabled={busy}>Delete for good</button>
              <button type="button" onClick={() => { setConfirming(false); setPassword('') }}>Cancel</button>
            </div>
          </form>
        )}
      </div>
    </section>
  )
}
