import { StarIcon } from '../../../../shared/ui'

// Presentation only: one group of the statistics (Service, Friendliness or Room).
// Its average with a gold bar, then the feedback options customers chose, the most chosen first:
// "The food is delicious 77 (60%)". `limit`: how many to show; all of them when it is missing.

export function RatingGroup({ title, average, options, limit }) {
  const shown = limit ? options.slice(0, limit) : options

  return (
    <section aria-label={title}>
      <h3 className="m-0 flex items-baseline justify-between font-sans text-sm font-semibold tracking-wide">
        {title}
        <span className="inline-flex items-center gap-1.5">
          <StarIcon size={13} />
          {`${average.toFixed(1)} / 5`}
        </span>
      </h3>
      <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-gray-100" aria-hidden="true">
        <div className="h-full rounded-full bg-gold" style={{ width: `${(average / 5) * 100}%` }} />
      </div>
      <ul className="m-0 mt-3 flex list-none flex-col gap-1.5 p-0 text-sm text-gray-700">
        {shown.map((option) => (
          <li key={option.optionCode} className="flex justify-between gap-3">
            <span>{option.label}</span>
            <span className="shrink-0 font-semibold">{`${option.count} (${option.percent}%)`}</span>
          </li>
        ))}
      </ul>
    </section>
  )
}
