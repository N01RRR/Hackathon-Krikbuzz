// Turns the list of balls into everything the match centre shows. Pure functions, easy to test.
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

const bucketOf = (runs) => (runs < 6 ? 0 : runs < 11 ? 1 : 2)

// Predictions: 10 points for the right bucket, 3 for a neighbouring one. Only finished overs count.
function score(balls, preds) {
  let points = 0
  let lastMsg = ''
  const overs = new Map()
  for (const b of balls) {
    const k = `${b.innings}:${b.over}`
    const o = overs.get(k) || { runs: 0, legal: 0 }
    o.runs += b.runs
    if (b.legal) o.legal++
    overs.set(k, o)
  }
  for (const [k, o] of overs) {
    if (o.legal < 6 || preds[k] == null) continue
    const actual = bucketOf(o.runs)
    const got = preds[k] === actual ? 10 : Math.abs(preds[k] - actual) === 1 ? 3 : 0
    points += got
    lastMsg = `Last scored over: ${o.runs} runs. You earned ${got} points.`
  }
  return { points, lastMsg }
}

export function derive(balls, match, preds = {}) {
  if (!balls.length) return { empty: true, ...score([], preds), predictKey: null, predictClosedReason: 'Predictions open once play starts.' }
  const last = balls[balls.length - 1]
  const inn = last.innings
  const cur = balls.filter((b) => b.innings === inn)
  const t = inningsTotals(cur)

  const inOver = cur.filter((b) => b.over === last.over)
  const overDone = inOver.filter((b) => b.legal).length >= 6
  const thisOver = overDone ? [] : inOver

  const first = balls.filter((b) => b.innings === 1)
  const target = inn > 1 && match.maxOvers ? inningsTotals(first).runs + 1 : 0

  let summary = null
  if (inn > 1) {
    const prev = balls.filter((b) => b.innings === inn - 1)
    summary = {
      innings: inn - 1, teamId: prev[0].teamId, ...inningsTotals(prev), top: topBatter(prev),
      fours: prev.filter((b) => b.four).length, sixes: prev.filter((b) => b.six).length,
    }
  }

  const nextOver = Math.floor(t.legal / 6) + (t.legal % 6 === 0 ? 0 : 1)
  const closed = !match.maxOvers || nextOver >= match.maxOvers
  const { points, lastMsg } = score(balls, preds)

  return {
    empty: false, inn, teamId: last.teamId, ...t, target, thisOver, lastBall: last, top: topBatter(cur),
    summary, predictKey: closed ? null : `${inn}:${nextOver}`, predictOver: nextOver,
    predictClosedReason: !match.maxOvers ? 'Predictions are only for limited-overs matches.' : 'This is the final over.',
    ballsToLock: 6 - (t.legal % 6 === 0 ? 0 : t.legal % 6), points, lastMsg, seq: last.seq,
    oversLimit: match.maxOvers,
  }
}
