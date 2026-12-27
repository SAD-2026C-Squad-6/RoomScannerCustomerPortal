import { useId } from 'react'

// Presentation only: 1 to 5 stars to choose. Real radio buttons with a star drawn on top, so the arrow keys and
// screen readers work. `value` is null while nothing is chosen.

const STARS = [1, 2, 3, 4, 5]

export function StarInput({ label, value, onChange, error }) {
  const id = useId()
  return (
    <div className="flex flex-col gap-1">
      <div
        role="radiogroup"
        aria-labelledby={`${id}-label`}
        aria-required="true"
        aria-invalid={Boolean(error)}
        aria-describedby={error ? `${id}-error` : undefined}
        className="flex flex-wrap items-center gap-x-4 gap-y-1"
      >
        <span id={`${id}-label`} className="w-44 font-semibold">{`${label} (required)`}</span>
        <span className="flex">
          {STARS.map((star) => (
            <label
              key={star}
              className="relative cursor-pointer rounded px-1 text-3xl leading-none text-amber-600 has-focus-visible:outline-2 has-focus-visible:outline-primary has-disabled:cursor-not-allowed has-disabled:opacity-60"
            >
              <input
                type="radio"
                name={id}
                value={star}
                checked={value === star}
                onChange={() => onChange(star)}
                aria-label={star === 1 ? '1 star' : `${star} stars`}
                className="sr-only"
              />
              <span aria-hidden="true">{star <= value ? '★' : '☆'}</span>
            </label>
          ))}
        </span>
      </div>
      {error && <span id={`${id}-error`} className="text-sm text-danger">{error}</span>}
    </div>
  )
}
