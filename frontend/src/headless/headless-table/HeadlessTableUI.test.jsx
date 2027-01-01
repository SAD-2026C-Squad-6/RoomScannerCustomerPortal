import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { HeadlessTableUI } from './HeadlessTableUI'

// A tiny template, like the ones business modules pass: one item, the shared context and the actions.
function HotelRow({ item, actions, context }) {
  return <button onClick={() => actions.onOpen(item)}>{`${item.name} in ${context.city}`}</button>
}
const HOTELS = [{ id: 'h1', name: 'Harborview' }, { id: 'h2', name: 'Bondi Coast' }]

afterEach(cleanup)

describe('HeadlessTableUI', () => {
  it('renders the template once per item, with the shared context and the actions', () => {
    const onOpen = vi.fn()
    render(<HeadlessTableUI label="Hotels" data={HOTELS} getKey={(hotel) => hotel.id} RowTemplate={HotelRow}
      rowContext={{ city: 'Sydney' }} rowActions={{ onOpen }} />)

    expect(within(screen.getByRole('list', { name: 'Hotels' })).getAllByRole('listitem')).toHaveLength(2)
    fireEvent.click(screen.getByRole('button', { name: 'Bondi Coast in Sydney' }))
    expect(onOpen).toHaveBeenCalledWith(HOTELS[1])
  })

  it('shows the empty text instead of a list, or nothing when there is none', () => {
    render(<HeadlessTableUI label="Hotels" data={[]} RowTemplate={HotelRow} emptyText="No hotels found." />)
    expect(screen.getByText('No hotels found.')).toBeTruthy()
    expect(screen.queryByRole('list')).toBeNull()
    cleanup()

    const { container } = render(<HeadlessTableUI data={[]} RowTemplate={HotelRow} />)
    expect(container.innerHTML).toBe('')
  })

  it('lets the page choose the layout', () => {
    render(<HeadlessTableUI label="Hotels" data={HOTELS} getKey={(hotel) => hotel.id} RowTemplate={HotelRow}
      rowContext={{ city: 'Sydney' }} layout="list" />)
    expect(screen.getByRole('list', { name: 'Hotels' }).className).toContain('flex-col')
  })
})

describe('HeadlessTableUI · Load more', () => {
  const more = (fields) => ({ hasMore: true, isLoading: false, onLoadMore: vi.fn(), loadingText: 'Loading more hotels…', ...fields })

  it('draws the button under the list, and calls the module to load the next page', () => {
    const loadMore = more()
    render(<HeadlessTableUI label="Hotels" data={HOTELS} getKey={(hotel) => hotel.id} RowTemplate={HotelRow}
      rowContext={{ city: 'Sydney' }} rowActions={{ onOpen: vi.fn() }} loadMore={loadMore} />)
    fireEvent.click(screen.getByRole('button', { name: 'Load more' }))
    expect(loadMore.onLoadMore).toHaveBeenCalledTimes(1)
  })

  it('while loading, shows the loading text and can not be clicked; an error shows above the button', () => {
    render(<HeadlessTableUI label="Hotels" data={HOTELS} getKey={(hotel) => hotel.id} RowTemplate={HotelRow}
      rowContext={{ city: 'Sydney' }} loadMore={more({ isLoading: true, errorMessage: 'Try again later.' })} />)
    expect(screen.getByRole('button', { name: 'Loading more hotels…' }).disabled).toBe(true)
    expect(screen.getByRole('alert').textContent).toBe('Try again later.')
  })

  it('no button after the last page; and an empty page with more to come is not "empty"', () => {
    render(<HeadlessTableUI label="Hotels" data={HOTELS} getKey={(hotel) => hotel.id} RowTemplate={HotelRow}
      rowContext={{ city: 'Sydney' }} loadMore={more({ hasMore: false })} />)
    expect(screen.queryByRole('button', { name: 'Load more' })).toBeNull()
    cleanup()

    render(<HeadlessTableUI data={[]} RowTemplate={HotelRow} emptyText="No hotels found." loadMore={more()} />)
    expect(screen.queryByText('No hotels found.')).toBeNull()
    expect(screen.getByRole('button', { name: 'Load more' })).toBeTruthy()
  })
})
