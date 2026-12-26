import { cleanup, render, screen, within } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { useAuthStore } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { CityRibbon, ExploreLinks, FeaturedStays, HomeHero, HowItWorks, PremiumBand } from '../index'

function renderHome() {
  const home = (
    <>
      <HomeHero search={<form role="search" aria-label="Search box" />} />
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
      { path: '/search', element: <p>Search page</p> },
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

  it('puts the search box it is given into the hero', () => {
    renderHome()
    const hero = screen.getByRole('region', { name: /Every stay begins/ })
    expect(within(hero).getByRole('search', { name: 'Search box' })).toBeTruthy()
  })

  it('shows the three best rated stays, each linking to its provider page with the city and dates', async () => {
    renderHome()
    const section = await screen.findByRole('region', { name: 'Stays our guests love' })
    const links = await within(section).findAllByRole('link', { name: /View rooms/ })
    expect(links).toHaveLength(3)
    // with the search in the link, so the provider page lists the rooms instead of asking for a city and dates
    expect(links[0].getAttribute('href')).toMatch(/^\/providers\/[^?]+\?cityId=[A-Z-]+&checkIn=\d{4}-\d{2}-\d{2}&checkOut=\d{4}-\d{2}-\d{2}$/)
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
    // a few cities are repeated so one row is wider than the window and the slide shows no gap
    expect(ribbon.querySelector('.rs-ribbon-row').children.length).toBeGreaterThanOrEqual(12)
    const readOut = within(ribbon).getAllByRole('link').map((link) => link.textContent)
    expect(new Set(readOut).size).toBe(readOut.length) // the repeats are hidden: each city is read out once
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

  it('an admin gets search and events, and is not asked to create an account', () => {
    useAuthStore.setState({ accessToken: 'token', role: 'ADMIN' })
    renderHome()
    const explore = screen.getByRole('region', { name: 'Where would you like to go?' })
    expect(within(explore).getAllByRole('link').map((link) => link.getAttribute('href'))).toEqual(['/search', '/events'])
  })

  it('the steps promise no instant confirmation: the hotel confirms each booking', () => {
    renderHome()
    expect(document.body.textContent).not.toMatch(/in seconds/)
    expect(screen.getByText(/The hotel then confirms your booking/)).toBeTruthy()
  })

  it('a Premium customer is not asked to buy Premium again', () => {
    useAuthStore.setState({ accessToken: 'token', role: 'CUSTOMER' })
    useMembershipStore.getState().setMembership({ isPremium: true })
    renderHome()
    expect(screen.queryByRole('link', { name: 'Discover Premium' })).toBeNull()
    expect(screen.getByRole('link', { name: 'See regional events' }).getAttribute('href')).toBe('/events')
  })
})
