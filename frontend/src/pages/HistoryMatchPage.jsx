import { useEffect, useMemo, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { getJson } from '../api.js'
import { derive, scorecard } from '../lib/derive.js'
import Scoreboard from '../components/Scoreboard.jsx'
import MatchBanner from '../components/MatchBanner.jsx'
import BallFeed from '../components/BallFeed.jsx'
import AskPanel from '../components/AskPanel.jsx'
import ScorecardPanel from '../components/ScorecardPanel.jsx'
import Icon from '../components/Icon.jsx'

// A finished match, read from the archive. Same scoreboard as the live page, plus the full scorecard.
export default function HistoryMatchPage() {
  const { id } = useParams()
  const [state, setState] = useState({ loading: true, error: '', match: null, balls: [] })
  const [tab, setTab] = useState('card')

  useEffect(() => {
    let active = true
    setState({ loading: true, error: '', match: null, balls: [] })
    Promise.all([getJson(`/api/history/matches/${encodeURIComponent(id)}`), getJson(`/api/history/matches/${encodeURIComponent(id)}/balls`)])
      .then(([match, r]) => active && setState({ loading: false, error: '', match, balls: r.balls }))
      .catch((e) => active && setState({ loading: false, error: e.message, match: null, balls: [] }))
    return () => {
      active = false
    }
  }, [id])

  const { match, balls } = state
  const snap = useMemo(() => (match ? derive(balls, match) : null), [match, balls])
  const innings = useMemo(() => scorecard(balls), [balls])

  if (state.loading) return <p className="panel on" role="status">Loading match…</p>
  if (state.error) return <p className="panel on" role="alert"><span className="err">{state.error}</span> <Link to="/">Back to matches</Link></p>

  return (
    <section className="centre">
      <Link className="btn back" to="/"><Icon name="back" />All matches</Link>
      <div className="pagehead">
        <p className="kicker">{[match.type, match.status, match.startsAt && new Date(match.startsAt).toLocaleDateString()].filter(Boolean).join(', ')}</p>
        <h1>{match.home.name} <span>vs</span> {match.away.name}</h1>
      </div>
      {match.note && <div className="banner" role="status"><b>{match.note}</b></div>}
      {snap.empty && <div className="panel on"><MatchBanner match={match} /></div>}
      {snap.empty ? (
        <div className="panel on" role="status">
          <b>Ball-by-ball data isn’t available for this match.</b>
          <div className="mute">The innings totals above come from the provider’s final scores.</div>
        </div>
      ) : (
        <>
          <Scoreboard match={match} snap={snap} connection="archive" completed />
          <div className="tabs tabs2" role="tablist">
            <button role="tab" aria-selected={tab === 'card'} onClick={() => setTab('card')}>Scorecard</button>
            <button role="tab" aria-selected={tab === 'feed'} onClick={() => setTab('feed')}>Ball by ball</button>
          </div>
          <div>
            <div className={`panel${tab === 'card' ? ' on' : ''}`}><ScorecardPanel match={match} innings={innings} /></div>
            <div className={`panel${tab === 'feed' ? ' on' : ''}`}><BallFeed balls={balls} initial="all" /></div>
          </div>
        </>
      )}
      <AskPanel key={id} matchId={id} />
    </section>
  )
}
