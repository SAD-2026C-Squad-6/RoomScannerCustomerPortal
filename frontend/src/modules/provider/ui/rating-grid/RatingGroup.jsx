import { StarIcon } from '../../../../shared/ui'

// Presentation only: one group of the statistics (Service, Friendliness or Room).
// Its average, then every feedback option that customers chose, the most chosen first: "The food is delicious 77 (60%)".

export function RatingGroup({ title, group }) {
  const chosen = group.feedback.filter((option) => option.count > 0).sort((a, b) => b.percent - a.percent)

  return (
    <section aria-label={title} className="rounded-md bg-gray-50 p-4">
      <h3 className="m-0 flex items-baseline justify-between text-base">
        {title}
        <span className="inline-flex items-center gap-1.5 text-sm font-semibold">
          <StarIcon size={14} />
          {`${group.average.toFixed(1)} / 5`}
        </span>
      </h3>
      <ul className="m-0 mt-3 flex list-none flex-col gap-1 p-0 text-sm text-gray-700">
        {chosen.map((option) => (
          <li key={option.optionCode} className="flex justify-between gap-3">
            <span>{option.label}</span>
            <span className="shrink-0 font-semibold">{`${option.count} (${option.percent}%)`}</span>
          </li>
        ))}
      </ul>
    </section>
  )
}
