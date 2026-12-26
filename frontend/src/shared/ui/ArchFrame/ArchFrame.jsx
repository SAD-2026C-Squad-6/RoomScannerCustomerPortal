// Common UI (FE-M01): the hotel frame, an arched window in polished gold with a diamond keystone.
// The picture inside (an <img> or a drawing) fills the arch. Size it with `className`, e.g. "h-36 w-full".
export function ArchFrame({ className = '', children }) {
  return (
    <div className={`rs-arch-frame ${className}`}>
      <div className="rs-arch-frame-inner">{children}</div>
    </div>
  )
}
