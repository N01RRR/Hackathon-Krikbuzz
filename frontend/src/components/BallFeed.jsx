export default function BallFeed({ balls }) {
  const feed = balls.slice().reverse()
  return (
    <>
      <h2>Ball by ball</h2>
      <ul className="scroll">
        {feed.length === 0 && <li className="mute">Waiting for the first ball.</li>}
        {feed.map((b) => (
          <li key={b.seq}>
            <span className={`dot ${b.wicket ? 'out' : b.six ? 'six' : b.four ? 'four' : ''}`}>
              {b.wicket ? 'W' : b.legal ? b.runs : `${b.runs}+`}
            </span>
            <div>
              {b.line}
              <div className="mute">Over {b.ball}, ball #{b.seq}</div>
            </div>
          </li>
        ))}
      </ul>
    </>
  )
}
