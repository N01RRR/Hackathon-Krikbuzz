// Turns the list of balls into everything the scoreboard shows. Pure function, easy to test.
// Predictions and the leaderboard now live on the server, so they are not worked out here.
const overText = (legal) => `${Math.floor(legal / 6)}.${legal % 6}`
const rate = (runs, legal) => (legal ? ((runs * 6) / legal).toFixed(2) : '0.00')

function inningsTotals(balls) {
  const legal = balls.filter((b) => b.legal).length
  const runs = balls.reduce((n, b) => n + b.runs, 0)
  const wk = balls.filter((b) => b.wicket).length
  return { runs, wk, legal, overs: overText(legal), runRate: rate(runs, legal) }
}

function topBatter(balls) {
  const bats = {}
  for (const b of balls) {
    const s = (bats[b.batter] = bats[b.batter] || { name: b.batter, runs: 0, balls: 0 })
    s.runs += b.batRuns
    if (b.legal) s.balls++
  }
  return Object.values(bats).sort((a, b) => b.runs - a.runs)[0] || null
}

// The over fans can predict next. Over numbers are 1-based, like the "over" field on a ball.
function nextTarget(last, maxOvers) {
  if (!maxOvers) return null
  if (!last) return { innings: 1, over: 1 }
  if (last.over < maxOvers) return { innings: last.innings, over: last.over + 1 }
  return last.innings < 2 ? { innings: last.innings + 1, over: 1 } : null
}

export function derive(balls, match) {
  const last = balls.length ? balls[balls.length - 1] : null
  const nextOver = nextTarget(last, match.maxOvers)
  if (!last) return { empty: true, nextOver }

  const inn = last.innings
  const cur = balls.filter((b) => b.innings === inn)
  const t = inningsTotals(cur)

  const inOver = cur.filter((b) => b.over === last.over)
  const thisOver = inOver.filter((b) => b.legal).length >= 6 ? [] : inOver

  const target = inn > 1 && match.maxOvers ? inningsTotals(balls.filter((b) => b.innings === 1)).runs + 1 : 0

  let summary = null
  if (inn > 1) {
    const prev = balls.filter((b) => b.innings === inn - 1)
    summary = {
      innings: inn - 1, teamId: prev[0].teamId, ...inningsTotals(prev), top: topBatter(prev),
      fours: prev.filter((b) => b.four).length, sixes: prev.filter((b) => b.six).length,
    }
  }

  return {
    empty: false, inn, teamId: last.teamId, ...t, target, thisOver, lastBall: last, top: topBatter(cur),
    summary, nextOver, seq: last.seq, oversLimit: match.maxOvers,
  }
}

// Full scorecard of every innings: batting rows, bowling figures and extras, worked out from the balls.
// Notes: "out" means a wicket fell on that batter's ball. Bowling runs include extras off that bowler.
export function scorecard(balls) {
  const byInnings = new Map()
  for (const b of balls) {
    if (!byInnings.has(b.innings)) byInnings.set(b.innings, [])
    byInnings.get(b.innings).push(b)
  }
  return [...byInnings.entries()]
    .sort((a, b) => a[0] - b[0])
    .map(([innings, list]) => {
      const bat = new Map()
      const bowl = new Map()
      let extras = 0
      for (const b of list) {
        const s = bat.get(b.batter) || { name: b.batter, runs: 0, balls: 0, fours: 0, sixes: 0, out: false }
        bat.set(b.batter, s)
        s.runs += b.batRuns
        if (b.legal) s.balls++
        if (b.four) s.fours++
        if (b.six) s.sixes++
        if (b.wicket) s.out = true
        const w = bowl.get(b.bowler) || { name: b.bowler, legal: 0, runs: 0, wickets: 0 }
        bowl.set(b.bowler, w)
        if (b.legal) w.legal++
        w.runs += b.runs
        if (b.wicket) w.wickets++
        extras += b.runs - b.batRuns
      }
      return {
        innings, teamId: list[0].teamId, ...inningsTotals(list), extras,
        batting: [...bat.values()].map((s) => ({ ...s, strikeRate: s.balls ? ((s.runs * 100) / s.balls).toFixed(1) : '0.0' })),
        bowling: [...bowl.values()].map((w) => ({
          name: w.name, overs: overText(w.legal), runs: w.runs, wickets: w.wickets,
          economy: w.legal ? ((w.runs * 6) / w.legal).toFixed(1) : '0.0',
        })),
      }
    })
}
