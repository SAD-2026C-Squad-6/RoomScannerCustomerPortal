// The classes of the shared button, so a router <Link> that acts as a button looks the same.
// variant: 'primary' (gold, one per screen) | 'secondary' (outline) | 'danger' · size: 'md' (44px) | 'sm'

const BASE =
  'rs-press inline-flex cursor-pointer items-center justify-center gap-2 rounded-lg border font-semibold tracking-wide no-underline disabled:cursor-not-allowed disabled:opacity-55'
const VARIANTS = {
  primary: 'border-transparent bg-gold text-on-gold shadow-sm hover:brightness-105 hover:shadow-md',
  secondary: 'border-slate-300 bg-white text-gray-900 hover:border-primary hover:text-primary',
  danger: 'border-transparent bg-danger text-white hover:brightness-110',
}
const SIZES = {
  md: 'min-h-11 px-6',
  sm: 'min-h-9 px-4 text-sm',
}

export const buttonClass = (variant = 'primary', size = 'md') => `${BASE} ${VARIANTS[variant]} ${SIZES[size]}`
