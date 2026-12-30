// Leaving the site for another page (Stripe's checkout). One object, so a test can replace `leaveTo` with
// vi.spyOn(browserNavigation, 'leaveTo') without reaching into a module's own files: jsdom cannot really leave.
export const browserNavigation = {
  leaveTo: (url) => window.location.assign(url),
}
