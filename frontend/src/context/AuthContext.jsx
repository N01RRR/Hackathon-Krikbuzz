import { createContext, useContext, useEffect, useState } from 'react'
import { getJson, postJson, tokenStore } from '../api.js'

const AuthContext = createContext(null)
export const useAuth = () => useContext(AuthContext)

const withAdmin = (u) => ({ ...u, admin: u.role === 'admin' })

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null)
  const [ready, setReady] = useState(false) // false until we know whether a saved token is still valid
  const [dialogOpen, setDialogOpen] = useState(false)

  useEffect(() => {
    if (!tokenStore.get()) return setReady(true)
    getJson('/api/auth/me')
      .then((u) => setUser(withAdmin(u)))
      .catch(() => tokenStore.clear())
      .finally(() => setReady(true))
  }, [])

  useEffect(() => {
    const expired = () => setUser(null)
    window.addEventListener('kb-auth-expired', expired)
    return () => window.removeEventListener('kb-auth-expired', expired)
  }, [])

  const adopt = (r) => {
    tokenStore.set(r.token)
    setUser(withAdmin(r.user))
    setDialogOpen(false)
  }
  const login = async (email, password) => adopt(await postJson('/api/auth/login', { email, password }, { auth: false }))
  // With email confirmation on, signup returns a message and no token.
  const signup = async (name, email, password) => {
    const r = await postJson('/api/auth/signup', { name, email, password }, { auth: false })
    if (r.token) adopt(r)
    return r
  }
  // Checks the emailed 6-digit code. On success the user is verified and logged in.
  const verify = async (email, code) => adopt(await postJson('/api/auth/verify', { email, code }, { auth: false }))
  const resend = (email) => postJson('/api/auth/resend-confirmation', { email }, { auth: false })
  const logout = () => {
    tokenStore.clear()
    setUser(null)
  }
  // Returns true when the visitor is blocked and the login dialog was opened.
  const requireLogin = () => {
    if (user) return false
    setDialogOpen(true)
    return true
  }

  return (
    <AuthContext.Provider value={{ user, ready, login, signup, verify, resend, logout, requireLogin, dialogOpen, setDialogOpen }}>
      {children}
    </AuthContext.Provider>
  )
}
