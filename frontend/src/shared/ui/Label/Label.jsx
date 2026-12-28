// Common UI (FE-M01): a small status label, e.g. "Pending", "Confirmed", "Premium".
// tone: 'neutral' | 'success' | 'warning' | 'danger' | 'premium' (dark with gold, for Premium only)

const TONES = {
  neutral: 'bg-gray-100 text-gray-700 border-slate-200',
  success: 'bg-green-100 text-green-800 border-transparent',
  warning: 'bg-amber-100 text-amber-800 border-transparent',
  danger: 'bg-red-100 text-red-800 border-transparent',
  premium: 'bg-premium text-gold border-gold/60',
}

export function Label({ tone = 'neutral', children }) {
  return (
    <span className={`inline-block rounded-full border px-2.5 py-0.5 text-xs font-semibold tracking-wide ${TONES[tone]}`}>
      {children}
    </span>
  )
}
