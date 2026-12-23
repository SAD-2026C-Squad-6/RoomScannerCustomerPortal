import { Label } from '../../../shared/ui'

// One plan with its features; `children` is the label or button for the customer's situation.
export function PlanCard({ name, price, features, isCurrent, children }) {
  return (
    <section aria-label={name} className={`flex flex-col gap-4 rounded-lg border-2 bg-white p-6 ${isCurrent ? 'border-primary' : 'border-slate-300'}`}>
      <div className="flex items-center justify-between gap-3">
        <h2 className="m-0">{name}</h2>
        {isCurrent && <Label tone="success">Current plan</Label>}
      </div>
      <p className="m-0 text-xl font-semibold">{price}</p>
      <ul className="m-0 list-disc pl-5">
        {features.map((feature) => <li key={feature}>{feature}</li>)}
      </ul>
      {children}
    </section>
  )
}
