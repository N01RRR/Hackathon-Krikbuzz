import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import useMatches from '../hooks/useMatches.js'
import DemoCard from '../components/DemoCard.jsx'
import MatchBanner from '../components/MatchBanner.jsx'
import { getJson, postJson } from '../api.js'

const PAGE_SIZE = 10

const today = () =>
  new Date().toLocaleDateString(undefined, { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })

// All innings of one team, for example "186/5 (20)" or "250/10 (80.2) & 120/3 (30)".
const teamScore = (match, teamId) => {
  const parts = (match.scores || []).filter((s) => s.teamId === teamId).map((s) => `${s.runs}/${s.wickets} (${s.overs})`)
  return parts.length ? parts.join(' & ') : 'Score unavailable'
}

export default function MatchesPage() {
  const { loading, error, matches, retry } = useMatches()
  const [query, setQuery] = useState('')
  const [history, setHistory] = useState({ items: [], total: 0, hasMore: false })
  const [status, setStatus] = useState({ loading: true, error: '' })
  const [moreLoading, setMoreLoading] = useState(false)
  const [attempt, setAttempt] = useState(0)
  const [notice, setNotice] = useState('')
  const search = useRef(query)
  search.current = query

  const fetchPage = useCallback(
    (offset) => getJson(`/api/history/matches?limit=${PAGE_SIZE}&offset=${offset}&query=${encodeURIComponent(query.trim())}`),
    [query],
  )

  useEffect(() => {
    let active = true
    setStatus({ loading: true, error: '' })
    const timer = setTimeout(() => {
      fetchPage(0)
        .then((r) => {
          if (!active) return
          setHistory({ items: r.matches, total: r.total, hasMore: r.hasMore })
          setStatus({ loading: false, error: '' })
        })
        .catch((e) => active && setStatus({ loading: false, error: e.message }))
    }, query.trim() ? 250 : 0)
    return () => {
      active = false
      clearTimeout(timer)
    }
  }, [fetchPage, attempt, query])

  useEffect(() => setNotice(''), [query])

  // Reads the list again from the top, so newly saved matches cannot cause repeats or gaps.
  const readFirst = async (count) => {
    let items = []
    let r
    do {
      r = await fetchPage(items.length)
      items = [...items, ...r.matches]
    } while (items.length < count && r.hasMore)
    return { items, total: r.total, hasMore: r.hasMore }
  }

  const loadMore = async () => {
    const asked = query
    const shown = history.items.length
    setMoreLoading(true)
    setNotice('')
    try {
      let message = ''
      // Everything saved is already on screen: ask the server to fetch more from the provider.
      if (!history.hasMore) {
        const { saved, error } = await postJson('/api/history/load-more', undefined, { auth: false })
        if (error) message = 'Couldn’t fetch more matches right now. Try again later.'
        else if (saved < 0) message = 'More matches were just requested. Try again in a minute.'
        else if (saved === 0) message = 'There are no more completed matches to load.'
      }
      const next = await readFirst(shown + PAGE_SIZE)
      if (search.current === asked) {
        setHistory(next)
        setNotice(message)
      }
    } catch (e) {
      setNotice(`Couldn’t load more matches. ${e.message}`)
    } finally {
      setMoreLoading(false)
    }
  }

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
          <div className="mute">{today()}. We check again every 15 seconds. You can review completed matches below.</div>
        </div>
      )}
      {matches.map((m) => (
        <div className="panel on" key={m.id}>
          <MatchBanner match={m} />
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

      <h2 className="gap">Completed matches</h2>
      <label className="search">
        <span className="sr">Search completed matches</span>
        <input type="search" placeholder="Search teams or result" value={query} onChange={(e) => setQuery(e.target.value)} />
      </label>
      {status.loading && <p className="panel on" role="status">Loading completed matches…</p>}
      {status.error && (
        <div className="panel on" role="alert">
          <span className="err">Couldn’t load completed matches.</span> {status.error}{' '}
          <button onClick={() => setAttempt((v) => v + 1)}>Try again</button>
        </div>
      )}
      {!status.loading && !status.error && history.items.length === 0 && (
        <p className="panel on" role="status">
          {query.trim() ? 'No completed matches match that search.' : 'No completed matches have been saved yet. They appear here soon after a match finishes.'}
        </p>
      )}
      {!status.loading && history.items.map((m) => (
        <article className="panel on" key={m.id}>
          <div className="row between">
            <span className="mute">
              {m.startsAt ? new Date(m.startsAt).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' }) : 'Completed'} · {m.type || 'Cricket'}
            </span>
            <span className="mute">{m.status || 'Finished'}</span>
          </div>
          <MatchBanner match={m} />
          <div className="result">
            <span>{m.home.name}</span><b>{teamScore(m, m.home.id)}</b>
            <span>{m.away.name}</span><b>{teamScore(m, m.away.id)}</b>
          </div>
          {m.note && <p><b>{m.note}</b></p>}
          <Link to={`/history/${m.id}`}><button className="go">View scorecard</button></Link>
        </article>
      ))}
      {!status.loading && history.items.length > 0 && (
        <div className="row between">
          <span className="mute">Showing {history.items.length} of {history.total}</span>
          {(history.hasMore || !query.trim()) && <button onClick={loadMore} disabled={moreLoading}>{moreLoading ? 'Loading…' : 'Load more'}</button>}
        </div>
      )}
      {notice && <p className="mute" role="status">{notice}</p>}

      <DemoCard />
    </section>
  )
}
