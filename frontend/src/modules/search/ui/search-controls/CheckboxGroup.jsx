// Presentation only: a titled group of checkboxes. Used once per filter group (Provider type, Room type, Service).
// `selected` is the list of ticked values; onToggle(value) is called on every click.

export function CheckboxGroup({ title, options, selected, onToggle }) {
  return (
    <fieldset className="m-0 border-0 p-0">
      <legend className="mb-2 p-0 text-sm font-semibold text-gray-700">{title}</legend>
      <div className="flex flex-col gap-2">
        {options.map((option) => (
          <label key={option.value} className="flex cursor-pointer items-center gap-2 text-sm">
            <input
              type="checkbox"
              className="size-4 accent-primary"
              checked={selected.includes(option.value)}
              onChange={() => onToggle(option.value)}
            />
            {option.label}
          </label>
        ))}
      </div>
    </fieldset>
  )
}
