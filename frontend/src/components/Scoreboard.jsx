import { teamStyle } from '../lib/teams.js'
import useTeamLogos from '../hooks/useTeamLogos.js'
import { Crest } from './MatchBanner.jsx'

export default function Scoreboard({ match, snap, connection, completed = false }) {
  const logo = useTeamLogos()
  const chasing = snap.target && !completed
  const conn = { live: 'Live', reconnecting: 'Reconnecting…', connecting: 'Connecting…', error: 'Offline', archive: 'Completed' }[connection]

  const side = (team, end) => {
    const batting = team.id === snap.teamId
    const scores = (match.scores || []).filter((s) => s.teamId === team.id)
    return (
      <div className={`sb-team ${end}`}>
        <Crest team={team} src={logo(team)} />
        <div>
          <b>{team.name}</b>
          {batting && !completed
            ? <span className="batting">Batting</span>
            : <span className="mute">{scores.map((s) => `${s.runs}/${s.wickets}`).join(' & ')}</span>}
        </div>
      </div>
    )
  }

  const battingTeam = [match.home, match.away].find((t) => t.id === snap.teamId)

  return (
    <div className="board" style={{ '--team': battingTeam ? teamStyle(battingTeam).bg : 'transparent' }}>
      <div className="sb-top">
        <span className={`pill ${connection === 'live' ? 'live' : ''}`} role="status">{conn}</span>
        <span className="mute">{match.type || 'Cricket'}</span>
        <span className="pill">Innings {snap.inn}</span>
      </div>
      <div className="sb-main">
        {side(match.home, 'home')}
        <div className="sb-score">
          <span className="score" aria-live="polite">{snap.runs}<i>/</i>{snap.wk}</span>
          <span className="mute">{snap.overs} overs, run rate {snap.runRate}</span>
          {completed && <span className="mute">{battingTeam?.name} innings</span>}
        </div>
        {side(match.away, 'away')}
      </div>
      <div className="sb-foot">
        <div>
          {chasing
            ? <span>Need <b className="need-num">{Math.max(0, snap.target - snap.runs)}</b> off {Math.max(0, snap.oversLimit * 6 - snap.legal)}</span>
            : <span>{completed ? 'Final ball' : 'Last ball'}: {snap.lastBall.bowler} to {snap.lastBall.batter}</span>}
        </div>
        <div className="thisover" aria-label="This over">
          {snap.thisOver.length
            ? snap.thisOver.map((b) => (
                <span key={b.seq} className={`dot ${b.wicket ? 'out' : b.six ? 'six' : b.four ? 'four' : ''}`}>
                  {b.wicket ? 'W' : b.legal ? b.runs : `${b.runs}+`}
                </span>
              ))
            : <span className="mute">{completed ? 'Innings complete' : 'New over coming up'}</span>}
        </div>
      </div>
    </div>
  )
}
