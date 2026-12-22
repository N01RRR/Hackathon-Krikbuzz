import { createContext, useContext, useState } from 'react'

const AuthContext = createContext(null)
export const useAuth = () => useContext(AuthContext)

// Fake auth for Task 2. Task 3 replaces login/logout with real API calls and JWTs.
export function AuthProvider({ children }) {
  const [user, setUser] = useState(null)
  const [dialogOpen, setDialogOpen] = useState(false)

  const login = ({ email, name }) => {
    setUser({ name: name || email.split('@')[0], admin: email.startsWith('admin') })
    setDialogOpen(false)
  }
  const logout = () => setUser(null)
  // Returns true when the visitor is blocked and the login dialog was opened.
  const requireLogin = () => {
    if (user) return false
    setDialogOpen(true)
    return true
  }

  return (
    <AuthContext.Provider value={{ user, login, logout, requireLogin, dialogOpen, setDialogOpen }}>
      {children}
    </AuthContext.Provider>
  )
}
