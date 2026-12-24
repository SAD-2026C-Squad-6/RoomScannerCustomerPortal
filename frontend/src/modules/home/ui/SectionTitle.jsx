// Presentation only: the small gold eyebrow, the title and a line under it, centred, for each home section.
export function SectionTitle({ id, eyebrow, title, children }) {
  return (
    <header className="mx-auto mb-10 max-w-2xl text-center">
      <p className="rs-home-eyebrow">{eyebrow}</p>
      <h2 id={id} className="m-0 text-4xl md:text-5xl">{title}</h2>
      <span className="rs-home-rule" aria-hidden="true" />
      {children && <p className="m-0 mt-4 text-gray-600">{children}</p>}
    </header>
  )
}
