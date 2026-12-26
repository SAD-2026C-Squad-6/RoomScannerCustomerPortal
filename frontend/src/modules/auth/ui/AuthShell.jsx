import { BrandMark } from '../../../shared/ui'

// The frame of every account page (sign in, register, activate, Google): a dark gold-lined arch on the left,
// the form on the right. On a phone only the form shows. The page title is the <h1> on the right.
export function AuthShell({ eyebrow, title, children }) {
  return (
    <div className="mx-auto grid max-w-5xl overflow-hidden rounded-3xl border border-slate-200 bg-white shadow-[0_10px_40px_-12px_rgb(0_0_0/0.18)] md:grid-cols-[minmax(0,5fr)_minmax(0,6fr)]">
      <AuthArt />
      <section className="flex flex-col gap-6 p-7 sm:p-10 md:p-12">
        <div className="flex flex-col gap-2">
          {eyebrow && <p className="m-0 text-xs font-semibold tracking-[0.22em] text-primary uppercase">{eyebrow}</p>}
          <h1 className="m-0">{title}</h1>
        </div>
        {children}
      </section>
    </div>
  )
}

// Decoration only: an arch with Art Deco rays, the same shape as the RoomScanner mark.
function AuthArt() {
  return (
    <div aria-hidden="true" className="rs-auth-art relative hidden flex-col items-center justify-center gap-8 bg-premium p-10 text-gold md:flex">
      <svg viewBox="0 0 200 260" className="w-full max-w-[15rem]" fill="none" stroke="currentColor">
        <path d="M14 258V100a86 86 0 0 1 172 0v158" strokeWidth="2" />
        <path d="M26 258V100a74 74 0 0 1 148 0v158" strokeWidth="1" opacity="0.7" />
        <g strokeWidth="1" opacity="0.55">
          <path d="M100 100L40 60M100 100L62 36M100 100L100 26M100 100L138 36M100 100L160 60" />
          <path d="M100 100V258M38 150h124M38 200h124" />
        </g>
        <path d="M100 2l9 11-9 11-9-11z" fill="currentColor" stroke="none" />
        <circle cx="100" cy="176" r="9" strokeWidth="1.5" />
      </svg>
      <div className="flex flex-col items-center gap-2 text-center">
        <span className="rs-logo">
          <BrandMark size={20} />
          <span className="rs-logo-text">RoomScanner</span>
        </span>
        <p className="m-0 font-heading text-xl text-on-premium italic">Every stay begins at the door.</p>
      </div>
    </div>
  )
}

// "or" between the main button and Google.
export function OrDivider() {
  return (
    <div className="flex items-center gap-3 text-xs tracking-[0.2em] text-gray-500 uppercase" aria-hidden="true">
      <span className="h-px flex-1 bg-gray-200" />
      or
      <span className="h-px flex-1 bg-gray-200" />
    </div>
  )
}
