import { useState } from 'react'
import { useAuth } from '../context/AuthContext.jsx'

const CHIPS = [['Top scorer', 'Who is the top scorer?'], ['Run rate', 'What is the run rate?'], ['Wickets', 'How many wickets have fallen?']]

// Answers come only from the live snapshot. Anything else is refused. The real version calls POST /ask.
function answer(q, snap) {
  if (snap.empty) return 'No balls have been bowled yet, so there is nothing to answer from.'
  if (/top scor/i.test(q))
    return snap.top ? `${snap.top.name} leads this innings with ${snap.top.runs} from ${snap.top.balls} balls.` : 'No one has batted yet.'
  if (/run rate/i.test(q)) return `The run rate is ${snap.runRate} after ${snap.overs} overs.`
  if (/wicket/i.test(q)) return `${snap.wk} wickets have fallen this innings.`
  return 'I can’t answer that from the match data. Try asking about scores, wickets or run rate.'
}

export default function AskPanel({ snap, active }) {
  const { requireLogin } = useAuth()
  const [chat, setChat] = useState([])
  const [q, setQ] = useState('')

  const ask = (question) => {
    if (requireLogin()) return
    setChat((c) => [...c, { me: true, text: question }, { text: `${answer(question, snap)} (as of ball #${snap.seq})` }])
  }
  const submit = (e) => {
    e.preventDefault()
    if (q.trim()) {
      ask(q.trim())
      setQ('')
    }
  }

  return (
    <div className={`panel${active ? ' on' : ''}`}>
      <h2>Ask the match</h2>
      <ul className="scroll answers" aria-live="polite">
        {chat.map((m, i) => (
          <li key={i} className={m.me ? 'me' : 'bot'}>{m.text}</li>
        ))}
      </ul>
      <form className="askbar" onSubmit={submit}>
        <input aria-label="Your question" placeholder="Ask anything about this match" autoComplete="off" value={q} onChange={(e) => setQ(e.target.value)} />
        <button className="go" aria-label="Send question">↑</button>
      </form>
      <div className="row chips">
        {CHIPS.map(([label, text]) => (
          <button key={label} onClick={() => ask(text)}>{label}</button>
        ))}
      </div>
      <p className="mute">Answers come only from this match’s data.</p>
    </div>
  )
}
