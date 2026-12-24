import { useEffect, useState } from 'react'
import { getJson } from '../api.js'

// One request shared by every banner. An empty or failed answer is asked again next time.
let request
const load = () =>
  (request ??= getJson('/api/teams/logos')
    .then((logos) => {
      if (!Object.keys(logos).length) request = undefined
      return logos
    })
    .catch(() => {
      request = undefined
      return {}
    }))

export default function useTeamLogos() {
  const [logos, setLogos] = useState({})
  useEffect(() => {
    let active = true
    load().then((l) => active && setLogos(l))
    return () => {
      active = false
    }
  }, [])
  return (team) => logos[team.name.trim().toLowerCase()]
}
