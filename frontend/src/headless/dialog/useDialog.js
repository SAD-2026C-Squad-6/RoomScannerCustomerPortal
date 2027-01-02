import { useEffect, useRef, useState } from 'react'

// Everything inside the window that the Tab key can reach.
const FOCUSABLE =
  'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])'

// Headless hook (behaviour only, no look) for a modal window, written from scratch (no library):
//   - Escape closes it, and so does a click outside, unless canClose is false (e.g. while deleting)
//   - Tab and Shift+Tab go round inside the window and never reach the page behind it
//   - the focus moves into the window when it opens, and goes back to what opened it when it closes
//   onClose   the module's function that closes the window
//   canClose  false while the window must stay open
export function useDialog({ onClose, canClose = true }) {
  const panelRef = useRef(null)
  // Read while rendering, before a button inside takes the focus with autoFocus: this is what opened the window.
  const [opener] = useState(() => document.activeElement)
  // In development, StrictMode runs each effect twice: this remembers where the focus was inside the window.
  const focusedInside = useRef(null)

  // Opening: the focus goes into the window. Closing: it goes back to what opened it, if that is still on the page.
  useEffect(() => {
    const panel = panelRef.current
    if (focusedInside.current) focusedInside.current.focus()
    else if (!panel.contains(document.activeElement)) panel.focus() // nothing inside has autoFocus: the window itself
    return () => {
      focusedInside.current = panel.contains(document.activeElement) ? document.activeElement : null
      if (opener?.isConnected) opener.focus()
    }
  }, [opener])

  // Escape closes the window; Tab and Shift+Tab go round inside it.
  useEffect(() => {
    const onKey = (event) => {
      if (event.key === 'Escape') {
        if (canClose) onClose()
        return
      }
      if (event.key !== 'Tab') return
      const panel = panelRef.current
      const items = [...panel.querySelectorAll(FOCUSABLE)]
      if (items.length === 0) {
        event.preventDefault()
        panel.focus()
        return
      }
      const first = items[0]
      const last = items[items.length - 1]
      // The panel itself can hold the focus (tabIndex -1, e.g. after a click on its text): that is not "on an item".
      const isInside = document.activeElement !== panel && panel.contains(document.activeElement)
      // Shift+Tab on the first item goes to the last one; Tab on the last item goes back to the first one.
      if (event.shiftKey && (document.activeElement === first || !isInside)) {
        event.preventDefault() // stop the browser's own move, which would leave the window
        last.focus()
      } else if (!event.shiftKey && (document.activeElement === last || !isInside)) {
        event.preventDefault()
        first.focus()
      }
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [onClose, canClose])

  // A click on the dark area around the window closes it, like Escape.
  const onBackdropClick = () => {
    if (canClose) onClose()
  }

  return { panelRef, onBackdropClick }
}
