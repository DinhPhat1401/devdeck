import { create } from 'zustand'

// A new session gets a new query cache. Credentials never enter browser storage or query keys.
export const useSession = create<{
  token: string; version: number; replace: (token: string) => void
}>(set => ({
  token: '', version: 0,
  replace: token => set(state => ({ token, version: state.version + 1 })),
}))
