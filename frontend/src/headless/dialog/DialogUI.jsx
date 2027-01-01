import { useDialog } from './useDialog'

// Headless modal window (FE-U01): Escape, Tab kept inside and the focus going back all come from useDialog.
// The business module decides what is inside (children) and how the window looks (className).
//   labelledBy, describedBy  ids of the title and of the text, read out by screen readers
//   onClose                  closes the window: Escape, a click outside, or the module's own Close button
//   canClose                 false while the window must stay open (e.g. while a review is being deleted)
//   className                the module's look for the window: width, height, space between the parts
export function DialogUI({
  labelledBy,
  describedBy,
  onClose,
  canClose = true,
  className = 'max-w-md gap-4',
  children,
}) {
  const { panelRef, onBackdropClick } = useDialog({ onClose, canClose })

  return (
    <div className="fixed inset-0 z-10 flex items-center justify-center bg-black/40 p-4" onClick={onBackdropClick}>
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={labelledBy}
        aria-describedby={describedBy}
        tabIndex={-1}
        className={`flex w-full flex-col rounded-lg border border-slate-300 bg-white p-6 shadow-xl outline-none ${className}`}
        onClick={(event) => event.stopPropagation()} // a click inside must not reach the dark area and close it
      >
        {children}
      </div>
    </div>
  )
}
