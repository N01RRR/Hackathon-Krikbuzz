import { useEffect, useState } from 'react'

// A fan's picture, or the first letter of their name when there is none.
export default function Avatar({ uid, version, name, big = false }) {
  const [broken, setBroken] = useState(false)
  useEffect(() => setBroken(false), [uid, version])
  const cls = `avatar${big ? ' big' : ''}`
  if (!uid || !version || broken)
    return <span className={cls} aria-hidden="true">{(name || '?').trim().charAt(0).toUpperCase()}</span>
  return <img className={cls} src={`/api/users/${uid}/avatar?v=${version}`} alt="" onError={() => setBroken(true)} />
}
