const SAME_RETURN = 1_000 // in ms

// Runs load() each time the customer comes back to the page, and gives back a function that stops this.
// There are two ways back: the tab is shown again (visibilitychange), or the window was visible all the time, next to
// another one, and gets the focus. Switching tabs fires both events, so the second one is skipped.
export function onReturn(load) {
  let last = { type: null, time: 0 }
  const handle = ({ type }) => {
    if (document.visibilityState !== 'visible') return
    if (type !== last.type && Date.now() - last.time < SAME_RETURN) return
    last = { type, time: Date.now() }
    load()
  }
  document.addEventListener('visibilitychange', handle)
  window.addEventListener('focus', handle)
  return () => {
    document.removeEventListener('visibilitychange', handle)
    window.removeEventListener('focus', handle)
  }
}
