import { useCallback, useEffect, useState } from 'react'
import { getJson, postJson } from '../api.js'

// Predictions and the leaderboard come from the server. liveBoard is the pushed update after each scored over.
export default function usePredictions(matchId, userId, liveBoard, cycle) {
  const [mine, setMine] = useState([])
  const [board, setBoard] = useState([])
  const [error, setError] = useState('')

  const loadMine = useCallback(() => {
    if (!userId) return setMine([])
    getJson(`/api/matches/${matchId}/predictions/mine`).then((r) => setMine(r.predictions)).catch(() => {})
  }, [matchId, userId, cycle])

  // Nothing from the previous account may stay on screen.
  useEffect(() => {
    setMine([])
    setError('')
    loadMine()
  }, [loadMine])
  useEffect(() => {
    getJson(`/api/matches/${matchId}/leaderboard`).then((r) => setBoard(r.leaderboard)).catch(() => {})
  }, [matchId, cycle])
  useEffect(() => {
    if (!liveBoard) return
    setBoard(liveBoard)
    loadMine()
  }, [liveBoard, loadMine])

  const predict = async (innings, over, bucket) => {
    setError('')
    try {
      await postJson(`/api/matches/${matchId}/predictions`, { innings, over, bucket })
    } catch (e) {
      setError(e.message)
    }
    loadMine()
  }

  return { mine, board, error, predict }
}
