export const TOKEN_KEY = 'token'
export const USER_KEY = 'user'

export type Role = 'STUDENT' | 'ADMIN'

export interface UserInfo {
  id: number
  username: string
  role: Role
  displayName: string
  studentProfile?: {
    studentNo: string
    gradeYear: number
    college: string
    major: string
  }
}

export const ROUND_STATE_TEXT: Record<string, string> = {
  NOT_STARTED: '未开始',
  BIDDING: '填报中',
  CLOSED: '已截止',
  DRAWN: '已抽签',
  PUBLISHED: '已发布',
  GRABBING: '抢课中',
}

export const CAMPAIGN_STATE_TEXT: Record<string, string> = {
  DRAFT: '草稿',
  RUNNING: '进行中',
  FINISHED: '已结束',
}

export const BID_STATUS_TEXT: Record<string, string> = {
  ACTIVE: '待筛选',
  WON: '已中签',
  LOST: '未中签',
  WITHDRAWN: '已撤回',
}

export const ENROLLMENT_SOURCE_TEXT: Record<string, string> = {
  LOTTERY: '抽签',
  FCFS: '抢课',
}