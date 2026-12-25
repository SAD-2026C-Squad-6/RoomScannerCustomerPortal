import { Link } from 'react-router-dom'
import { Button } from '../Button/Button'
import { Spinner } from '../Spinner/Spinner'

// Common UI (FE-M01): one state of a payment result page (#43 §4). The Payment and Membership modules both use it.
// detail: small text under the message, such as the gateway's exact cause.
// actions: [{ label, to }] for a link or [{ label, onClick, disabled }] for a button; the first one is the main one.

const TONES = {
  neutral: 'border-slate-300',
  success: 'border-green-600',
  danger: 'border-danger',
}
const LINK = 'rounded-md border border-primary px-5 py-2.5 font-semibold'

export function ResultStatePanel({ tone = 'neutral', isBusy = false, title, message, detail, children, actions = [] }) {
  return (
    <section className={`mx-auto flex max-w-xl flex-col gap-4 rounded-lg border-2 bg-white p-6 ${TONES[tone]}`}>
      <div role={tone === 'danger' ? 'alert' : 'status'} className="flex flex-col gap-2">
        <h1 className="m-0 flex items-center gap-3">{isBusy && <Spinner />}{title}</h1>
        {message && <p className="m-0">{message}</p>}
        {detail && <p className="m-0 text-sm break-words text-gray-600">{detail}</p>}
      </div>
      {children}
      {actions.length > 0 && (
        <div className="flex flex-wrap gap-3">
          {actions.map(({ label, to, ...button }, index) =>
            to ? (
              <Link key={label} to={to} className={`${LINK} ${index === 0 ? 'bg-primary text-white' : 'bg-white text-primary'}`}>{label}</Link>
            ) : (
              <Button key={label} variant={index === 0 ? 'primary' : 'secondary'} {...button}>{label}</Button>
            ),
          )}
        </div>
      )}
    </section>
  )
}
