import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { deleteJson, getJson, putJson } from '../api.js'
import { useAuth } from '../context/AuthContext.jsx'
import Avatar from '../components/Avatar.jsx'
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
    <section className="centre">
      <h2>Your profile</h2>
      <div className="panel on">
        <div className="row">
          <Avatar big uid={profile.uid} version={profile.avatar} name={profile.username} />
          <div>
            <label>Change picture <input type="file" accept="image/jpeg,image/png,image/webp" onChange={pick} disabled={busy} /></label>
            {profile.avatar && (
              <button disabled={busy} onClick={() => save(() => deleteJson('/api/profile/avatar'), 'Picture removed.')}>Remove picture</button>
            )}
            <div className="mute">Cropped to a square and shrunk to 128×128, at most 20 KB.</div>
          </div>
        </div>
        <p><b>Player ID (UID):</b> {profile.uid} <span className="mute">(permanent)</span></p>
        <p><b>Name:</b> {profile.name}</p>
        <p><b>Email:</b> {profile.email} <span className="mute">(only you can see this)</span></p>
        <p><b>Role:</b> {profile.role}</p>
        <form
          className="row"
          onSubmit={(e) => {
            e.preventDefault()
            save(() => putJson('/api/profile', { username }), 'Username saved.')
          }}
        >
          <label>Username <input value={username} maxLength={20} onChange={(e) => setUsername(e.target.value)} /></label>
          <button className="go" disabled={busy || username.trim() === profile.username}>Save</button>
        </form>
        {note.text && <p className={note.error ? 'err' : 'mute'} role="status">{note.text}</p>}
        <div className="row">
          <button onClick={signOut}>Sign out</button>
          {profile.role !== 'admin' && !confirming && <button onClick={() => setConfirming(true)}>Delete account</button>}
        </div>
        {confirming && (
          <form className="row" onSubmit={remove}>
            <p className="err">This permanently deletes your profile, picture, predictions and points. Your UID stays reserved for this email.</p>
            <label>Password <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} required /></label>
            <button disabled={busy}>Delete for good</button>
            <button type="button" onClick={() => { setConfirming(false); setPassword('') }}>Cancel</button>
          </form>
        )}
      </div>
    </section>
  )
}
