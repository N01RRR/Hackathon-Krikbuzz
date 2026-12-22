import { Link } from 'react-router-dom'
import useMatches from '../hooks/useMatches.js'
import MatchBanner from '../components/MatchBanner.jsx'

const today = () =>
  new Date().toLocaleDateString(undefined, { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })

export default function MatchesPage() {
  const { loading, error, matches, retry } = useMatches()

  return (
    <section>
      <h2>Live matches</h2>
      {loading && <p className="panel on" role="status">Loading live matches…</p>}
      {error && (
        <div className="panel on" role="alert">
          <span className="err">Couldn’t load matches.</span> {error} <button onClick={retry}>Try again</button>
        </div>
      )}
      {!loading && !error && matches.length === 0 && (
        <div className="panel on" role="status">
          <b>No matches are live today.</b>
          <div className="mute">{today()}. We check again every 15 seconds, so a match will appear here as soon as it starts.</div>
        </div>
      )}
      {matches.map((m) => (
        <div className="panel on" key={m.id}>
          <MatchBanner home={m.home} away={m.away} />
          <div className="row between">
            <div>
              <b>{m.home.name} vs {m.away.name}</b>
              <div className="mute">{[m.type, m.status].filter(Boolean).join(' · ')}</div>
              {m.note && <div className="mute">{m.note}</div>}
            </div>
            <Link to={`/matches/${m.id}`}><button className="go">Watch live</button></Link>
          </div>
        </div>
      ))}
    </section>
  )
}
