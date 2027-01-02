// Headless hook (behaviour only, no look): turns the items it is given into rows for HeadlessTableUI.
//   data        the items, already loaded by the business module's own hook (the table never calls a service)
//   getKey      item → a stable React key (an id), so React keeps the right row when the list changes
//   rowActions  functions of the business module, handed to every row unchanged (e.g. { onViewRooms })
export function useHeadlessTable({ data = [], getKey, rowActions = {} }) {
  const rows = data.map((item) => ({
    key: getKey(item),
    item,
    actions: rowActions,
  }))
  return { rows, isEmpty: rows.length === 0 }
}
