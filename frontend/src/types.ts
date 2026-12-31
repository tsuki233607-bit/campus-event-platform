export type Role = 'STUDENT' | 'ORGANIZER' | 'CAMPUS_ADMIN'
export type ActivityStatus = 'DRAFT' | 'PENDING' | 'APPROVED' | 'REJECTED'
export type ParticipationStatus = 'CONFIRMED' | 'WAITLISTED' | 'CANCELLED' | 'WITHDRAWN' | 'SKIPPED'

export interface AuthUser {
  id: number
  username: string
  role: Role
  campusId: number
  campusName: string
  grade?: number
}

export interface ManagedUser {
  id: number
  username: string
  role: 'STUDENT' | 'ORGANIZER'
  campusId: number
  campusName: string
  grade?: number
  enabled: boolean
  createdAt: string
}

export interface CreateUserPayload {
  username: string
  password: string
  role: 'STUDENT' | 'ORGANIZER'
  grade?: number
}

export interface UpdateUserPayload {
  username: string
  grade?: number
  enabled: boolean
}

export interface Campus {
  id: number
  code: string
  name: string
}

export interface Tag {
  id: number
  name: string
}

export interface ReferenceData {
  campuses: Campus[]
  tags: Tag[]
  grades: number[]
}

export interface AvailabilityInput {
  startAt: string
  endAt: string
}

export interface AvailabilitySlot extends AvailabilityInput {
  id?: number
}

export interface PreferenceView {
  interests: Tag[]
  availabilities: AvailabilitySlot[]
}

export interface ReviewItem {
  id: number
  actorName: string
  action: string
  reason?: string
  createdAt: string
}

export interface ActivityView {
  id: number
  organizerId: number
  organizerName: string
  campusId: number
  campusName: string
  title: string
  description: string
  location: string
  contact: string
  startAt: string
  endAt: string
  regStartAt: string
  regEndAt: string
  capacity: number
  gradeMin: number
  gradeMax: number
  status: ActivityStatus
  phase: 'UPCOMING' | 'ONGOING' | 'ENDED'
  rejectReason?: string
  reviewedAt?: string
  createdAt: string
  tags: Tag[]
  allowedCampuses: Campus[]
  confirmedCount: number
  waitlistedCount: number
  remaining: number
  reviews: ReviewItem[]
}

export interface ActivityRequest {
  title: string
  description: string
  location: string
  contact: string
  campusId: number
  startAt: string
  endAt: string
  regStartAt: string
  regEndAt: string
  capacity: number
  gradeMin: number
  gradeMax: number
  tagIds: number[]
  allowedCampusIds: number[]
}

export interface ActivityPage {
  items: ActivityView[]
  total: number
  page: number
  size: number
  statusCounts: Record<ActivityStatus, number>
}

export interface RecommendationView {
  id: number
  title: string
  description: string
  location: string
  contact: string
  campusId: number
  campusName: string
  organizerName: string
  startAt: string
  endAt: string
  regStartAt: string
  regEndAt: string
  capacity: number
  confirmedCount: number
  waitlistedCount: number
  remaining: number
  tags: Tag[]
  allowedCampuses: Campus[]
  gradeMin: number
  gradeMax: number
  interestScore: number
  campusScore: number
  timeScore: number
  totalScore: number
  reason: string
  scoreDetails: string[]
  actionState: string
  blockingReasons?: string[]
  myStatus?: ParticipationStatus
  myQueueTicket?: number
  eligible: boolean
  timeConflict: boolean
  full: boolean
  registrationOpen: boolean
}

export interface RecommendationPage {
  items: RecommendationView[]
  total: number
  page: number
  size: number
  allCount: number
  availableCount: number
  mineCount: number
}

export interface EnrollmentResult {
  code: string
  message: string
  activityId: number
  status: ParticipationStatus
  queueTicket?: number
  changedAt: string
}

export interface ParticipationView {
  id: number
  activityId: number
  title: string
  campusName: string
  organizerName: string
  location: string
  contact: string
  startAt: string
  endAt: string
  regStartAt: string
  regEndAt: string
  capacity: number
  phase: 'UPCOMING' | 'ONGOING' | 'ENDED'
  status: ParticipationStatus
  queueTicket?: number
  updatedAt: string
  latestReasonCode?: string
  latestReasonDetail?: string
  cancellable: boolean
  withdrawable: boolean
}

export interface ParticipationPage {
  items: ParticipationView[]
  total: number
  page: number
  size: number
  counts: { all: number; confirmed: number; waitlisted: number; history: number }
}

export interface NotificationView {
  id: number
  type: string
  title: string
  body: string
  activityId?: number
  read: boolean
  createdAt: string
  readAt?: string
}

export interface NotificationPage {
  items: NotificationView[]
  total: number
  page: number
  size: number
  unreadCount: number
}

export interface ParticipantView {
  studentId: number
  username: string
  campusName: string
  grade?: number
  status: ParticipationStatus
  queueTicket?: number
  updatedAt: string
  latestReasonCode?: string
  latestReasonDetail?: string
}

export interface OperationLog {
  id: number
  requestId: string
  activityId: number
  operatorUserId: number
  subjectStudentId: number
  action: string
  fromStatus?: string
  toStatus: string
  reasonCode?: string
  detail?: string
  createdAt: string
}

export interface ParticipantsView {
  activity: ActivityView
  participants: ParticipantView[]
  logs: OperationLog[]
}

export interface ActivityStatRow {
  activityId: number
  title: string
  startAt: string
  phase: 'UPCOMING' | 'ONGOING' | 'ENDED'
  capacity: number
  confirmed: number
  waitlisted: number
  cancelled: number
  withdrawn: number
  skipped: number
  remaining: number
  usageRate: number
}

export interface CampusStatistics {
  campusId: number
  campusName: string
  approvedActivityCount: number
  pendingActivityCount: number
  capacityTotal: number
  confirmedTotal: number
  waitlistedTotal: number
  cancelledTotal: number
  withdrawnTotal: number
  skippedTotal: number
  usageRate: number
  activities: ActivityStatRow[]
  from?: string
  to?: string
}
