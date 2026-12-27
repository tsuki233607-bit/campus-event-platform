import { reactive } from 'vue'
import { http, ensureCsrf, clearCsrf } from './api/http'
import type { AuthUser, ReferenceData, Role } from './types'

export const authState = reactive<{
  user: AuthUser | null
  reference: ReferenceData | null
  ready: boolean
}>({ user: null, reference: null, ready: false })

export const roleNames: Record<Role, string> = {
  STUDENT: '学生',
  ORGANIZER: '活动主办方',
  CAMPUS_ADMIN: '校区管理员',
}

export const gradeNames: Record<number, string> = {
  1: '大一',
  2: '大二',
  3: '大三',
  4: '大四',
}

export function homeFor(role: Role): string {
  if (role === 'ORGANIZER') return '/organizer/activities'
  if (role === 'CAMPUS_ADMIN') return '/admin/review'
  return '/student/recommend'
}

export async function loadReference() {
  const { data } = await http.get<ReferenceData>('/meta/reference')
  authState.reference = data
}

export async function bootstrap() {
  try {
    await ensureCsrf()
    const { data } = await http.get<AuthUser>('/auth/me')
    authState.user = data
    await loadReference()
  } catch {
    authState.user = null
  } finally {
    authState.ready = true
  }
}

export async function login(username: string, password: string): Promise<AuthUser> {
  clearCsrf()
  await ensureCsrf()
  const { data } = await http.post<AuthUser>('/auth/login', { username, password })
  authState.user = data
  await ensureCsrf()
  await loadReference()
  return data
}

export async function logout() {
  try {
    await ensureCsrf()
    await http.post('/auth/logout')
  } finally {
    authState.user = null
    authState.reference = null
    clearCsrf()
    await ensureCsrf()
  }
}

export function clearSession() {
  authState.user = null
}
