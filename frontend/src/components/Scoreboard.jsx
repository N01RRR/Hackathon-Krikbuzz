import { teamStyle } from '../lib/teams.js'

export default function Scoreboard({ match, snap, connection, completed = false }) {
  const team = [match.home, match.away].find((t) => t.id === snap.teamId)
  const style = team && teamStyle(team)
  const need = snap.target && !completed ? `, need ${Math.max(0, snap.target - snap.runs)} from ${snap.oversLimit * 6 - snap.legal}` : ''
  const conn = { live: '● Live', reconnecting: '○ Reconnecting…', connecting: '○ Connecting…', error: '○ Offline', archive: '● Completed' }[connection]
  return (
    <div className="board">
      <div className="row between">
        <span>
          {team && <span className="crest" style={{ background: style.crestBg, color: style.crestInk }}>{team.code}</span>}
          {team ? team.name : `Innings ${snap.inn}`} batting, innings {snap.inn}
        </span>
        <span role="status">{conn}</span>
      </div>
      <div className="row between">
        <span className="score" aria-live="polite">{snap.runs}/{snap.wk}</span>
        <span>{snap.overs} overs, run rate {snap.runRate}{need}</span>
      </div>
      <div>{completed ? 'Final ball' : 'Last ball'}: {snap.lastBall.bowler} to {snap.lastBall.batter}</div>
      <div className="row" aria-label="This over">
        {snap.thisOver.length
          ? snap.thisOver.map((b) => (
              <span key={b.seq} className={`dot ${b.wicket ? 'out' : b.six ? 'six' : b.four ? 'four' : ''}`}>
                {b.wicket ? 'W' : b.legal ? b.runs : `${b.runs}+`}
              </span>
            ))
          : completed ? 'Innings complete' : 'New over coming up'}
      </div>
    </div>
  )
}
