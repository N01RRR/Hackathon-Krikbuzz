import { useEffect, useRef, useState } from 'react'
import { useAuth } from '../context/AuthContext.jsx'

export default function AuthDialog() {
  const { dialogOpen, setDialogOpen, login, signup, verify, resend } = useAuth()
  const ref = useRef(null)
  const [step, setStep] = useState('form') // 'form' or 'code'
  const [isSignup, setIsSignup] = useState(false)
  const [form, setForm] = useState({ name: '', email: '', password: '' })
  const [code, setCode] = useState('')
  const [remember, setRemember] = useState(false)
  const [error, setError] = useState('')
  const [info, setInfo] = useState('')
  const [busy, setBusy] = useState(false)
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value })
  const label = isSignup ? 'Sign up' : 'Log in'

  useEffect(() => {
    const d = ref.current
    if (dialogOpen && !d.open) d.showModal()
    if (!dialogOpen && d.open) d.close()
  }, [dialogOpen])

  const reset = () => {
    setError('')
    setInfo('')
  }

  const submit = async (e) => {
    e.preventDefault()
    setBusy(true)
    reset()
    try {
      if (isSignup) {
        const r = await signup(form.name, form.email, form.password, remember)
        if (!r.token) {
          setInfo(r.message)
          setCode('')
          setStep('code')
        }
      } else {
        await login(form.email, form.password, remember)
      }
    } catch (err) {
      if (err.code === 'EMAIL_NOT_CONFIRMED') {
        setInfo('Enter the 6-digit code we emailed you. If it has expired, ask for a new one.')
        setCode('')
        setStep('code')
      } else {
        setError(err.message)
      }
    } finally {
      setBusy(false)
    }
  }

  const submitCode = async (e) => {
    e.preventDefault()
    setBusy(true)
    reset()
    try {
      await verify(form.email, code, remember)
      setStep('form')
    } catch (err) {
      setError(err.message)
    } finally {
      setBusy(false)
    }
  }

  const sendAgain = async () => {
    reset()
    try {
      const r = await resend(form.email)
      setInfo(r.message)
    } catch (err) {
      setError(err.message)
    }
  }

  const close = () => setDialogOpen(false)

  return (
    <dialog ref={ref} onClose={() => { setDialogOpen(false); setStep('form'); reset() }}>
      {step === 'form' ? (
        <form onSubmit={submit}>
          <h2>{label}</h2>
          {isSignup && <input aria-label="Name" placeholder="Name" value={form.name} onChange={set('name')} required maxLength={60} />}
          <input type="email" aria-label="Email" placeholder="Email" value={form.email} onChange={set('email')} required />
          <input type="password" aria-label="Password" placeholder="Password, 8 or more characters" minLength={8} maxLength={72} value={form.password} onChange={set('password')} required />
          <label><input type="checkbox" checked={remember} onChange={(e) => setRemember(e.target.checked)} /> Remember me for 7 days</label>
          {error && <p className="err" role="alert">{error}</p>}
          <div className="row">
            <button className="go" disabled={busy}>{busy ? 'Please wait…' : label}</button>
            <button type="button" onClick={() => { setIsSignup(!isSignup); reset() }}>{isSignup ? 'I have an account' : 'Create account'}</button>
            <button type="button" onClick={close}>Cancel</button>
          </div>
        </form>
      ) : (
        <form onSubmit={submitCode}>
          <h2>Verify your email</h2>
          {info && <p role="status">{info}</p>}
          <input
            aria-label="6-digit verification code" placeholder="123456" inputMode="numeric" autoComplete="one-time-code"
            pattern="[0-9]{6}" maxLength={6} value={code} onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))} required
          />
          {error && <p className="err" role="alert">{error}</p>}
          <div className="row">
            <button className="go" disabled={busy || code.length !== 6}>{busy ? 'Checking…' : 'Verify'}</button>
            <button type="button" onClick={sendAgain}>Send a new code</button>
            <button type="button" onClick={() => { setStep('form'); reset() }}>Back</button>
          </div>
          <p className="mute">Check your spam folder if it does not arrive within a minute.</p>
        </form>
      )}
    </dialog>
  )
}
