// Small fetch helper. Errors carry the server's own message when there is one.
export async function getJson(path) {
  const res = await fetch(path)
  if (!res.ok) {
    let msg = `Request failed (${res.status})`
    try {
      msg = (await res.json()).error || msg
    } catch { /* body was not JSON */ }
    throw new Error(msg)
  }
  return res.json()
}
