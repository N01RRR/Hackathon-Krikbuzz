// Original crest colours made from the team name, so every team gets a stable look. No official logos.
export function teamStyle(team) {
  let h = 0
  for (const c of team.name) h = (h * 31 + c.charCodeAt(0)) % 360
  return { bg: `hsl(${h} 55% 32%)`, shield: `hsl(${h} 60% 18%)`, crestBg: `hsl(${h} 60% 38%)`, crestInk: '#fff' }
}
