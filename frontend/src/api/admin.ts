import http from './http'

export interface AdminDashboardData {
  campaign: {
    id: number
    name: string
    term: string
    state: string
    currentRound: number
  }
  rounds: Array<{ roundNo: number; state: string }>
  pendingReleaseTotal: number
  summary: {
    studentCount: number
    courseCount: number
    classCount: number
    meetingCount: number
    totalCapacity: number
    enrolledCount: number
    pendingReleaseCount: number
  }
}

export interface StatsOverview {
  studentCount: number
  courseCount: number
  classCount: number
  totalCapacity: number
  enrolledCount: number
  pendingReleaseCount: number
  fillRate: number
}

export interface RoundStats {
  roundNo: number
  state: string
  bidCount: number
  bidStudentCount: number
  winnerCount: number
  loserCount: number
  withdrawnBidCount: number
  averagePoints: number
}

export interface ClassStats {
  classId: number
  jxbmc: string
  courseName: string
  capacity: number
  enrolledCount: number
  pendingReleaseCount: number
  availableCount: number
  fillRate: number
  bidCount: number
}

export interface AuditLogItem {
  id: number
  actorName: string
  action: string
  targetType: string
  targetId: string
  detail: any
  createdAt: string
}

export interface PageResult<T> {
  records: T[]
  total: number
  page: number
  size: number
}

export interface AdminClassItem {
  id: number
  jxbmc: string
  courseCode: string
  courseName: string
  teacher: string
  teachingTeam?: string
  college?: string
  credits?: number
  courseType?: string
  capacity: number
  enrolledCount: number
  pendingReleaseCount: number
  availableCount: number
  scheduleText?: string
  locationText?: string
  restrictionText?: string
  gradeText?: string
}

export interface CourseImportResult {
  rawRecords: number
  coursesUpserted: number
  classesUpserted: number
  meetingsUpserted: number
  duplicateRowsSkipped: number
  noTimeClasses: number
  durationMs: number
}

export interface SimulateHotClass {
  classId: number
  jxbmc: string
  courseName: string
  kzmc: string
  capacity: number
  availableSeats: number
  bidCount: number
}

export interface SimulateBidsResult {
  roundNo: number
  simulatedStudents: number
  bidsCreated: number
  hotClassCount: number
  oversubscribedClassCount: number
  durationMs: number
  topHotClasses: SimulateHotClass[]
}

export function getDashboard(): Promise<AdminDashboardData> {
  return http.get('/admin/dashboard') as unknown as Promise<AdminDashboardData>
}

export function startRound(roundNo: number) {
  return http.post(`/admin/rounds/${roundNo}/start`, null, { timeout: 60000 })
}

export function closeRound(roundNo: number) {
  return http.post(`/admin/rounds/${roundNo}/close`, null, { timeout: 60000 })
}

export function drawRound(roundNo: number) {
  return http.post(`/admin/rounds/${roundNo}/draw`, null, { timeout: 120000 })
}

export function publishRound(roundNo: number) {
  return http.post(`/admin/rounds/${roundNo}/publish`, null, { timeout: 60000 })
}

export function releasePending() {
  return http.post('/admin/rounds/3/release-pending', null, { timeout: 60000 })
}

export function simulateRoundBids(roundNo: number, studentCount = 600): Promise<SimulateBidsResult> {
  return http.post(`/admin/rounds/${roundNo}/simulate`, null, {
    params: { studentCount },
    timeout: 30000,
  }) as unknown as Promise<SimulateBidsResult>
}

export function getAdminClasses(params?: {
  keyword?: string
  college?: string
  courseType?: string
  hasSeat?: boolean
  isFull?: boolean
  page?: number
  size?: number
}): Promise<PageResult<AdminClassItem>> {
  return http.get('/admin/classes', { params }) as unknown as Promise<PageResult<AdminClassItem>>
}

export function importCourses(file: File): Promise<CourseImportResult> {
  const formData = new FormData()
  formData.append('file', file)
  return http.post('/admin/import/courses', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 120000,
  }) as unknown as Promise<CourseImportResult>
}

export function getStatsOverview(): Promise<StatsOverview> {
  return http.get('/admin/stats/overview') as unknown as Promise<StatsOverview>
}

export function getRoundStats(): Promise<RoundStats[]> {
  return http.get('/admin/stats/rounds') as unknown as Promise<RoundStats[]>
}

export function getClassStats(params?: { sort?: string; limit?: number }): Promise<ClassStats[]> {
  return http.get('/admin/stats/classes', { params }) as unknown as Promise<ClassStats[]>
}

export function getAuditLogs(params?: { page?: number; size?: number }): Promise<PageResult<AuditLogItem>> {
  return http.get('/admin/logs', { params }) as unknown as Promise<PageResult<AuditLogItem>>
}