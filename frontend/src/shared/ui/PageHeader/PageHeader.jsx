// Common UI (FE-M01): the top of a page: a small gold line above, the title, a short description, and actions on the right.
export function PageHeader({ eyebrow, title, description, actions }) {
  return (
    <header className="mb-8 flex flex-wrap items-end justify-between gap-4">
      <div className="flex max-w-2xl flex-col gap-2">
        {eyebrow && <p className="m-0 text-xs font-semibold tracking-[0.22em] text-primary uppercase">{eyebrow}</p>}
        <h1 className="m-0">{title}</h1>
        {description && <p className="m-0 text-gray-600">{description}</p>}
      </div>
      {actions && <div className="flex flex-wrap gap-3">{actions}</div>}
    </header>
  )
}
