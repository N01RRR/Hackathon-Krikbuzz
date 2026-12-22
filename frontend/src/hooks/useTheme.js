import { useState } from 'react'

const systemDark = () => matchMedia('(prefers-color-scheme: dark)').matches

export default function useTheme() {
  const [theme, setTheme] = useState(() => {
    let saved = null
    try { saved = localStorage.getItem('kb-theme') } catch { /* storage unavailable */ }
    const t = saved || (systemDark() ? 'dark' : 'light')
    document.documentElement.dataset.theme = t
    return t
  })
  const toggle = () => {
    const t = theme === 'dark' ? 'light' : 'dark'
    document.documentElement.dataset.theme = t
    try { localStorage.setItem('kb-theme', t) } catch { /* ignore */ }
    setTheme(t)
  }
  return { theme, toggle }
}
