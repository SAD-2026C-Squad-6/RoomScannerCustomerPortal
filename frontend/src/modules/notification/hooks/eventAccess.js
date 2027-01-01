import { useAuthStore } from '../../../shared/state/authStore'
import { useMembershipStore } from '../../../shared/state/membershipStore'
import { useNotificationStore } from '../../../shared/state/notificationStore'
import { refreshUnreadCount } from './refreshUnreadCount'

// Event notices are only for Premium (Internal contract §9a.1). Used by the live connection and by the inbox.

// May this notice be shown? Ask at the moment it goes into the store, because Premium can end while it is on its way.
export function maySee({ kind }) {
  return kind !== 'EVENT' || (useNotificationStore.getState().isMembershipKnown && useMembershipStore.getState().isPremium)
}

// Premium has ended: takes the event notices away. The bell counted them too, so its number is asked again.
export function hideEvents() {
  useNotificationStore.getState().removeEvents()
  refreshUnreadCount()
}

const LONGEST_CHECK = 10_000 // in ms: a check without an answer by then has failed

let latestCheck = 0
let latestAnswered = 0
let checkingFor = null // the session (generation) of the check that is running, or null
let running = [] // the checks without an answer: { number, stop }, where stop() says that the answer must not be saved

// Is a membership check running for this customer? Then the 60-second timer doesn't start another one.
export const isCheckingMembership = () => checkingFor === useAuthStore.getState().generation

// The answer of the check, or false when the time is over. The signal then tells the check that its answer is too late and
// must not be saved. Each check has its own signal, so a newer one goes on.
function askWithTimeLimit(onSync, number) {
  const check = new AbortController()
  running.push({ number, stop: () => check.abort() })
  let timer
  const timeIsOver = new Promise((resolve) => {
    timer = setTimeout(() => {
      check.abort()
      resolve(false)
    }, LONGEST_CHECK)
  })
  return Promise.race([onSync(check.signal), timeIsOver]).finally(() => {
    clearTimeout(timer)
    running = running.filter((other) => other.number !== number)
  })
}

// Runs the membership check (onSync) and remembers whether it worked. If not, the event notices and the old number on
// the bell go away, and no new number is asked for until a check works: it would still count the hidden event notices.
// Several checks can run at the same time. An answer counts unless a newer check has already answered, so a new check
// never gives an older one more time. The older ones that are still running are stopped then, so the header doesn't take
// an answer that the notices don't use. An answer only counts for the customer it was started for.
export async function checkMembership(onSync) {
  const mine = ++latestCheck
  const { generation } = useAuthStore.getState()
  checkingFor = generation
  const hasWorked = await askWithTimeLimit(onSync, mine)
  if (mine === latestCheck) checkingFor = null
  if (mine < latestAnswered) return
  latestAnswered = mine
  running.filter((other) => other.number < mine).forEach((older) => older.stop())
  if (useAuthStore.getState().generation !== generation) return
  const { isMembershipKnown: before, setMembershipKnown, removeEvents } = useNotificationStore.getState()
  if (!hasWorked) removeEvents() // before the next line: the first failed check in a row also takes the old number away
  setMembershipKnown(hasWorked)
  if (hasWorked && before === false) refreshUnreadCount()
}
