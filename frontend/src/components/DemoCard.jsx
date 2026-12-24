import { Link } from 'react-router-dom'
import useDemoMatch from '../hooks/useDemoMatch.js'
import MatchBanner from './MatchBanner.jsx'

export default function DemoCard() {
  const { loading, match } = useDemoMatch()
  if (loading) return null
  return (
    <>
      <h2 className="gap">Demo match</h2>
      {match ? (
        <div className="panel on">
          <MatchBanner home={match.home} away={match.away} />
          <div className="row between">
            <div>
              <b>{match.home.name} vs {match.away.name}</b>
              <div className="mute">{match.status} · {match.note}</div>
            </div>
            <Link to="/matches/demo"><button className="go">Watch demo</button></Link>
          </div>
        </div>
      ) : (
        <p className="panel on" role="status">The demo match isn’t available right now.</p>
      )}
    </>
  )
}
