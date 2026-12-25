import { useCallback, useEffect, useState } from 'react'
import { getJson } from '../api.js'

// Live matches from our own API. Checks again every 15 seconds.
export default function useMatches() {
  const [state, setState] = useState({ loading: true, error: null, matches: [] })

  const load = useCallback(async () => {
    try {
      // The demo has its own card, so it is left out of the real matches.
      const matches = (await getJson('/api/matches')).filter((m) => m.id !== 'demo')
      setState({ loading: false, error: null, matches })
    } catch (e) {
      setState((s) => ({ ...s, loading: false, error: e.message }))
    }
  }, [])

  useEffect(() => {
    load()
    const t = setInterval(load, 15000)
    return () => clearInterval(t)
  }, [load])

  return { ...state, retry: load }
}
