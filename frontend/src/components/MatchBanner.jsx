import { useState } from 'react'
import { teamStyle } from '../lib/teams.js'
import useTeamLogos from '../hooks/useTeamLogos.js'

// The team's logo, or its short code when there is no logo or it fails to load.
function Crest({ team, src }) {
  const [broken, setBroken] = useState(null)
  return (
    <span className="ban-crest">
      {src && broken !== src ? <img src={src} alt="" loading="lazy" onError={() => setBroken(src)} /> : team.code}
    </span>
  )
}

export default function MatchBanner({ match }) {
  const logo = useTeamLogos()
  const { home, away } = match
  const live = match.live && !['Finished', 'Starting soon'].includes(match.status)

  const side = (team) => {
    const scores = (match.scores || []).filter((s) => s.teamId === team.id)
    return (
      <div className="ban-team">
        <Crest team={team} src={logo(team)} />
        <span className="ban-name">{team.name}</span>
        <span className="ban-score">{scores.map((s) => `${s.runs}/${s.wickets}`).join(' & ')}</span>
        {scores.length > 0 && <span className="ban-overs">{scores.at(-1).overs} overs</span>}
      </div>
    )
  }

  return (
    <div className="ban" style={{ '--home': teamStyle(home).bg, '--away': teamStyle(away).bg }}
      role="group" aria-label={`${home.name} versus ${away.name}`}>
      <div className="ban-top">
        <span>{match.type || 'Cricket'}</span>
        <span className={live ? 'ban-live' : ''}>{live ? 'Live' : match.status}</span>
      </div>
      {side(home)}
      <span className="ban-vs">v</span>
      {side(away)}
    </div>
  )
}
