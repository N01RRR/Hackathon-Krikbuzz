// Batting and bowling tables for every innings of a match.
export default function ScorecardPanel({ match, innings }) {
  const teamName = (id, n) => [match.home, match.away].find((t) => t.id === id)?.name || `Innings ${n}`
  return (
    <div>
      {innings.map((inn) => (
        <section className="innings" key={inn.innings} aria-label={`Innings ${inn.innings} scorecard`}>
          <div className="row between">
            <h2>{teamName(inn.teamId, inn.innings)}</h2>
            <b>{inn.runs}/{inn.wk} <span className="mute">({inn.overs} overs, RR {inn.runRate})</span></b>
          </div>
          <div className="tablewrap">
            <table className="sc">
              <caption className="sr">Batting</caption>
              <thead><tr><th scope="col">Batter</th><th scope="col">R</th><th scope="col">B</th><th scope="col">4s</th><th scope="col">6s</th><th scope="col">SR</th></tr></thead>
              <tbody>
                {inn.batting.map((b) => (
                  <tr key={b.name}>
                    <th scope="row">{b.name}{b.out && <span className="mute"> out</span>}</th>
                    <td><b>{b.runs}</b></td><td>{b.balls}</td><td>{b.fours}</td><td>{b.sixes}</td><td>{b.strikeRate}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p className="mute">Extras: {inn.extras}. Total {inn.runs}/{inn.wk} in {inn.overs} overs.</p>
          <div className="tablewrap">
            <table className="sc">
              <caption className="sr">Bowling</caption>
              <thead><tr><th scope="col">Bowler</th><th scope="col">O</th><th scope="col">R</th><th scope="col">W</th><th scope="col">Econ</th></tr></thead>
              <tbody>
                {inn.bowling.map((b) => (
                  <tr key={b.name}>
                    <th scope="row">{b.name}</th><td>{b.overs}</td><td>{b.runs}</td><td><b>{b.wickets}</b></td><td>{b.economy}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      ))}
      <p className="mute">Worked out from the ball-by-ball data. Bowling runs include extras, and “out” means a wicket fell on that batter’s ball.</p>
    </div>
  )
}
