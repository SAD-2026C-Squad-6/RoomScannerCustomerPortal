import './Button.css'

// Common UI (FE-M01): one configurable button, reused by every page.
// variant: 'primary' | 'secondary' | 'danger' · size: 'md' | 'sm'

export function Button({ variant = 'primary', size = 'md', type = 'button', className = '', ...props }) {
  return <button type={type} className={`rs-button rs-button--${variant} rs-button--${size} ${className}`} {...props} />
}
