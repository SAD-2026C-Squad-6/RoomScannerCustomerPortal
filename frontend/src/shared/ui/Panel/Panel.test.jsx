import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { Panel } from './Panel'

afterEach(cleanup)

describe('Panel', () => {
  it('is a section with the page padding by default', () => {
    render(<Panel aria-label="Box">Text</Panel>)
    const box = screen.getByRole('region', { name: 'Box' })
    expect(box.className).toContain('p-6')
  })

  it("has the smaller card padding with padded='sm', as the element it is given", () => {
    render(<Panel as="article" padded="sm">Card</Panel>)
    const card = screen.getByRole('article')
    expect(card.className).toContain('p-5')
    expect(card.className).not.toContain('p-6')
  })

  it('has no padding with padded={false}, for content that touches the edges', () => {
    render(<Panel as="article" padded={false}>Image</Panel>)
    expect(screen.getByRole('article').className).toContain('overflow-hidden')
    expect(screen.getByRole('article').className).not.toMatch(/\bp-\d/)
  })
})
