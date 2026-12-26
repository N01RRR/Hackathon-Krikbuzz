import { useMemo, useState } from 'react'
import { useParams, Link } from 'react-router-dom'
import { useAuth } from '../context/AuthContext.jsx'
import useDemoMatch from '../hooks/useDemoMatch.js'
import useMatches from '../hooks/useMatches.js'
import useMatchFeed from '../hooks/useMatchFeed.js'
import usePredictions from '../hooks/usePredictions.js'
import { derive, scorecard } from '../lib/derive.js'
import Scoreboard from '../components/Scoreboard.jsx'
import MatchBanner from '../components/MatchBanner.jsx'
import InningsSummary from '../components/InningsSummary.jsx'
import BallFeed from '../components/BallFeed.jsx'
import PredictionPanel from '../components/PredictionPanel.jsx'
import ChatPanel from '../components/ChatPanel.jsx'
import AskPanel from '../components/AskPanel.jsx'
import ScorecardPanel from '../components/ScorecardPanel.jsx'
import Icon from '../components/Icon.jsx'

const TABS = [['live', 'Commentary'], ['card', 'Scorecard'], ['pred', 'Predictions'], ['chat', 'Community']]

export default function MatchCentrePage() {
  const { id } = useParams()
  const { user } = useAuth()
  const live = useMatches()
  const demo = useDemoMatch(id === 'demo')
  const loading = id === 'demo' ? demo.loading : live.loading
  const match = id === 'demo' ? demo.match : live.matches.find((m) => m.id === id)
  const { balls, connection, error, catchUp, liveBoard, chat, cycle } = useMatchFeed(id)
  const predictions = usePredictions(id, user?.id, liveBoard, cycle)
  const [tab, setTab] = useState('live')
  const snap = useMemo(() => (match ? derive(balls, match) : null), [balls, match])

  const innings = useMemo(() => scorecard(balls), [balls])
  // Legal balls still to come before the next over starts; 0 before play and between overs.
  const bowled = snap && !snap.empty ? snap.thisOver.filter((b) => b.legal).length : 0

  if (loading) return <p className="panel on" role="status">Loading match…</p>
  if (!match)
    return <p className="panel on">This match isn’t live right now. <Link to="/">Back to live matches</Link></p>
  if (error) return <p className="panel on err" role="alert">{error}</p>

  return (
    <section className="centre">
      <Link className="btn back" to="/"><Icon name="back" />All matches</Link>
      <div className="pagehead">
        <p className="kicker">Match centre <i /> {match.type || 'Cricket'}</p>
        <h1>{match.home.name} <span>vs</span> {match.away.name}</h1>
      </div>
      {id === 'demo' && (
        <div className="banner" role="status">
          <b>{match.status === 'Finished' ? match.note : 'Demo match'}</b> · {match.status}. A new simulated match follows, with a new chat and leaderboard.
        </div>
      )}
      {catchUp > 0 && connection === 'live' && <div className="banner" role="status">Reconnected. Caught up on {catchUp} missed balls in order.</div>}
      <div className="sticky">
        {snap.empty ? (
          <div className="panel on" role="status">
            <MatchBanner match={match} />
            <b>Waiting for the first ball.</b>
            <div className="mute">{match.note || match.status || 'The scoreboard appears as soon as play starts.'}</div>
          </div>
        ) : (
          <Scoreboard match={match} snap={snap} connection={connection} />
        )}
        <div className="tabs" role="tablist">
          {TABS.map(([key, label]) => (
            <button key={key} role="tab" aria-selected={tab === key} onClick={() => setTab(key)}>{label}</button>
          ))}
        </div>
      </div>
      {tab === 'live' && !snap.empty && <InningsSummary match={match} summary={snap.summary} />}
      <div className={`panel${tab === 'live' ? ' on' : ''}`}>
        <BallFeed key={id} balls={balls} />
      </div>
      <div className={`panel${tab === 'card' ? ' on' : ''}`}>
        {innings.length ? <ScorecardPanel match={match} innings={innings} /> : <p className="mute">The scorecard appears after the first ball.</p>}
      </div>
      <PredictionPanel target={snap.nextOver} mine={predictions.mine} board={predictions.board}
        error={predictions.error} onPredict={predictions.predict} active={tab === 'pred'} ballsLeft={bowled ? 6 - bowled : 0} />
      <ChatPanel matchId={id} messages={chat} active={tab === 'chat'} />
      <AskPanel key={id} matchId={id} />
    </section>
  )
}
