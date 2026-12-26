import { Link, NavLink, useNavigate } from 'react-router-dom'
import { useAuth } from '../context/AuthContext.jsx'
import useTheme from '../hooks/useTheme.js'
import Brand from './Brand.jsx'
import Icon from './Icon.jsx'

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
    <header className="top">
      <div className="top-in">
        <Link to="/" className="top-brand" aria-label="Krikbuzz home"><Brand /></Link>
        <nav aria-label="Main">
          <NavLink to="/" end className="navbtn"><Icon name="grid" /><span>Matches</span></NavLink>
          <button className="navbtn" onClick={() => !requireLogin() && navigate('/profile')}><Icon name="user" /><span>Profile</span></button>
          {user?.admin && <NavLink to="/admin" className="navbtn"><Icon name="shield" /><span>Admin</span></NavLink>}
        </nav>
        <button className="iconbtn" onClick={toggle} aria-label={theme === 'dark' ? 'Switch to light theme' : 'Switch to dark theme'}>
          <Icon name={theme === 'dark' ? 'sun' : 'moon'} />
        </button>
        <button className="signbtn" onClick={onUser}><Icon name={user ? 'logout' : 'login'} />{user ? 'Log out' : 'Sign in'}</button>
      </div>
    </header>
  )
}
