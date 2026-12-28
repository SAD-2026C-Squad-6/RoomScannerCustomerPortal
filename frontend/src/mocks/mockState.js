// Small state for mocks that must survive a full page load.
// Going "to Stripe" and back reloads the app, so mock state is kept in sessionStorage
// (falls back to memory where sessionStorage does not exist).

const memory = new Map()

function storage() {
  try {
    return typeof sessionStorage === 'undefined' ? null : sessionStorage
  } catch {
    return null
  }
}

export function readMockState(name, fallback) {
  const store = storage()
  const raw = store ? store.getItem(`mock.${name}`) : memory.get(name)
  return raw ? JSON.parse(raw) : fallback
}

export function writeMockState(name, value) {
  const raw = JSON.stringify(value)
  const store = storage()
  if (store) store.setItem(`mock.${name}`, raw)
  else memory.set(name, raw)
}

export function clearMockState(name) {
  storage()?.removeItem(`mock.${name}`)
  memory.delete(name)
}
