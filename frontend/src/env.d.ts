/// <reference types="vite/client" />

import type { Role } from './types'

declare module 'vue-router' {
  interface RouteMeta {
    public?: boolean
    roles?: Role[]
    title?: string
  }
}
