import { useId } from 'react'

// Common UI (FE-M01): a label, its input, a hint and the error under it. `children` gets the props that connect them:
//   <FormField label="Email" error={errors.email}>{(field) => <input {...field} … />}</FormField>

const INPUT = 'w-full rounded-md border bg-white p-2 disabled:bg-gray-100'

export function FormField({ label, hint, error, children }) {
  const id = useId()
  const noteId = `${id}-note`
  const note = error ?? hint
  return (
    <div className="flex flex-col gap-1">
      <label htmlFor={id} className="text-sm font-semibold">{label}</label>
      {children({
        id,
        className: `${INPUT} ${error ? 'border-danger' : 'border-slate-300'}`,
        'aria-invalid': Boolean(error),
        'aria-describedby': note ? noteId : undefined,
      })}
      {note && <span id={noteId} className={`text-sm ${error ? 'text-danger' : 'text-gray-600'}`}>{note}</span>}
    </div>
  )
}
