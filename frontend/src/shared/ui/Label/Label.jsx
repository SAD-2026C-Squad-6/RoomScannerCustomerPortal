import './Label.css'

// Common UI (FE-M01): a small status label, e.g. "Pending", "Confirmed", "Premium".
// tone: 'neutral' | 'success' | 'warning' | 'danger'

export function Label({ tone = 'neutral', children }) {
  return <span className={`rs-label rs-label--${tone}`}>{children}</span>
}
