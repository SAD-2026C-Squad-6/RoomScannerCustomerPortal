import { starGroupOf } from '../../utils/reviewRules'
import { StarInput } from './StarInput'

// Presentation only: one category (Service, Friendliness or Room): its stars, then the two options that match them.
// `category` is one of CATEGORIES, `rating` is { stars, feedbackOptions }.
export function CategoryRating({ category, rating, error, onStars, onToggleOption }) {
  const options = category.options[starGroupOf(rating.stars)] ?? [] // no stars yet: no options

  return (
    <div className="flex flex-col gap-2">
      <StarInput label={category.label} value={rating.stars} onChange={onStars} error={error} />
      {options.length > 0 && (
        <div role="group" aria-label={`${category.label} options`} className="flex flex-col gap-1 pl-4">
          {options.map(({ code, label }) => (
            <label key={code} className="flex cursor-pointer items-center gap-2 text-sm">
              <input type="checkbox" className="accent-primary" checked={rating.feedbackOptions.includes(code)} onChange={() => onToggleOption(code)} />
              {label}
            </label>
          ))}
        </div>
      )}
    </div>
  )
}
