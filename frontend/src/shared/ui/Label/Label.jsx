// Common UI (FE-M01): a small status label, e.g. "Pending", "Confirmed", "Premium".
// tone: 'neutral' | 'success' | 'warning' | 'danger'

const TONES = {
  neutral: 'bg-gray-100 text-gray-700',
  success: 'bg-green-100 text-green-800',
  warning: 'bg-amber-100 text-amber-800',
  danger: 'bg-red-100 text-red-800',
}

export function Label({ tone = 'neutral', children }) {
  return <span className={`inline-block rounded-full px-2.5 py-0.5 text-xs font-semibold ${TONES[tone]}`}>{children}</span>
}
