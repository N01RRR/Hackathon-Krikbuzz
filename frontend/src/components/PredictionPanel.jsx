import { useAuth } from '../context/AuthContext.jsx'

const BUCKETS = ['0–5 runs', '6–10 runs', '11+ runs']

export default function PredictionPanel({ snap, preds, onPredict, active }) {
  const { user, requireLogin } = useAuth()
  const closed = snap.predictKey == null
  const chosen = closed ? null : preds[snap.predictKey]

  return (
    <div className={`panel${active ? ' on' : ''}`}>
      <h2>{closed ? 'Predictions closed' : `Predict over ${snap.predictOver + 1}`}</h2>
      <p className="mute">
        {closed
          ? snap.predictClosedReason
          : `Locks when the over starts. 10 points if right, 3 for the next bucket. One prediction per over.`}
      </p>
      <div className="row">
        {BUCKETS.map((label, i) => (
          <button
            key={label}
            className={chosen === i ? 'go' : ''}
            disabled={closed || chosen != null}
            onClick={() => !requireLogin() && onPredict(snap.predictKey, i)}
          >
            {label}
          </button>
        ))}
      </div>
      <p role="status">{snap.lastMsg}</p>
      <h2>Leaderboard</h2>
      {user ? (
        <ul><li><b>1</b><span>{user.name} (you)</span><b className="push">{snap.points}</b></li></ul>
      ) : (
        <p className="mute">Log in to predict. A shared leaderboard arrives with accounts in Task 3.</p>
      )}
    </div>
  )
}
