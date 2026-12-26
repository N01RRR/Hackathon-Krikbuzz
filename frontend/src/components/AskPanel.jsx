import { useEffect, useRef, useState } from 'react'
import { postJson } from '../api.js'
import { useAuth } from '../context/AuthContext.jsx'
import Icon from './Icon.jsx'

const CHIPS = [['Score', 'What is the score?'], ['Top scorer', 'Who is the top scorer?'], ['Most wickets', 'Who has taken the most wickets?']]

// The server answers from the match data, for both live and completed matches.
export default function AskPanel({ matchId }) {
  const [open, setOpen] = useState(false)
  const { requireLogin } = useAuth()
  const [chat, setChat] = useState([])
  const [q, setQ] = useState('')
  const [busy, setBusy] = useState(false)

  const listRef = useRef(null)

  useEffect(() => setChat([]), [matchId])
  useEffect(() => {
    if (listRef.current) listRef.current.scrollTop = listRef.current.scrollHeight
  }, [chat, busy, open])

  const ask = async (question) => {
    if (busy || requireLogin()) return false
    setBusy(true)
    setChat((c) => [...c, { me: true, text: question }])
    let text
    try {
      text = (await postJson(`/api/matches/${encodeURIComponent(matchId)}/ask`, { question })).answer
    } catch (e) {
      text = e.status === 401 ? 'Please log in again to ask a question.' : e.message
    }
    setChat((c) => [...c, { text }])
    setBusy(false)
    return true
  }
  const submit = async (e) => {
    e.preventDefault()
    const question = q.trim()
    if (question && !busy && !requireLogin()) {
      setQ('')
      await ask(question)
    }
  }

  return (
    <>
      <div id="ask-panel" className={`assistant${open ? ' open' : ''}`} role="region" aria-label="Match assistant"
        onKeyDown={(e) => e.key === 'Escape' && setOpen(false)}>
        <h2><span className="brand-mark"><Icon name="spark" /></span>Ask Krikbuzz</h2>
        <p className="mute">Answers come only from this match’s data.</p>
        <ul className="answers" ref={listRef} aria-live="polite">
          {chat.map((m, i) => (
            <li key={i} className={m.me ? 'me' : 'bot'}>{m.text}</li>
          ))}
          {busy && <li className="bot mute">Checking the match data…</li>}
        </ul>
        <div className="row chips">
          {CHIPS.map(([label, text]) => (
            <button key={label} disabled={busy} onClick={() => ask(text)}>{label}</button>
          ))}
        </div>
        <form className="askbar" onSubmit={submit}>
          <input aria-label="Your question" placeholder="Ask about this match" autoComplete="off" maxLength={200} value={q} onChange={(e) => setQ(e.target.value)} />
          <button className="go" aria-label="Send question" disabled={busy}><Icon name="send" /></button>
        </form>
      </div>
      <button className="fab" aria-expanded={open} aria-controls="ask-panel" aria-label={open ? 'Close match assistant' : 'Ask about this match'} onClick={() => setOpen(!open)}>
        <Icon name={open ? 'close' : 'spark'} size={24} />
      </button>
    </>
  )
}
