import { useState } from 'react'

export default function BallFeed({ balls, initial = 'current' }) {
  const [filter, setFilter] = useState(initial)
  const innings = [...new Set(balls.map((b) => b.innings))].sort((a, b) => a - b)
  const latest = balls.at(-1)?.innings
  // A new demo match can remove the chosen innings, so fall back to the latest one.
  const chosen = typeof filter === 'number' && !innings.includes(filter) ? 'current' : filter
  const feed = balls.filter((b) => chosen === 'all' || b.innings === (chosen === 'current' ? latest : chosen)).reverse()
  const options = [['current', 'Current'], ['all', 'All'], ...innings.map((n) => [n, `Inn. ${n}`])]
  return (
    <>
      <h2>Commentary</h2>
      <div className="row between">
        <span className="mute">{feed.length} {feed.length === 1 ? 'delivery' : 'deliveries'}</span>
        <div className="seg" role="group" aria-label="Choose innings">
          {options.map(([key, label]) => (
            <button key={key} aria-pressed={chosen === key} onClick={() => setFilter(key)}>{label}</button>
          ))}
        </div>
      </div>
      <ul className="feed">
        {feed.length === 0 && <li className="mute">Waiting for the first ball.</li>}
        {feed.map((b) => {
          const kind = b.wicket ? 'out' : b.six ? 'six' : b.four ? 'four' : ''
          return (
            <li key={b.seq} className={kind}>
              <b className="over">{b.ball}</b>
              <div className="msg">
                {kind && <strong className="tag">{b.wicket ? 'Wicket' : b.six ? 'Six' : 'Four'}</strong>}
                {b.line}
                <div className="mute">{b.bowler} to {b.batter}</div>
              </div>
              <span className={`dot ${kind}`}>{b.wicket ? 'W' : b.legal ? b.runs : `${b.runs}+`}</span>
            </li>
          )
        })}
      </ul>
    </>
  )
}
