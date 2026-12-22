import { teamStyle } from '../lib/teams.js'

export default function MatchBanner({ home, away }) {
  const h = teamStyle(home)
  const a = teamStyle(away)
  return (
    <svg className="ban" viewBox="0 0 600 200" role="img" aria-label={`${home.name} versus ${away.name}`}>
      <path fill={h.bg} d="M0 0H340L260 200H0z" />
      <path fill={a.bg} d="M340 0H600V200H260z" />
      <path stroke="#fff" strokeWidth="6" d="M340 0 260 200" />
      <g strokeWidth="5" stroke="#fff">
        <path fill={h.shield} d="M90 30h110v70q-5 35-55 52-50-17-55-52z" />
        <path fill={a.shield} d="M400 30h110v70q-5 35-55 52-50-17-55-52z" />
      </g>
      <g fill="#fff" textAnchor="middle" fontFamily="Barlow Condensed,sans-serif" fontWeight="700">
        <g fontSize="44">
          <text x="145" y="100">{home.code}</text>
          <text x="455" y="100">{away.code}</text>
        </g>
        <g fontSize="20">
          <text x="145" y="185">{home.name}</text>
          <text x="455" y="185">{away.name}</text>
        </g>
        <circle cx="300" cy="100" r="34" fill="#c4162f" stroke="#fff" strokeWidth="4" />
        <text x="300" y="111" fontSize="32">VS</text>
      </g>
    </svg>
  )
}
