// Common UI (FE-M01): the RoomScanner mark, an arch with a diamond keystone (the same arch as the entrance gate).
export function BrandMark({ size = 26 }) {
  return (
    <svg width={size} height={size} viewBox="0 0 28 28" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.6">
      <path d="M6 25V12a8 8 0 0 1 16 0v13" />
      <path d="M10 25V13a4 4 0 0 1 8 0v12M3 25h22" />
      <path d="M14 2.5l1.3 1.6-1.3 1.6-1.3-1.6z" fill="currentColor" stroke="none" />
    </svg>
  )
}
