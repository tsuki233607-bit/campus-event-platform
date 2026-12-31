import dayjs from 'dayjs'
import 'dayjs/locale/zh-cn'
import type { ActivityStatus, ParticipationStatus } from './types'

dayjs.locale('zh-cn')

export function fmtDateTime(value?: string): string {
  if (!value) return '—'
  return dayjs(value).format('MM月DD日 HH:mm')
}

export function fmtShort(value?: string): string {
  if (!value) return '—'
  return dayjs(value).format('MM/DD HH:mm')
}

export function fmtRange(start?: string, end?: string): string {
  if (!start || !end) return '—'
  const s = dayjs(start)
  const e = dayjs(end)
  if (s.isSame(e, 'day')) return `${s.format('MM月DD日 ddd HH:mm')}–${e.format('HH:mm')}`
  return `${s.format('MM月DD日 HH:mm')}–${e.format('MM月DD日 HH:mm')}`
}

export function dateParts(value: string) {
  const d = dayjs(value)
  return { day: d.format('DD'), month: d.format('MM月'), weekday: d.format('ddd'), time: d.format('HH:mm') }
}

export const activityStatusMeta: Record<ActivityStatus, { label: string; type: 'info' | 'warning' | 'success' | 'danger' }> = {
  DRAFT: { label: '草稿', type: 'info' },
  PENDING: { label: '待审核', type: 'warning' },
  APPROVED: { label: '已通过', type: 'success' },
  REJECTED: { label: '已驳回', type: 'danger' },
}

export const phaseMeta: Record<string, { label: string; type: 'info' | 'warning' | 'success' | 'danger' }> = {
  UPCOMING: { label: '未开始', type: 'info' },
  ONGOING: { label: '进行中', type: 'warning' },
  ENDED: { label: '已结束', type: 'info' },
}

export const participationStatusMeta: Record<ParticipationStatus, { label: string; type: 'info' | 'warning' | 'success' | 'danger' }> = {
  CONFIRMED: { label: '已报名', type: 'success' },
  WAITLISTED: { label: '候补中', type: 'warning' },
  CANCELLED: { label: '已取消', type: 'info' },
  WITHDRAWN: { label: '已退出候补', type: 'info' },
  SKIPPED: { label: '递补已跳过', type: 'danger' },
}

export const actionStateMeta: Record<string, { label: string; tone: string }> = {
  AVAILABLE: { label: '可报名', tone: 'green' },
  FULL_WAITLISTABLE: { label: '已满 · 可候补', tone: 'amber' },
  CONFIRMED: { label: '已报名', tone: 'green' },
  WAITLISTED: { label: '候补中', tone: 'amber' },
  INELIGIBLE: { label: '不符合报名条件', tone: 'grey' },
  TIME_CONFLICT: { label: '时间冲突', tone: 'red' },
  NOT_OPEN: { label: '报名未开始', tone: 'grey' },
  CLOSED: { label: '报名已截止', tone: 'grey' },
}

export function gradeRangeText(min: number, max: number): string {
  if (min === max) return `${min}年级`
  return `${min}–${max}年级`
}

export function gradeLabel(grade?: number): string {
  if (!grade) return '—'
  return ['', '大一', '大二', '大三', '大四'][grade] || `${grade}年级`
}
