import { StarIcon } from '../../../../shared/ui'

// Presentation only: one group of the statistics (Service, Friendliness or Room), in its own tinted box so the three
// groups read apart. The name and average on top with a gold bar, then the feedback options customers chose, the most
// chosen first: "The food is delicious 77 (60%)". `limit`: how many to show; all of them when it is missing.

export function RatingGroup({ title, average, options, limit }) {
  const shown = limit ? options.slice(0, limit) : options

  return (
    <section aria-label={title} className="rounded-xl border border-slate-200 bg-gray-50 p-4">
      <h3 className="m-0 flex items-center justify-between gap-3 text-xl">
        {title}
        <span className="inline-flex items-center gap-1.5 font-sans text-sm font-semibold text-gray-900">
          <StarIcon size={14} />
          {`${average.toFixed(1)} / 5`}
        </span>
      </h3>
      <div className="mt-2 h-1.5 overflow-hidden rounded-full bg-white" aria-hidden="true">
        <div className="h-full rounded-full bg-gold" style={{ width: `${(average / 5) * 100}%` }} />
      </div>
      <ul className="m-0 mt-3 flex list-none flex-col gap-2 p-0 text-[0.8125rem] leading-snug text-gray-600">
        {shown.map((option) => (
          <li key={option.optionCode} className="flex justify-between gap-3">
            <span>{option.label}</span>
            <span className="shrink-0 font-semibold text-gray-900">{`${option.count} (${option.percent}%)`}</span>
          </li>
        ))}
      </ul>
    </section>
  )
}
