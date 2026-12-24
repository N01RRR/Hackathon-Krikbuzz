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

// Exactly what happened in a finished innings: best batter, best bowler and biggest over.
function highlights(balls) {
  const bowlers = {}
  const overs = {}
  for (const b of balls) {
    const w = (bowlers[b.bowler] = bowlers[b.bowler] || { name: b.bowler, wickets: 0, runs: 0, legal: 0 })
    w.runs += b.runs
    if (b.legal) w.legal++
    if (b.wicket) w.wickets++
    const o = (overs[b.over] = overs[b.over] || { over: b.over, runs: 0, bowler: b.bowler })
    o.runs += b.runs
  }
  const out = []
  const bat = topBatter(balls)
  if (bat) out.push({ icon: '⭐', title: 'Top scorer', text: `${bat.name}, ${bat.runs} from ${bat.balls} balls` })
  const best = Object.values(bowlers).sort((a, b) => b.wickets - a.wickets || a.runs - b.runs)[0]
  if (best) out.push({ icon: '🎯', title: 'Best bowling', text: `${best.name}, ${best.wickets}/${best.runs} in ${overText(best.legal)} overs` })
  const big = Object.values(overs).sort((a, b) => b.runs - a.runs || a.over - b.over)[0]
  if (big) out.push({ icon: '💥', title: 'Biggest over', text: `${big.runs} runs in over ${big.over}, bowled by ${big.bowler}` })
  return out
}

// An innings is over once the next one starts, the side is all out, the overs are used up,
// the target is passed, or the provider reports a break or the end of the match.
function inningsEnded(cur, match, target) {
  const t = inningsTotals(cur)
  return t.wk >= 10 || (match.maxOvers && t.legal >= match.maxOvers * 6) || (target > 0 && t.runs >= target)
    || /innings break|finished/i.test(match.status || '')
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

  // The latest finished innings: this one if it has just ended, otherwise the one before.
  let summary = null
  const done = inningsEnded(cur, match, target) ? inn : inn - 1
  const prev = balls.filter((b) => b.innings === done)
  if (prev.length) {
    summary = {
      innings: done, teamId: prev[0].teamId, ...inningsTotals(prev), highlights: highlights(prev),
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
