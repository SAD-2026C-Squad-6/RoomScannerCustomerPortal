// Common UI (FE-M01): the one card surface of the app: rounded, a fine line, a soft shadow.
// as: the element to render ('section' by default) · padded: false for content that touches the edges (images, tables)
export function Panel({ as: Tag = 'section', padded = true, className = '', children, ...props }) {
  return (
    <Tag
      className={`rounded-2xl border border-slate-200 bg-white shadow-[0_1px_3px_rgb(0_0_0/0.05)] ${padded ? 'p-6 md:p-8' : 'overflow-hidden'} ${className}`}
      {...props}
    >
      {children}
    </Tag>
  )
}
