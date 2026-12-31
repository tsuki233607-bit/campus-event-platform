import { reactive } from 'vue'
import { http } from './api/http'

export const notificationState = reactive({ unread: 0 })

export function setUnreadCount(count: number) {
  notificationState.unread = Math.max(0, Number(count) || 0)
}

export async function loadUnreadCount() {
  try {
    const { data } = await http.get<{ count: number }>('/notifications/unread-count')
    setUnreadCount(data.count ?? 0)
  } catch {
    // The badge is best-effort; page-level requests report real errors.
  }
}
