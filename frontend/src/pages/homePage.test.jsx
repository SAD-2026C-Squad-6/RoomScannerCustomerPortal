import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { createMemoryRouter, RouterProvider, useLocation } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { HomePage } from './HomePage'

// The home page composes two modules: the Home module's sections and the Search module's search box.

function SearchPage() {
  const { search } = useLocation()
  return <p>Search page {search}</p>
}

function renderHome() {
  const router = createMemoryRouter(
    [
      { path: '/', element: <HomePage /> },
      { path: '/search', element: <SearchPage /> },
    ],
    { initialEntries: ['/'] },
  )
  render(<RouterProvider router={router} />)
}

const searchBox = () => within(screen.getByRole('region', { name: /Every stay begins/ })).getByRole('search')

describe('home page', () => {
  afterEach(cleanup)

  it('the search box opens the search page with the city, keyword and dates', async () => {
    renderHome()
    const form = searchBox()
    await within(form).findByRole('option', { name: 'Sydney, Australia' })
    fireEvent.change(within(form).getByLabelText('City'), { target: { value: 'AU-SYD' } })
    fireEvent.change(within(form).getByLabelText('Hotel name or keyword'), { target: { value: 'harbour' } })
    fireEvent.change(within(form).getByLabelText('Check-in'), { target: { value: '2099-03-01' } })
    fireEvent.change(within(form).getByLabelText('Check-out'), { target: { value: '2099-03-04' } })
    fireEvent.click(within(form).getByRole('button', { name: 'Search' }))
    const params = new URLSearchParams((await screen.findByText(/Search page/)).textContent.replace('Search page ', ''))
    expect(params.get('cityId')).toBe('AU-SYD')
    expect(params.get('keyword')).toBe('harbour')
    expect(params.get('checkIn')).toBe('2099-03-01')
    expect(params.get('checkOut')).toBe('2099-03-04')
  })

  it('stays on the home page and says why when the dates are wrong', () => {
    renderHome()
    const form = searchBox()
    fireEvent.change(within(form).getByLabelText('Check-in'), { target: { value: '2099-03-05' } })
    fireEvent.change(within(form).getByLabelText('Check-out'), { target: { value: '2099-03-05' } })
    expect(within(form).getByRole('alert').textContent).toBe('Check-out must be after check-in.')
    expect(within(form).getByRole('button', { name: 'Search' }).disabled).toBe(true)
    fireEvent.submit(form)
    expect(screen.queryByText(/Search page/)).toBeNull()
  })

})
