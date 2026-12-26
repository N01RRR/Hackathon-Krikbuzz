import { useEffect, useRef, useState } from 'react'
import { postJson } from '../api.js'
import Avatar from './Avatar.jsx'
import { useAuth } from '../context/AuthContext.jsx'

// Messages arrive over the match WebSocket. The server enforces the rate limit (429) and moderation (422).
export default function ChatPanel({ matchId, messages, active }) {
  const { requireLogin } = useAuth()
  const [text, setText] = useState('')
  const [err, setErr] = useState('')
  const [busy, setBusy] = useState(false)
  const listRef = useRef(null)

  useEffect(() => {
    if (listRef.current) listRef.current.scrollTop = listRef.current.scrollHeight
  }, [messages, active]) // a hidden list cannot scroll, so scroll again when the tab opens

  const submit = async (e) => {
    e.preventDefault()
    const v = text.trim()
    if (!v || busy || requireLogin()) return
    setBusy(true)
    setErr('')
    try {
      await postJson('/api/chat', { matchId, text: v })
      setText('')
    } catch (error) {
      setErr(error.status === 401 ? 'Please log in again to chat.' : error.message)
    }
    setBusy(false)
  }

  return (
    <div className={`panel${active ? ' on' : ''}`}>
      <h2>Match chat</h2>
      <ul className="scroll chat" ref={listRef} aria-live="polite">
        {messages.length === 0 && <li className="mute">No messages yet. Say hello.</li>}
        {messages.map((m) => (
          <li key={m.id}>
            <Avatar uid={m.uid} version={m.avatar} name={m.name} />
            <div><b>{m.name}</b> {m.uid && <span className="mute">#{m.uid}</span>} <span className="msg">{m.text}</span></div>
          </li>
        ))}
      </ul>
      <form className="row" onSubmit={submit}>
        <input aria-label="Chat message" placeholder="Say something" maxLength={200} value={text} onChange={(e) => setText(e.target.value)} />
        <button className="go" disabled={busy}>Send</button>
      </form>
      {err && <p className="err" role="alert">{err}</p>}
      <p className="mute">5 messages per 10 seconds. Abusive messages are blocked.</p>
    </div>
  )
}
