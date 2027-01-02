import { useState } from 'react'
import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { DialogUI } from './DialogUI'

afterEach(cleanup)

// A window like the ones the modules build: a title, two buttons, and the module's own look.
function Window({ onClose = () => {}, canClose = true }) {
  return (
    <DialogUI labelledBy="t" onClose={onClose} canClose={canClose} className="max-w-2xl">
      <h2 id="t">Delete this review?</h2>
      <button type="button" autoFocus>Cancel</button>
      <button type="button">Delete</button>
    </DialogUI>
  )
}

// A page with the button that opens the window.
function Page() {
  const [isOpen, setIsOpen] = useState(false)
  return (
    <>
      <button type="button" onClick={() => setIsOpen(true)}>Open</button>
      {isOpen && <Window onClose={() => setIsOpen(false)} />}
    </>
  )
}

const press = (key, shiftKey = false) => fireEvent.keyDown(document, { key, shiftKey })

describe('DialogUI', () => {
  it('is a named dialog with the look the module gives', () => {
    render(<Window />)
    const dialog = screen.getByRole('dialog', { name: 'Delete this review?' })
    expect(dialog.getAttribute('aria-modal')).toBe('true')
    expect(dialog.className).toContain('max-w-2xl')
  })

  it('closes with Escape and with a click outside, but not with a click inside', () => {
    const onClose = vi.fn()
    render(<Window onClose={onClose} />)
    fireEvent.click(screen.getByRole('dialog'))
    expect(onClose).not.toHaveBeenCalled()
    press('Escape')
    fireEvent.click(screen.getByRole('dialog').parentElement)
    expect(onClose).toHaveBeenCalledTimes(2)
  })

  it('stays open while canClose is false', () => {
    const onClose = vi.fn()
    render(<Window onClose={onClose} canClose={false} />)
    press('Escape')
    fireEvent.click(screen.getByRole('dialog').parentElement)
    expect(onClose).not.toHaveBeenCalled()
  })

  it('keeps Tab and Shift+Tab inside the window', () => {
    render(<Window />)
    const cancel = screen.getByRole('button', { name: 'Cancel' })
    const remove = screen.getByRole('button', { name: 'Delete' })
    expect(document.activeElement).toBe(cancel)

    remove.focus()
    press('Tab')
    expect(document.activeElement).toBe(cancel) // after the last one, back to the first
    press('Tab', true)
    expect(document.activeElement).toBe(remove) // before the first one, round to the last
  })

  it('keeps the focus inside when the window itself has it, as after a click on its text', () => {
    render(<Window />)
    const dialog = screen.getByRole('dialog')
    const cancel = screen.getByRole('button', { name: 'Cancel' })
    const remove = screen.getByRole('button', { name: 'Delete' })

    dialog.focus()
    press('Tab', true)
    expect(document.activeElement).toBe(remove) // Shift+Tab goes to the last item, not out of the window
    dialog.focus()
    press('Tab')
    expect(document.activeElement).toBe(cancel)
  })

  it('gives the focus back to the button that opened it', () => {
    render(<Page />)
    const open = screen.getByRole('button', { name: 'Open' })
    open.focus()
    fireEvent.click(open)
    expect(document.activeElement).toBe(screen.getByRole('button', { name: 'Cancel' }))

    press('Escape')
    expect(screen.queryByRole('dialog')).toBeNull()
    expect(document.activeElement).toBe(open)
  })
})
