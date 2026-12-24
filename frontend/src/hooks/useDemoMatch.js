import { useEffect, useState } from 'react'
import { getJson } from '../api.js'

// The demo match's status and score, refreshed every few seconds.
export default function useDemoMatch(enabled = true) {
  const [state, setState] = useState({ loading: true, match: null })

  useEffect(() => {
    if (!enabled) return
    let active = true
    const load = () =>
      getJson('/api/matches/demo')
        .then((match) => active && setState({ loading: false, match }))
        .catch(() => active && setState((s) => ({ ...s, loading: false })))
    load()
    const t = setInterval(load, 3000)
    return () => {
      active = false
      clearInterval(t)
    }
  }, [enabled])

  return state
}
