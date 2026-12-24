import { useEffect, useRef, useState } from 'react'
import { getJson } from '../api.js'

// Loads every ball so far, then follows the WebSocket. After a drop it reconnects with the last seq,
// and the server replays every missed ball in order before sending live ones.
// The same socket also carries "leaderboard" messages, which are returned as liveBoard.
export default function useMatchFeed(matchId) {
  const [balls, setBalls] = useState([])
  const [connection, setConnection] = useState('connecting')
  const [error, setError] = useState(null)
  const [catchUp, setCatchUp] = useState(0)
  const [liveBoard, setLiveBoard] = useState(null)
  const [chat, setChat] = useState([])
  const [cycle, setCycle] = useState(0)
  const lastSeq = useRef(0)
  const cycleRef = useRef(0)

  useEffect(() => {
    let closed = false
    let ws
    let retry
    let delay = 1000
    let dropped = false
    lastSeq.current = 0
    cycleRef.current = 0
    setCycle(0)
    setBalls([])
    setError(null)
    setLiveBoard(null)
    setChat([])

    const add = (incoming) => {
      const fresh = incoming.filter((b) => b.seq > lastSeq.current)
      if (!fresh.length) return 0
      lastSeq.current = fresh[fresh.length - 1].seq
      setBalls((prev) => [...prev, ...fresh])
      return fresh.length
    }

    const open = () => {
      const proto = location.protocol === 'https:' ? 'wss' : 'ws'
      ws = new WebSocket(`${proto}://${location.host}/ws?matchId=${encodeURIComponent(matchId)}&since=${lastSeq.current}`)
      let replayed = 0
      ws.onopen = () => {
        setConnection('live')
        delay = 1000
      }
      ws.onmessage = (e) => {
        const msg = JSON.parse(e.data)
        // The demo match restarted (or we just joined it): clear, the server sends this replay from ball 1.
        if (msg.type === 'cycle' && msg.cycle !== cycleRef.current) {
          cycleRef.current = msg.cycle
          lastSeq.current = 0
          dropped = false
          setCycle(msg.cycle)
          setBalls([])
          setChat([])
          setCatchUp(0)
          setLiveBoard(null)
        }
        if (msg.type === 'ball' && add([msg]) && dropped) {
          replayed++
          setCatchUp(replayed)
        }
        if (msg.type === 'leaderboard') setLiveBoard(msg.leaderboard)
        if (msg.type === 'chat') setChat((list) => (list.some((m) => m.id === msg.id) ? list : [...list, msg].slice(-100)))
      }
      ws.onclose = () => {
        if (closed) return
        dropped = true
        setConnection('reconnecting')
        retry = setTimeout(open, delay)
        delay = Math.min(delay * 2, 10000)
      }
    }

    getJson(`/api/matches/${encodeURIComponent(matchId)}/balls?since=0`)
      .then((r) => {
        if (closed) return
        add(r.balls)
        open()
      })
      .catch((e) => !closed && (setError(e.message), setConnection('error')))

    return () => {
      closed = true
      clearTimeout(retry)
      ws && ws.close()
    }
  }, [matchId])

  return { balls, connection, error, catchUp, liveBoard, chat, cycle }
}
