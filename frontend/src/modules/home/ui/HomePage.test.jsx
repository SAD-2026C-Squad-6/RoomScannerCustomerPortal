import { cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { createMemoryRouter, RouterProvider, useLocation } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { useAuthStore } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { CityRibbon, ExploreLinks, FeaturedStays, HomeHero, HowItWorks, PremiumBand } from '../index'

function Search() {
  const { search } = useLocation()
  return <p>Search page {search}</p>
}

function renderHome() {
  const home = (
    <>
      <HomeHero />
      <CityRibbon />
      <FeaturedStays />
      <ExploreLinks />
      <HowItWorks />
      <PremiumBand />
    </>
  )
  const router = createMemoryRouter(
    [
      { path: '/', element: home },
      { path: '/search', element: <Search /> },
      { path: '/providers/:providerId', element: <p>Provider page</p> },
      { path: '/premium', element: <p>Premium page</p> },
    ],
    { initialEntries: ['/'] },
  )
  render(<RouterProvider router={router} />)
}

describe('home page', () => {
  afterEach(() => {
    cleanup()
    useAuthStore.setState({ accessToken: null, role: null })
    useMembershipStore.getState().clearMembership()
  })

  it('shows the hero title, the steps and the Premium invitation', () => {
    renderHome()
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Every stay beginsat the door.')
    expect(screen.getByRole('heading', { name: 'Three steps to the door' })).toBeTruthy()
    expect(screen.getAllByRole('listitem').length).toBeGreaterThanOrEqual(3)
    expect(screen.getByRole('link', { name: 'Discover Premium' }).getAttribute('href')).toBe('/premium')
  })

  it('the hero search opens the search page with the city and the dates', async () => {
    renderHome()
    const form = screen.getByRole('search', { name: 'Find a stay' })
    await within(form).findByRole('option', { name: 'Sydney, Australia' })
    fireEvent.change(within(form).getByLabelText('Destination'), { target: { value: 'AU-SYD' } })
    fireEvent.change(within(form).getByLabelText('Check-in'), { target: { value: '2099-03-01' } })
    fireEvent.change(within(form).getByLabelText('Check-out'), { target: { value: '2099-03-04' } })
    fireEvent.click(within(form).getByRole('button', { name: 'Search' }))
    expect((await screen.findByText(/Search page/)).textContent).toBe('Search page ?cityId=AU-SYD&checkIn=2099-03-01&checkOut=2099-03-04')
  })

  it('stays on the page and says why when the dates are wrong', () => {
    renderHome()
    const form = screen.getByRole('search', { name: 'Find a stay' })
    fireEvent.change(within(form).getByLabelText('Check-in'), { target: { value: '2099-03-05' } })
    fireEvent.change(within(form).getByLabelText('Check-out'), { target: { value: '2099-03-02' } })
    fireEvent.click(within(form).getByRole('button', { name: 'Search' }))
    expect(screen.getByRole('alert')).toBeTruthy()
    expect(screen.queryByText(/Search page/)).toBeNull()
  })

  it('shows the three best rated stays, each linking to its provider page', async () => {
    renderHome()
    const section = await screen.findByRole('region', { name: 'Stays our guests love' })
    const links = await within(section).findAllByRole('link', { name: /View rooms/ })
    expect(links).toHaveLength(3)
    expect(links[0].getAttribute('href')).toMatch(/^\/providers\//)
  })

  it('the hero rating card shows the real best rated stay, never a made-up score', async () => {
    renderHome()
    const card = document.querySelector('.rs-scene-card-rating')
    expect(card.textContent).toBe('Rated by real guests') // while the stays load
    const section = await screen.findByRole('region', { name: 'Stays our guests love' })
    const best = (await within(section).findAllByRole('heading', { level: 3 }))[0].textContent
    expect(card.textContent).toContain(best)
    expect(card.textContent).toMatch(/\d\.\d \/ 5/)
  })

  it('lists the cities as links to their search, once for screen readers', async () => {
    renderHome()
    const ribbon = await screen.findByRole('navigation', { name: 'Cities' })
    const sydney = await within(ribbon).findByRole('link', { name: 'Sydney, Australia' })
    expect(sydney.getAttribute('href')).toMatch(/^\/search\?cityId=AU-SYD&checkIn=/)
  })

  it('a guest gets links to search, events and sign-up, and the Premium invitation', () => {
    renderHome()
    const explore = screen.getByRole('region', { name: 'Where would you like to go?' })
    const hrefs = within(explore).getAllByRole('link').map((link) => link.getAttribute('href'))
    expect(hrefs).toEqual(['/search', '/events', '/register'])
    expect(screen.getByRole('link', { name: 'Discover Premium' })).toBeTruthy()
  })

  it('a signed-in customer is welcomed back and gets My bookings instead of sign-up', () => {
    useAuthStore.setState({ accessToken: 'token', role: 'CUSTOMER' })
    renderHome()
    expect(screen.getByText('Welcome back')).toBeTruthy()
    const explore = screen.getByRole('region', { name: 'Where would you like to go?' })
    expect(within(explore).getAllByRole('link').map((link) => link.getAttribute('href'))).toEqual(['/search', '/events', '/bookings'])
  })

  it('a Premium customer is not asked to buy Premium again', () => {
    useAuthStore.setState({ accessToken: 'token', role: 'CUSTOMER' })
    useMembershipStore.getState().setMembership({ isPremium: true })
    renderHome()
    expect(screen.queryByRole('link', { name: 'Discover Premium' })).toBeNull()
    expect(screen.getByRole('link', { name: 'See regional events' }).getAttribute('href')).toBe('/events')
  })
})
