// Common UI (FE-M01): one configurable button, reused by every page.
// variant: 'primary' | 'secondary' | 'danger' · size: 'md' | 'sm'

const BASE = 'cursor-pointer rounded-md border font-semibold disabled:cursor-not-allowed disabled:opacity-60'
const VARIANTS = {
  primary: 'border-transparent bg-primary text-white',
  secondary: 'border-primary bg-white text-primary',
  danger: 'border-transparent bg-danger text-white',
}
const SIZES = {
  md: 'px-5 py-2.5',
  sm: 'px-3 py-1 text-sm',
}

export function Button({ variant = 'primary', size = 'md', type = 'button', className = '', ...props }) {
  return <button type={type} className={`${BASE} ${VARIANTS[variant]} ${SIZES[size]} ${className}`} {...props} />
}
