import { setupServer } from 'msw/node'
import { handlers } from './handlers'

// Same handlers as the browser, for tests (Vitest).
export const server = setupServer(...handlers)
