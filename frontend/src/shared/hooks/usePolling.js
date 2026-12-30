import { useEffect, useRef, useState } from 'react'
import { byHand } from '../http/session'

// Common hook (FE-M01): asks the backend again and again until there is a final answer (payment pages, #43 §3.3).
// Every 2 s for the first 30 s, then every 5 s, for at most 2 minutes. It pauses while the tab is hidden, and asks
// once when the tab is shown again.
//
//   ask()              gets the answer (a promise)
//   isPending(answer)  true while the answer is not final yet
//   isEnabled          false = do not ask at all

const FAST_MS = 2_000
const SLOW_MS = 5_000
const FAST_UNTIL_MS = 30_000
const STOP_AFTER_MS = 120_000

const PASSING = [408, 429]
const isLasting = (error) => error.status >= 400 && error.status < 500 && !PASSING.includes(error.status)

const NOTHING_YET = { answer: null, error: null, hasTimedOut: false }

export function usePolling({ ask, isPending, isEnabled = true }) {
  const [state, setState] = useState(NOTHING_YET)
  const [round, setRound] = useState(0) // "Check again" starts a new round
  const latest = useRef({ ask, isPending })
  useEffect(() => {
    latest.current = { ask, isPending }
  })

  useEffect(() => {
    if (!isEnabled) return undefined
    let timer
    let waited = 0
    let isAsking = false
    let isOver = false

    const checkNow = async () => {
      if (isAsking || isOver) return
      isAsking = true
      let answer = null
      let error = null
      try {
        answer = await latest.current.ask()
      } catch (failure) {
        error = failure
      }
      isAsking = false
      if (isOver) return // the page was left meanwhile

      // A server or network problem can pass, so keep asking. A 4xx (e.g. not found) will not change, except a
      // timeout (408) or "too many requests" (429): those pass too.
      const isFinal = error ? isLasting(error) : !latest.current.isPending(answer)
      const hasTimedOut = !isFinal && waited >= STOP_AFTER_MS
      isOver = isFinal || hasTimedOut
      setState((before) => ({ answer: answer ?? before.answer, error: isFinal ? error : null, hasTimedOut }))
      if (!isOver && !document.hidden) {
        // After a 429, wait at least as long as Retry-After asks.
        const wait = Math.max(waited < FAST_UNTIL_MS ? FAST_MS : SLOW_MS, (error?.retryAfterSeconds ?? 0) * 1000)
        waited += wait
        timer = setTimeout(checkNow, wait)
      }
    }

    const onVisibilityChange = () => {
      clearTimeout(timer)
      if (!document.hidden) checkNow()
    }
    document.addEventListener('visibilitychange', onVisibilityChange)
    checkNow()
    return () => {
      isOver = true
      clearTimeout(timer)
      document.removeEventListener('visibilitychange', onVisibilityChange)
    }
  }, [isEnabled, round])

  const checkAgain = byHand(() => {
    setState(NOTHING_YET)
    setRound((n) => n + 1)
  })
  return { ...state, checkAgain }
}
