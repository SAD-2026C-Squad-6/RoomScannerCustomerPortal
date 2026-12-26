import { useEffect, useRef } from 'react'

// Hook layer (FE-L03): tilts an element in 3D towards the pointer.
// It writes CSS variables (--rs-tilt-x, --rs-tilt-y, --rs-glare-x, --rs-glare-y) on the element, so moving the
// mouse never re-renders React. Off on touch screens and when the customer asks for less motion.
export function useTilt(maxDegrees = 10) {
  const ref = useRef(null)

  useEffect(() => {
    const element = ref.current
    if (!element || typeof window.matchMedia !== 'function') return undefined
    const still = window.matchMedia('(prefers-reduced-motion: reduce)').matches
    const fine = window.matchMedia('(hover: hover) and (pointer: fine)').matches
    if (still || !fine) return undefined

    let frame = 0
    const move = (event) => {
      const box = element.getBoundingClientRect()
      const x = (event.clientX - box.left) / box.width // 0 … 1
      const y = (event.clientY - box.top) / box.height
      cancelAnimationFrame(frame)
      frame = requestAnimationFrame(() => {
        element.style.setProperty('--rs-tilt-x', `${((x - 0.5) * maxDegrees * 2).toFixed(2)}deg`)
        element.style.setProperty('--rs-tilt-y', `${((0.5 - y) * maxDegrees * 2).toFixed(2)}deg`)
        element.style.setProperty('--rs-glare-x', `${(x * 100).toFixed(1)}%`)
        element.style.setProperty('--rs-glare-y', `${(y * 100).toFixed(1)}%`)
        element.dataset.tilting = 'true'
      })
    }
    const leave = () => {
      cancelAnimationFrame(frame)
      element.style.setProperty('--rs-tilt-x', '0deg')
      element.style.setProperty('--rs-tilt-y', '0deg')
      delete element.dataset.tilting
    }
    element.addEventListener('pointermove', move)
    element.addEventListener('pointerleave', leave)
    return () => {
      cancelAnimationFrame(frame)
      element.removeEventListener('pointermove', move)
      element.removeEventListener('pointerleave', leave)
    }
  }, [maxDegrees])

  return ref
}
