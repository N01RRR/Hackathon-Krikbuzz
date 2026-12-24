import Avatar from './Avatar.jsx'
import { useAuth } from '../context/AuthContext.jsx'

const BUCKETS = ['0-5', '6-10', '11+']
const LABELS = { '0-5': '0–5 runs', '6-10': '6–10 runs', '11+': '11+ runs' }

export default function PredictionPanel({ target, mine, board, error, onPredict, active }) {
  const { user, requireLogin } = useAuth()
  const chosen = target && mine.find((p) => p.innings === target.innings && p.over === target.over)
  const total = mine.reduce((n, p) => n + (p.points || 0), 0)
  const scored = mine.filter((p) => p.points != null)
  const lastScored = scored[scored.length - 1]

  return (
    <div className={`panel${active ? ' on' : ''}`}>
      <h2>{target ? `Predict over ${target.over}` : 'Predictions closed'}</h2>
      <p className="mute">
        {target
          ? 'Locks when the over starts. 10 points if right, 3 for the next bucket. One prediction per over.'
          : 'Predictions are only for limited-overs matches, and close after the final over.'}
      </p>
      <div className="row">
        {BUCKETS.map((b) => (
          <button
            key={b}
            className={chosen?.bucket === b ? 'go' : ''}
            disabled={!target || !!chosen}
            onClick={() => !requireLogin() && onPredict(target.innings, target.over, b)}
          >
            {LABELS[b]}
          </button>
        ))}
      </div>
      {error && <p className="err" role="alert">{error}</p>}
      {user && (
        <p role="status">
          Your points: <b>{total}</b>
          {lastScored && ` (over ${lastScored.over}: ${lastScored.points} points)`}
        </p>
      )}
      <h2>Leaderboard</h2>
      {board.length === 0 ? (
        <p className="mute">No scored predictions yet. Predict an over to get on the board.</p>
      ) : (
        <ul>
          {board.map((r) => (
            <li key={r.userId}>
              <b>{r.rank}</b>
              <Avatar uid={r.uid} version={r.avatar} name={r.name} />
              <span>{r.name} <span className="mute">#{r.uid}</span>{user?.id === r.userId ? ' (you)' : ''}</span>
              <b className="push">{r.points}</b>
            </li>
          ))}
        </ul>
      )}
      {!user && <p className="mute">Log in to make predictions.</p>}
    </div>
  )
}
