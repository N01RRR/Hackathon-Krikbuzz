import { Link, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext.jsx'
import useTheme from '../hooks/useTheme.js'

export default function Header() {
  const { user, logout, requireLogin } = useAuth()
  const { theme, toggle } = useTheme()
  const navigate = useNavigate()

  const onUser = () => {
    if (!user) return requireLogin()
    logout()
    navigate('/')
  }

  return (
    <header>
      <b>Krikbuzz Live</b>
      <Link to="/"><button>Matches</button></Link>
      <button onClick={() => !requireLogin() && navigate('/profile')}>Profile</button>
      {user?.admin && <Link to="/admin"><button>Admin</button></Link>}
      <button onClick={toggle}>{theme === 'dark' ? '☀️ Light' : '🌙 Dark'}</button>
      <button onClick={onUser}>{user ? 'Log out' : 'Log in'}</button>
    </header>
  )
}
