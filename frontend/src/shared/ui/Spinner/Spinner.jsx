// Common UI (FE-M01): a turning circle for "please wait". The text next to it says what we wait for.
export function Spinner() {
  return <span aria-hidden="true" className="inline-block size-6 animate-spin rounded-full border-[3px] border-gray-200 border-t-gold" />
}
