// The red box above a form.
export function FormBanner({ children }) {
  return <p role="alert" className="m-0 rounded-lg border border-danger/40 bg-red-50 px-4 py-3 text-sm font-semibold text-danger">{children}</p>
}
