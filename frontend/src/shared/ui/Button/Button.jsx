import { buttonClass } from './buttonClass'

// Common UI (FE-M01): one configurable button, reused by every page.
// variant: 'primary' (gold, one per screen) | 'secondary' (outline) | 'danger' · size: 'md' (44px) | 'sm'
export function Button({ variant = 'primary', size = 'md', type = 'button', className = '', ...props }) {
  return <button type={type} className={`${buttonClass(variant, size)} ${className}`} {...props} />
}
