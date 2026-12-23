// Fetch helpers. They add the login token and handle an expired token for you.
const KEY = 'kb-token'

export const tokenStore = {
  get() { try { return localStorage.getItem(KEY) } catch { return null } },
  set(t) { try { localStorage.setItem(KEY, t) } catch { /* storage unavailable */ } },
  clear() { try { localStorage.removeItem(KEY) } catch { /* ignore */ } },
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
export const postJson = (path, body, opts) => request(path, { method: 'POST', body, ...opts })
