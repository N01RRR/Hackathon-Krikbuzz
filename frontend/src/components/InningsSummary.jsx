export default function InningsSummary({ match, summary }) {
  if (!summary) return null
  const team = [match.home, match.away].find((t) => t.id === summary.teamId)
  return (
    <div className="panel on summary">
      <h2>Innings {summary.innings} summary</h2>
      <p>{team ? team.name : `Innings ${summary.innings}`} finished on <b>{summary.runs}/{summary.wk}</b> in {summary.overs} overs.</p>
      <div className="tiles">
        <div><strong>{summary.runRate}</strong>Run rate</div>
        <div><strong>{summary.fours}</strong>Fours</div>
        <div><strong>{summary.sixes}</strong>Sixes</div>
      </div>
      <h2>Highlights</h2>
      {summary.highlights.map((h) => (
        <div className="star" key={h.title}>{h.icon} <b>{h.title}:</b> {h.text}</div>
      ))}
    </div>
  )
}
