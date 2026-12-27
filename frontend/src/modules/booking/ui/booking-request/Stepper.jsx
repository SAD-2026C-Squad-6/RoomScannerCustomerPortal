// Presentation only: one "Rooms  [-] 1 [+]" row of the booking form.

export function Stepper({ label, value, onChange, min = 0, max = Infinity }) {
  const button = 'size-7 cursor-pointer rounded-md border border-slate-300 bg-gray-100 font-semibold disabled:cursor-not-allowed disabled:opacity-40'
  return (
    <div className="flex items-center justify-between rounded-md border border-slate-300 px-3 py-2">
      <span id={`stepper-${label}`} className="text-sm font-semibold">
        {label}
      </span>
      <div className="flex items-center gap-3">
        <button type="button" className={button} aria-label={`Decrease ${label.toLowerCase()}`} disabled={value <= min} onClick={() => onChange(-1)}>
          -
        </button>
        <output aria-labelledby={`stepper-${label}`} className="w-4 text-center font-semibold">
          {value}
        </output>
        <button type="button" className={button} aria-label={`Increase ${label.toLowerCase()}`} disabled={value >= max} onClick={() => onChange(1)}>
          +
        </button>
      </div>
    </div>
  )
}