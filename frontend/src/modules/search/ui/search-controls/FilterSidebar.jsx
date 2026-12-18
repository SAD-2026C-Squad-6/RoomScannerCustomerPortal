import { Button } from '../../../../shared/ui'
import { FILTER_GROUPS } from '../../constants/searchOptions'
import { CheckboxGroup } from './CheckboxGroup'

// Presentation only: the "Filters" panel. It renders whatever FILTER_GROUPS lists,
// so a new filter group needs no change here.

export function FilterSidebar({ filters, onToggle, onApply, onClear, isApplying, className = '' }) {
  const hasSelection = FILTER_GROUPS.some((group) => (filters[group.key] ?? []).length > 0)

  return (
    <aside aria-label="Filters" className={`flex flex-col gap-5 ${className}`}>
      <h2 className="m-0">Filters</h2>
      {FILTER_GROUPS.map((group) => (
        <CheckboxGroup
          key={group.key}
          title={group.title}
          options={group.options}
          selected={filters[group.key] ?? []}
          onToggle={(value) => onToggle(group.key, value)}
        />
      ))}
      <div className="flex flex-col gap-2">
        <Button className="w-full" onClick={onApply} disabled={isApplying}>
          Apply filters
        </Button>
        {hasSelection && (
          <Button variant="secondary" size="sm" className="w-full" onClick={onClear}>
            Clear selection
          </Button>
        )}
      </div>
      <p className="m-0 text-xs text-gray-500">Provider type narrows the results. Room type and service combine with the keyword using OR.</p>
    </aside>
  )
}
