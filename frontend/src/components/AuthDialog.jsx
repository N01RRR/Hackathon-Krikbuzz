import { useEffect, useRef, useState } from 'react'
import { useAuth } from '../context/AuthContext.jsx'

export default function AuthDialog() {
  const { dialogOpen, setDialogOpen, login } = useAuth()
  const ref = useRef(null)
  const [signup, setSignup] = useState(false)
  const [form, setForm] = useState({ name: '', email: '', password: '' })
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value })
  const label = signup ? 'Sign up' : 'Log in'

  useEffect(() => {
    const d = ref.current
    if (dialogOpen && !d.open) d.showModal()
    if (!dialogOpen && d.open) d.close()
  }, [dialogOpen])

  const submit = (e) => {
    e.preventDefault()
    login({ email: form.email, name: signup ? form.name : '' })
  }

  return (
    <dialog ref={ref} onClose={() => setDialogOpen(false)}>
      <form onSubmit={submit}>
        <h2>{label}</h2>
        {signup && <input aria-label="Name" placeholder="Name" value={form.name} onChange={set('name')} required />}
        <input type="email" aria-label="Email" placeholder="Email" value={form.email} onChange={set('email')} required />
        <input type="password" aria-label="Password" placeholder="Password, 8 or more characters" minLength={8} value={form.password} onChange={set('password')} required />
        <div className="row">
          <button className="go">{label}</button>
          <button type="button" onClick={() => setSignup(!signup)}>{signup ? 'I have an account' : 'Create account'}</button>
          <button type="button" onClick={() => setDialogOpen(false)}>Cancel</button>
        </div>
        <p className="mute">Prototype: any details work. An email starting with “admin” previews the admin role.</p>
      </form>
    </dialog>
  )
}
