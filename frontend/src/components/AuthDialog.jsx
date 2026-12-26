import { useEffect, useRef, useState } from 'react'
import { useAuth } from '../context/AuthContext.jsx'
import Brand from './Brand.jsx'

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
  const label = isSignup ? 'Sign up' : 'Sign in'
  const [show, setShow] = useState(false)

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
    <dialog ref={ref} className="auth" onClose={() => { setDialogOpen(false); setStep('form'); setShow(false); reset() }}>
      <div className="auth-in">
      <aside>
        <Brand />
        <p className="auth-title">Every ball.<br />Every moment.</p>
        <p>Follow the live score, call the next over, and share the match with fans.</p>
        <ul>
          <li><b>Live scores</b>Stay with the match as it unfolds.</li>
          <li><b>Over predictions</b>Make your call before the next over.</li>
          <li><b>Fan community</b>Talk cricket with the crowd.</li>
        </ul>
      </aside>
      <div className="auth-form">
      <button type="button" className="close" onClick={close}>Close</button>
      {step === 'form' ? (
        <form onSubmit={submit}>
          <h2>{isSignup ? 'Create your account' : 'Sign in to Krikbuzz'}</h2>
          {isSignup && <label className="field">Name<input value={form.name} onChange={set('name')} autoComplete="name" required maxLength={60} /></label>}
          <label className="field">Email address<input type="email" placeholder="you@example.com" autoComplete="email" value={form.email} onChange={set('email')} required /></label>
          <label className="field">Password
            <span className="pw">
              <input type={show ? 'text' : 'password'} placeholder="At least 8 characters" autoComplete={isSignup ? 'new-password' : 'current-password'} minLength={8} maxLength={72} value={form.password} onChange={set('password')} required />
              <button type="button" aria-pressed={show} onClick={() => setShow(!show)}>{show ? 'Hide' : 'Show'}</button>
            </span>
          </label>
          <label className="check"><input type="checkbox" checked={remember} onChange={(e) => setRemember(e.target.checked)} /> Remember me for 7 days</label>
          {error && <p className="err" role="alert">{error}</p>}
          <div className="row">
            <button className="go" disabled={busy}>{busy ? 'Please wait…' : label}</button>
            <button type="button" onClick={() => { setIsSignup(!isSignup); reset() }}>{isSignup ? 'I have an account' : 'Create account'}</button>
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
      </div>
      </div>
    </dialog>
  )
}
