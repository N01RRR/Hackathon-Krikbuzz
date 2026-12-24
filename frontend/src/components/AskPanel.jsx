import { useEffect, useState } from 'react'
import { postJson } from '../api.js'
import { useAuth } from '../context/AuthContext.jsx'

const CHIPS = [['Score', 'What is the score?'], ['Top scorer', 'Who is the top scorer?'], ['Most wickets', 'Who has taken the most wickets?']]

// The server answers from the match data, for both live and completed matches.
export default function AskPanel({ matchId, active }) {
  const { requireLogin } = useAuth()
  const [chat, setChat] = useState([])
  const [q, setQ] = useState('')
  const [busy, setBusy] = useState(false)

  useEffect(() => setChat([]), [matchId])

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
    <div className={`panel${active ? ' on' : ''}`}>
      <h2>Ask the match</h2>
      <ul className="scroll answers" aria-live="polite">
        {chat.map((m, i) => (
          <li key={i} className={m.me ? 'me' : 'bot'} style={{ whiteSpace: 'pre-line' }}>{m.text}</li>
        ))}
        {busy && <li className="bot mute">Checking the match data…</li>}
      </ul>
      <form className="askbar" onSubmit={submit}>
        <input aria-label="Your question" placeholder="Ask anything about this match" autoComplete="off" maxLength={200} value={q} onChange={(e) => setQ(e.target.value)} />
        <button className="go" aria-label="Send question" disabled={busy}>↑</button>
      </form>
      <div className="row chips">
        {CHIPS.map(([label, text]) => (
          <button key={label} disabled={busy} onClick={() => ask(text)}>{label}</button>
        ))}
      </div>
      <p className="mute">Answers come only from this match’s data.</p>
    </div>
  )
}
