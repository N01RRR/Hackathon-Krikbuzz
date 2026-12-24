import { useEffect, useMemo, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { getJson } from '../api.js'
import { derive, scorecard } from '../lib/derive.js'
import Scoreboard from '../components/Scoreboard.jsx'
import MatchBanner from '../components/MatchBanner.jsx'
import BallFeed from '../components/BallFeed.jsx'
import AskPanel from '../components/AskPanel.jsx'
import ScorecardPanel from '../components/ScorecardPanel.jsx'

const scoreLine = (match, team) => {
  const parts = (match.scores || []).filter((s) => s.teamId === team.id).map((s) => `${s.runs}/${s.wickets} (${s.overs})`)
  return `${team.name}: ${parts.length ? parts.join(' & ') : 'score unavailable'}`
}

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
    <section>
      <p><Link to="/">← All matches</Link></p>
      <h2>{match.home.name} vs {match.away.name}</h2>
      <MatchBanner match={match} />
      <p className="mute">{[match.type, match.status, match.startsAt && new Date(match.startsAt).toLocaleDateString()].filter(Boolean).join(' · ')}</p>
      {match.note && <div className="banner" role="status"><b>{match.note}</b></div>}
      <div className="panel on">
        <div>{scoreLine(match, match.home)}</div>
        <div>{scoreLine(match, match.away)}</div>
      </div>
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
          <div className="cols2">
            <div className={`panel${tab === 'card' ? ' on' : ''}`}><ScorecardPanel match={match} innings={innings} /></div>
            <div className={`panel${tab === 'feed' ? ' on' : ''}`}><BallFeed balls={balls} /></div>
          </div>
        </>
      )}
      <AskPanel matchId={id} active />
    </section>
  )
}
