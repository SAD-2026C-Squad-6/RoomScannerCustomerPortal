// Headless components (FE-U01/U02): behaviour that business modules reuse with their own look. Written from scratch,
// with React only (no headless library).
// Rule: modules import from here; nothing here imports a module, a service or the HTTP library.
export { DialogUI } from './dialog/DialogUI'
export { useDialog } from './dialog/useDialog'
export { HeadlessTableUI } from './headless-table/HeadlessTableUI'
export { useHeadlessTable } from './headless-table/useHeadlessTable'
