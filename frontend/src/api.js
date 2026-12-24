// Fetch helpers. They add the login token and handle an expired token for you.
const KEY = 'kb-token'

// Each tab keeps its own login, so logging in as someone else in another tab cannot change who this tab is.
// Only a "Remember me" login is shared with new tabs.
const safe = (fn) => { try { return fn() } catch { return null /* storage unavailable */ } }

export const tokenStore = {
  get() {
    const own = safe(() => sessionStorage.getItem(KEY))
    if (own !== null) return own || null // '' means this tab logged out
    const last = safe(() => localStorage.getItem(KEY))
    safe(() => sessionStorage.setItem(KEY, last || ''))
    return last
  },
  // The token lasts as long as the tab, unless "Remember me" also saves it for later visits.
  set(t, remember) {
    safe(() => sessionStorage.setItem(KEY, t))
    if (remember) safe(() => localStorage.setItem(KEY, t))
  },
  clear() {
    const mine = safe(() => sessionStorage.getItem(KEY))
    safe(() => sessionStorage.setItem(KEY, ''))
    // Leave another tab's newer login alone.
    safe(() => localStorage.getItem(KEY) === mine && localStorage.removeItem(KEY))
  },
}

async function request(path, { method = 'GET', body, auth = true } = {}) {
  const send = (useToken) => {
    const headers = {}
    const token = tokenStore.get()
    if (body) headers['Content-Type'] = 'application/json'
    if (useToken && token) headers.Authorization = `Bearer ${token}`
    return fetch(path, { method, headers, body: body ? JSON.stringify(body) : undefined })
  }
  let res = await send(auth)
  // An old or expired token makes even public pages fail, so drop it and try once as a visitor.
  if (res.status === 401 && auth && tokenStore.get()) {
    tokenStore.clear()
    window.dispatchEvent(new Event('kb-auth-expired'))
    res = await send(false)
  }
  const data = await res.json().catch(() => null)
  if (!res.ok) {
    const err = new Error(data?.error || `Request failed (${res.status})`)
    err.status = res.status
    err.code = data?.code
    throw err
  }
  return data
}

export const getJson = (path) => request(path)
export const putJson = (path, body) => request(path, { method: 'PUT', body })
export const deleteJson = (path) => request(path, { method: 'DELETE' })
export const postJson = (path, body, opts) => request(path, { method: 'POST', body, ...opts })
