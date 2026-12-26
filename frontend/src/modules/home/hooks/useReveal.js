import { useEffect, useRef, useState } from 'react'

// Hook layer (FE-L03): true once the element has scrolled into view, for the rise-in animations.
// Without IntersectionObserver (old browsers, tests) everything is shown at once.
export function useReveal() {
  const ref = useRef(null)
  const [shown, setShown] = useState(() => typeof IntersectionObserver === 'undefined')

  useEffect(() => {
    if (shown || !ref.current) return undefined
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (entry.isIntersecting) {
          setShown(true)
          observer.disconnect()
        }
      },
      { threshold: 0.2 },
    )
    observer.observe(ref.current)
    return () => observer.disconnect()
  }, [shown])

  return [ref, shown]
}
