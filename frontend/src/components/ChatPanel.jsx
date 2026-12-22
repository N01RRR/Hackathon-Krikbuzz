import { useRef, useState } from 'react'
import { useAuth } from '../context/AuthContext.jsx'

// Rate limit (5 per 10 s) and abuse check are client-side stand-ins for the server rules (HTTP 429/422).
export default function ChatPanel({ active }) {
  const { user, requireLogin } = useAuth()
  const [msgs, setMsgs] = useState([])
  const [text, setText] = useState('')
  const [err, setErr] = useState('')
  const sent = useRef([])
  const listRef = useRef(null)

  const submit = (e) => {
    e.preventDefault()
    if (requireLogin()) return
    const v = text.trim()
    const now = Date.now()
    if (!v) return
    sent.current = sent.current.filter((t) => now - t < 10000)
    if (sent.current.length >= 5) {
      return setErr(`Too fast. Wait ${Math.ceil((10000 - now + sent.current[0]) / 1000)} seconds.`)
    }
    sent.current.push(now)
    if (/idiot|stupid/i.test(v)) return setErr('Message blocked as abusive. Edit it and send again.')
    setErr('')
    setMsgs((m) => [...m, { who: user.name, text: v }])
    setText('')
    setTimeout(() => listRef.current && (listRef.current.scrollTop = 1e6))
  }

  return (
    <div className={`panel${active ? ' on' : ''}`}>
      <h2>Fan chat</h2>
      <ul className="scroll" ref={listRef} aria-live="polite">
        {msgs.length === 0 && <li className="mute">No messages yet. Say hello.</li>}
        {msgs.map((m, i) => (
          <li key={i}><b>{m.who}</b><span>{m.text}</span></li>
        ))}
      </ul>
      <form className="row" onSubmit={submit}>
        <input aria-label="Chat message" placeholder="Say something" maxLength={200} value={text} onChange={(e) => setText(e.target.value)} />
        <button className="go">Send</button>
      </form>
      <p className="err" role="alert">{err}</p>
      <p className="mute">5 messages per 10 seconds. Try typing “idiot” to see moderation.</p>
    </div>
  )
}
