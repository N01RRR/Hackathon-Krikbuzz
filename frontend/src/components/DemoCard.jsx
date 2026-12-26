import { Link } from 'react-router-dom'
import useDemoMatch from '../hooks/useDemoMatch.js'

export default function DemoCard() {
  const { loading, match } = useDemoMatch()
  if (loading) return null
  return (
    <>
      <h2 className="gap">Try the match centre</h2>
      {match ? (
        <div className="panel on demo">
          <div>
            <span className="pill">Interactive demo</span>
            <h3>{match.home.name} vs {match.away.name}</h3>
            <p className="mute">{[match.status, match.note].filter(Boolean).join('. ')}</p>
          </div>
          <Link className="btn go" to="/matches/demo">Watch demo</Link>
        </div>
      ) : (
        <p className="panel on" role="status">The demo match isn’t available right now.</p>
      )}
    </>
  )
}
