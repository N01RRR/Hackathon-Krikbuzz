import { useState } from 'react'
import { teamStyle } from '../lib/teams.js'
import useTeamLogos from '../hooks/useTeamLogos.js'

// The team's logo, or its short code when there is no logo or it fails to load.
export function Crest({ team, src }) {
  const [broken, setBroken] = useState(null)
  return (
    <span className="crest" style={{ background: src && broken !== src ? '#fff' : teamStyle(team).crestBg }}>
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
      <div className="mc-team">
        <Crest team={team} src={logo(team)} />
        <span className="mc-name">{team.name}</span>
        <span className="mc-score">
          {scores.length
            ? scores.map((s, i) => <span key={i}>{i > 0 && '& '}{s.runs}/{s.wickets} <small>({s.overs})</small> </span>)
            : <small>{live ? 'Yet to bat' : 'Score unavailable'}</small>}
        </span>
      </div>
    )
  }

  return (
    <div className="mc" role="group" aria-label={`${home.name} versus ${away.name}`}>
      {side(home)}
      {side(away)}
    </div>
  )
}
