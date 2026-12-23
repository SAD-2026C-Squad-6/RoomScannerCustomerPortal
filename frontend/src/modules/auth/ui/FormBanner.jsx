// The red box above a form.
export function FormBanner({ children }) {
  return <p role="alert" className="m-0 rounded-md border-2 border-danger bg-red-50 p-3 text-sm font-semibold text-danger">{children}</p>
}
