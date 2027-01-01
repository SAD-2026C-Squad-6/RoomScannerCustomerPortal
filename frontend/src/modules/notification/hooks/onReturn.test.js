import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { onReturn } from './onReturn'

const showTab = () => document.dispatchEvent(new Event('visibilitychange'))
const focusWindow = () => window.dispatchEvent(new Event('focus'))

describe('onReturn', () => {
  let load
  let stop
  beforeEach(() => {
    vi.useFakeTimers()
    load = vi.fn()
    stop = onReturn(load)
  })
  afterEach(() => {
    stop()
    vi.restoreAllMocks()
    vi.useRealTimers()
  })

  it('loads when the tab is shown, and when a visible window gets the focus', () => {
    showTab()
    expect(load).toHaveBeenCalledTimes(1)
    vi.advanceTimersByTime(5_000)
    focusWindow()
    expect(load).toHaveBeenCalledTimes(2)
    vi.advanceTimersByTime(5_000)
    focusWindow()
    expect(load).toHaveBeenCalledTimes(3)
  })

  it.each([
    ['the tab first', showTab, focusWindow],
    ['the window first', focusWindow, showTab],
  ])('loads once when one return fires both events: %s', (_, first, second) => {
    first()
    vi.advanceTimersByTime(100)
    second()
    expect(load).toHaveBeenCalledTimes(1)
  })

  it('does not load in a hidden tab, or after it was stopped', () => {
    const visibility = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden')
    showTab()
    focusWindow()
    visibility.mockReturnValue('visible')
    stop()
    showTab()
    focusWindow()
    expect(load).not.toHaveBeenCalled()
  })
})
