<template>
  <div class="page" v-loading="loading">
    <el-card>
      <div class="header">
        <div>
          <h3>{{ dashboard?.campaign.name || '选课活动' }}</h3>
          <div class="sub">
            <el-tag>{{ campaignStateText }}</el-tag>
            <span class="ml8">当前轮次：{{ currentRoundText }}</span>
          </div>
        </div>
        <el-button :loading="loading" @click="loadAll">刷新</el-button>
      </div>
      <el-alert
        v-if="loadError"
        class="load-error"
        type="error"
        :title="loadError"
        :closable="false"
        show-icon
      />
    </el-card>

    <template v-if="dashboard">
      <el-card>
        <template #header>
          <div class="card-header">
            <span>三轮手动时间线</span>
            <span class="muted">每个轮次只展示当前状态允许执行的动作</span>
          </div>
        </template>

        <el-steps :active="activeStep" finish-status="success" align-center>
          <el-step
            v-for="round in roundViews"
            :key="round.roundNo"
            :title="`第 ${round.roundNo} 轮`"
            :description="stateText(round.state)"
          />
        </el-steps>

        <el-row :gutter="12" class="round-grid">
          <el-col v-for="round in roundViews" :key="round.roundNo" :span="8">
            <el-card class="round-card" shadow="never">
              <div class="round-head">
                <div>
                  <div class="round-title">第 {{ round.roundNo }} 轮</div>
                  <div class="round-sub">{{ ROUND_DESCRIPTIONS[round.roundNo] }}</div>
                </div>
                <el-tag :type="roundTagType(round.state)">{{ stateText(round.state) }}</el-tag>
              </div>
              <div class="round-body">
                <p class="round-hint">{{ round.hint }}</p>
                <el-button
                  v-if="round.action"
                  :type="actionButtonType(round.action.type)"
                  :disabled="actionLoading"
                  @click="requestAction(round.action)"
                >
                  {{ round.action.label }}
                </el-button>
                <span v-else class="muted">当前没有可执行动作</span>
              </div>
            </el-card>
          </el-col>
        </el-row>
      </el-card>

      <el-card>
        <template #header>
          <div class="card-header">
            <span>一键仿真模拟选课</span>
            <span class="muted">批量生成真实学生投点，重点制造「文化、审美与诠释」等热门通识课超额竞争</span>
          </div>
        </template>

        <div class="sim-bar">
          <div class="sim-desc">
            <div>
              在第 1 轮或第 2 轮处于「填报中」时，可一键模拟大批学生投点（自动保留演示账号
              <strong>20230001</strong> 不参与模拟，方便你登录体验意愿值加权抽签）。
            </div>
            <div class="release-hint" v-if="biddingRoundNo">
              当前可仿真轮次：<strong>第 {{ biddingRoundNo }} 轮（填报中）</strong>
            </div>
            <div class="release-hint" v-else>
              请先开始第 1 轮或第 2 轮（使其进入「填报中」状态）后再执行仿真。
            </div>
          </div>
          <div class="sim-controls">
            <el-select v-model="simStudentCount" style="width: 140px" :disabled="!biddingRoundNo || simLoading">
              <el-option :value="300" label="模拟 300 人" />
              <el-option :value="600" label="模拟 600 人" />
              <el-option :value="1000" label="模拟 1000 人" />
            </el-select>
            <el-button
              type="success"
              :disabled="!biddingRoundNo || actionLoading"
              :loading="simLoading"
              @click="handleSimulate"
            >
              {{ biddingRoundNo ? `一键仿真投点（第 ${biddingRoundNo} 轮）` : '一键仿真投点' }}
            </el-button>
          </div>
        </div>

        <template v-if="simResult">
          <el-divider />
          <div class="sim-summary">
            <span>第 {{ simResult.roundNo }} 轮仿真完成：</span>
            <span>参与学生 <strong>{{ simResult.simulatedStudents }}</strong> 人，</span>
            <span>生成志愿 <strong>{{ simResult.bidsCreated }}</strong> 条，</span>
            <span>超额竞争教学班 <strong>{{ simResult.oversubscribedClassCount }}</strong> 个</span>
            <span class="muted ml8">（耗时 {{ simResult.durationMs }} ms）</span>
          </div>
          <el-table
            v-if="simResult.topHotClasses.length"
            :data="simResult.topHotClasses"
            size="small"
            border
            stripe
            class="sim-table"
          >
            <el-table-column prop="courseName" label="热门课程名称" min-width="150" show-overflow-tooltip />
            <el-table-column prop="kzmc" label="课程分类" width="140" show-overflow-tooltip>
              <template #default="{ row }">
                <el-tag v-if="row.kzmc" size="small" type="warning">{{ row.kzmc }}</el-tag>
                <span v-else class="muted">—</span>
              </template>
            </el-table-column>
            <el-table-column prop="jxbmc" label="教学班" min-width="170" show-overflow-tooltip />
            <el-table-column prop="availableSeats" label="当前余量" width="85" align="right" />
            <el-table-column prop="bidCount" label="投点人数" width="85" align="right" />
            <el-table-column label="竞争倍数" width="95" align="center">
              <template #default="{ row }">
                <el-tag :type="row.bidCount > row.availableSeats ? 'danger' : 'info'" size="small">
                  {{ row.availableSeats > 0 ? (row.bidCount / row.availableSeats).toFixed(1) + 'x' : '-' }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </el-card>

      <el-card>
        <template #header>
          <div class="card-header">
            <span>模拟 12:00 放号</span>
            <span class="muted">第三轮退课暂存名额统一释放</span>
          </div>
        </template>

        <div class="release-grid">
          <div>
            <div class="stat-label">待释放名额总数</div>
            <div class="stat-value">{{ dashboard.pendingReleaseTotal ?? 0 }}</div>
            <div class="release-hint">
              学生退课后名额进入待释放池，教务点击放号后才会重新公开。
            </div>
          </div>
          <div class="release-action">
            <el-button
              type="warning"
              :disabled="!canRelease || actionLoading"
              :loading="actionLoading && pendingAction?.type === 'release'"
              @click="requestRelease"
            >
              模拟 12:00 放号
            </el-button>
            <div v-if="!canRelease" class="release-hint">{{ releaseUnavailableHint }}</div>
          </div>
        </div>

        <el-divider />

        <div class="latest-release">
          <template v-if="latestRelease">
            <span class="stat-label">最近一次放号：</span>
            <span>{{ formatDateTime(latestRelease.createdAt) }}</span>
            <span class="ml8">
              释放 <strong>{{ latestRelease.releasedCount }}</strong> 个名额，涉及
              <strong>{{ latestRelease.classCount }}</strong> 个教学班
            </span>
            <span v-if="latestRelease.batchId" class="ml8">批次 #{{ latestRelease.batchId }}</span>
          </template>
          <span v-else class="muted">尚无放号记录</span>
        </div>
      </el-card>
    </template>

    <el-card v-else-if="!loading" class="empty-card">
      <el-empty description="暂无选课活动数据，请确认教务总览接口可用后刷新" />
    </el-card>

    <ConfirmActionDialog
      v-model:visible="dialogVisible"
      :title="pendingAction?.title || ''"
      :content="pendingAction?.content || ''"
      :loading="actionLoading"
      @confirm="handleConfirm"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  closeRound,
  drawRound,
  getAuditLogs,
  getDashboard,
  getRoundStats,
  getStatsOverview,
  publishRound,
  releasePending,
  simulateRoundBids,
  startRound,
  type AuditLogItem,
  type RoundStats,
  type SimulateBidsResult,
} from '@/api/admin'
import ConfirmActionDialog from '@/components/ConfirmActionDialog.vue'
import { CAMPAIGN_STATE_TEXT, ROUND_STATE_TEXT } from '@/utils/constants'

type ActionType = 'start' | 'close' | 'draw' | 'publish' | 'release'
type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger'

interface ActionDescriptor {
  type: ActionType
  roundNo?: number
  label: string
  title: string
  content: string
}

interface RoundView {
  roundNo: number
  state: string
  hint: string
  action: ActionDescriptor | null
}

interface LatestRelease {
  batchId: number | null
  releasedCount: number
  classCount: number
  createdAt: string
}

interface TimelineData {
  campaign: {
    name: string
    state: string
    currentRound: number
  }
  rounds: Array<{ roundNo: number; state: string }>
  pendingReleaseTotal: number
}

const ROUND_DESCRIPTIONS: Record<number, string> = {
  1: '意愿值填报与加权抽签',
  2: '独立意愿值填报与加权抽签',
  3: '实时抢课与模拟放号',
}

const dashboard = ref<TimelineData | null>(null)
const loading = ref(false)
const loadError = ref('')
const actionLoading = ref(false)
const dialogVisible = ref(false)
const pendingAction = ref<ActionDescriptor | null>(null)
const latestRelease = ref<LatestRelease | null>(null)

const campaignState = computed(() => dashboard.value?.campaign.state ?? '')

const campaignStateText = computed(
  () => CAMPAIGN_STATE_TEXT[campaignState.value] || campaignState.value || '未加载'
)

const currentRoundText = computed(() => {
  const roundNo = dashboard.value?.campaign.currentRound
  return roundNo && roundNo > 0 ? `第 ${roundNo} 轮` : '尚未开始'
})

const roundStates = computed<Record<number, string>>(() => {
  const result: Record<number, string> = {}
  for (const round of dashboard.value?.rounds ?? []) {
    result[round.roundNo] = round.state
  }
  return result
})

const roundViews = computed<RoundView[]>(() =>
  [1, 2, 3].map((roundNo) => {
    const state = roundStates.value[roundNo] ?? 'NOT_STARTED'
    const view = describeRound(roundNo, state)
    return { roundNo, state, ...view }
  })
)

const activeStep = computed(() => {
  if (roundStates.value[1] !== 'PUBLISHED') return 0
  if (roundStates.value[2] !== 'PUBLISHED') return 1
  if (roundStates.value[3] === 'CLOSED') return 3
  return 2
})

const canRelease = computed(
  () => campaignState.value === 'RUNNING' && roundStates.value[3] === 'GRABBING'
)

const releaseUnavailableHint = computed(() => {
  if (!dashboard.value) return '尚未加载选课活动。'
  if (campaignState.value === 'FINISHED' || roundStates.value[3] === 'CLOSED') {
    return '活动已结束，不能再放号。'
  }
  if (campaignState.value !== 'RUNNING') {
    return '活动尚未开始，不能放号。'
  }
  return '仅第 3 轮 GRABBING 状态可以放号。'
})

function stateText(state: string) {
  return ROUND_STATE_TEXT[state] || state
}

function roundTagType(state: string): TagType {
  switch (state) {
    case 'BIDDING':
      return 'primary'
    case 'CLOSED':
      return 'warning'
    case 'DRAWN':
      return 'warning'
    case 'PUBLISHED':
      return 'success'
    case 'GRABBING':
      return 'danger'
    default:
      return 'info'
  }
}

function actionButtonType(type: ActionType): TagType {
  switch (type) {
    case 'close':
      return 'warning'
    case 'draw':
      return 'danger'
    case 'publish':
      return 'success'
    case 'release':
      return 'warning'
    default:
      return 'primary'
  }
}

function describeRound(
  roundNo: number,
  state: string
): { hint: string; action: ActionDescriptor | null } {
  switch (state) {
    case 'NOT_STARTED': {
      if (roundNo === 1 && campaignState.value === 'DRAFT') {
        return {
          hint: '活动处于草稿状态，开始后学生即可填报第 1 轮志愿。',
          action: {
            type: 'start',
            roundNo,
            label: '开始第 1 轮',
            title: '开始第 1 轮',
            content: '开始第 1 轮后，学生即可填报志愿。确认开始第 1 轮？',
          },
        }
      }
      if (
        roundNo === 2 &&
        campaignState.value === 'RUNNING' &&
        roundStates.value[1] === 'PUBLISHED'
      ) {
        return {
          hint: '第 1 轮结果已发布，可以开始第 2 轮。',
          action: {
            type: 'start',
            roundNo,
            label: '开始第 2 轮',
            title: '开始第 2 轮',
            content: '开始第 2 轮后，学生将获得本轮独立的意愿值。确认开始第 2 轮？',
          },
        }
      }
      if (
        roundNo === 3 &&
        campaignState.value === 'RUNNING' &&
        roundStates.value[2] === 'PUBLISHED'
      ) {
        return {
          hint: '第 2 轮结果已发布，可以开始第 3 轮实时抢课。',
          action: {
            type: 'start',
            roundNo,
            label: '开始第 3 轮',
            title: '开始第 3 轮',
            content: '开始第 3 轮后，学生即可实时抢剩余名额。确认开始第 3 轮？',
          },
        }
      }
      if (roundNo === 1) {
        return {
          hint: '当前活动状态与第 1 轮状态不匹配，请刷新后重试。',
          action: null,
        }
      }
      return {
        hint: `等待第 ${roundNo - 1} 轮结果发布后才能开始本轮。`,
        action: null,
      }
    }
    case 'BIDDING': {
      if (campaignState.value !== 'RUNNING') {
        return { hint: '活动不在进行中，无法结束本轮。', action: null }
      }
      const closeMessage =
        roundNo === 1
          ? '结束第 1 轮后将冻结所有志愿。确认结束第 1 轮？'
          : `结束第 ${roundNo} 轮后将冻结所有志愿。确认结束第 ${roundNo} 轮？`
      return {
        hint: '学生正在填报志愿；结束后志愿和意愿值冻结，进入抽签阶段。',
        action: {
          type: 'close',
          roundNo,
          label: `结束第 ${roundNo} 轮`,
          title: `结束第 ${roundNo} 轮`,
          content: closeMessage,
        },
      }
    }
    case 'CLOSED': {
      if (roundNo === 3) {
        return { hint: '第 3 轮已结束，活动不可再写入。', action: null }
      }
      if (campaignState.value !== 'RUNNING') {
        return { hint: '活动不在进行中，无法执行抽签。', action: null }
      }
      return {
        hint: '志愿已冻结，等待执行抽签。',
        action: {
          type: 'draw',
          roundNo,
          label: `执行第 ${roundNo} 轮抽签`,
          title: `执行第 ${roundNo} 轮抽签`,
          content: `抽签后不能撤回志愿，确认执行第 ${roundNo} 轮抽签？`,
        },
      }
    }
    case 'DRAWN': {
      if (roundNo === 3) {
        return { hint: '第 3 轮不支持抽签。', action: null }
      }
      if (campaignState.value !== 'RUNNING') {
        return { hint: '活动不在进行中，无法发布结果。', action: null }
      }
      return {
        hint: '抽签已完成，但学生端尚不可见；发布后才显示中签和落选结果。',
        action: {
          type: 'publish',
          roundNo,
          label: `发布第 ${roundNo} 轮结果`,
          title: `发布第 ${roundNo} 轮结果`,
          content: `发布后学生可见第 ${roundNo} 轮中签和落选结果，确认发布？`,
        },
      }
    }
    case 'PUBLISHED':
      return { hint: '本轮已完成，学生端可见本轮结果。', action: null }
    case 'GRABBING': {
      if (roundNo !== 3 || campaignState.value !== 'RUNNING') {
        return { hint: '当前不在第 3 轮抢课阶段。', action: null }
      }
      return {
        hint: '学生正在实时抢课；待释放名额请在下方放号区域释放。',
        action: {
          type: 'close',
          roundNo,
          label: '结束第 3 轮',
          title: '结束第 3 轮',
          content: '结束第 3 轮后活动不可再写入。确认结束第 3 轮？',
        },
      }
    }
    default:
      return { hint: `未知轮次状态：${state}`, action: null }
  }
}

function requestAction(action: ActionDescriptor) {
  pendingAction.value = action
  dialogVisible.value = true
}

function requestRelease() {
  if (!canRelease.value) return
  pendingAction.value = {
    type: 'release',
    label: '模拟 12:00 放号',
    title: '模拟 12:00 放号',
    content: '模拟 12:00 放号会一次性释放所有待释放名额。确认继续？',
  }
  dialogVisible.value = true
}

async function handleConfirm() {
  if (!pendingAction.value || actionLoading.value) return
  const action = pendingAction.value
  actionLoading.value = true
  try {
    if (action.type === 'release') {
      const result: any = await releasePending()
      if (Number(result?.releasedCount ?? 0) > 0) {
        ElMessage.success(
          `放号完成：释放 ${result.releasedCount} 个名额，涉及 ${result.classCount} 个教学班`
        )
      } else {
        ElMessage.info('放号完成：当前没有待释放名额')
      }
    } else if (!action.roundNo) {
      ElMessage.error('缺少轮次信息')
      return
    } else if (action.type === 'start') {
      await startRound(action.roundNo)
      ElMessage.success(`第 ${action.roundNo} 轮已开始`)
    } else if (action.type === 'close') {
      await closeRound(action.roundNo)
      ElMessage.success(`第 ${action.roundNo} 轮已结束`)
    } else if (action.type === 'draw') {
      const result: any = await drawRound(action.roundNo)
      ElMessage.success(
        `第 ${action.roundNo} 轮抽签完成：志愿 ${result?.bidCount ?? 0}，中签 ${result?.winnerCount ?? 0}，落选 ${result?.loserCount ?? 0}`
      )
    } else if (action.type === 'publish') {
      await publishRound(action.roundNo)
      ElMessage.success(`第 ${action.roundNo} 轮结果已发布`)
    }
    dialogVisible.value = false
    pendingAction.value = null
    await loadAll()
  } catch (e: any) {
    ElMessage.error(e?.message || '操作失败')
    if (e?.code === 'ROUND_STATE_CONFLICT' || e?.code === 'NETWORK_ERROR') {
      dialogVisible.value = false
      pendingAction.value = null
      await loadAll()
    }
  } finally {
    actionLoading.value = false
  }
}

function parseReleaseDetail(log: AuditLogItem): LatestRelease | null {
  let detail: any = log.detail
  if (typeof detail === 'string') {
    try {
      detail = JSON.parse(detail)
    } catch {
      return null
    }
  }
  if (!detail || typeof detail !== 'object') return null
  const releasedCount = Number(detail.releasedCount ?? 0)
  if (!Number.isFinite(releasedCount)) return null
  return {
    batchId: detail.batchId == null ? null : Number(detail.batchId),
    releasedCount,
    classCount: Number(detail.classCount ?? 0) || 0,
    createdAt: log.createdAt,
  }
}

async function loadLatestRelease() {
  try {
    const page = await getAuditLogs({ page: 1, size: 100 })
    const latest = page.records.find((record) => record.action === 'RELEASE_PENDING')
    latestRelease.value = latest ? parseReleaseDetail(latest) : null
  } catch {
    latestRelease.value = null
  }
}

function normalizeRounds(rounds: RoundStats[]): Array<{ roundNo: number; state: string }> {
  const byRoundNo = new Map<number, string>()
  for (const round of rounds) {
    byRoundNo.set(round.roundNo, round.state)
  }
  return [1, 2, 3].map((roundNo) => ({
    roundNo,
    state: byRoundNo.get(roundNo) ?? 'NOT_STARTED',
  }))
}

function inferCampaignState(rounds: Array<{ roundNo: number; state: string }>) {
  if (rounds.find((round) => round.roundNo === 3)?.state === 'CLOSED') {
    return 'FINISHED'
  }
  return rounds.some((round) => round.state !== 'NOT_STARTED') ? 'RUNNING' : 'DRAFT'
}

function inferCurrentRound(rounds: Array<{ roundNo: number; state: string }>) {
  const startedRounds = rounds
    .filter((round) => round.state !== 'NOT_STARTED')
    .map((round) => round.roundNo)
  return startedRounds.length > 0 ? Math.max(...startedRounds) : 0
}

async function loadTimelineData(): Promise<TimelineData> {
  try {
    const data = await getDashboard()
    return {
      campaign: {
        name: data.campaign.name || '选课活动',
        state: data.campaign.state,
        currentRound: data.campaign.currentRound,
      },
      rounds: data.rounds,
      pendingReleaseTotal: data.pendingReleaseTotal,
    }
  } catch {
    // 总览接口暂不可用时，使用已有的轮次统计和容量统计恢复时间线所需数据。
    const [overview, result] = await Promise.all([getStatsOverview(), getRoundStats()])
    const rounds = normalizeRounds(result)
    return {
      campaign: {
        name: '选课活动',
        state: inferCampaignState(rounds),
        currentRound: inferCurrentRound(rounds),
      },
      rounds,
      pendingReleaseTotal: overview.pendingReleaseCount ?? 0,
    }
  }
}

async function loadAll() {
  loading.value = true
  loadError.value = ''
  try {
    dashboard.value = await loadTimelineData()
    await loadLatestRelease()
  } catch (e: any) {
    loadError.value = e?.message || '加载时间线数据失败，请确认教务后端接口可用'
    dashboard.value = null
  } finally {
    loading.value = false
  }
}

function formatDateTime(value: string) {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  return date.toLocaleString('zh-CN', { hour12: false })
}

const simStudentCount = ref(600)
const simLoading = ref(false)
const simResult = ref<SimulateBidsResult | null>(null)

const biddingRoundNo = computed(() => {
  const rounds = dashboard.value?.rounds || []
  const active = rounds.find(
    (r) => (r.roundNo === 1 || r.roundNo === 2) && r.state === 'BIDDING'
  )
  return active ? active.roundNo : null
})

async function handleSimulate() {
  if (!biddingRoundNo.value) return
  simLoading.value = true
  try {
    simResult.value = await simulateRoundBids(biddingRoundNo.value, simStudentCount.value)
    ElMessage.success(
      `仿真完成：已为 ${simResult.value.simulatedStudents} 名学生生成 ${simResult.value.bidsCreated} 条志愿，产生 ${simResult.value.oversubscribedClassCount} 个超额竞争教学班`
    )
    await loadAll()
  } catch (e: any) {
    ElMessage.error(e?.message || '仿真模拟选课失败')
  } finally {
    simLoading.value = false
  }
}

onMounted(loadAll)
</script>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
.sub {
  margin-top: 8px;
  color: #606266;
}
.ml8 {
  margin-left: 8px;
}
.load-error {
  margin-top: 12px;
}
.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}
.round-grid {
  margin-top: 20px;
}
.round-card {
  height: 100%;
}
.round-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 8px;
}
.round-title {
  font-weight: 600;
  font-size: 15px;
}
.round-sub {
  margin-top: 4px;
  color: #909399;
  font-size: 12px;
}
.round-body {
  margin-top: 16px;
  min-height: 110px;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 12px;
}
.round-hint {
  margin: 0;
  color: #606266;
  font-size: 13px;
  line-height: 1.6;
}
.release-grid {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 24px;
}
.release-action {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 8px;
}
.stat-label {
  color: #909399;
  font-size: 13px;
}
.stat-value {
  font-size: 30px;
  font-weight: 600;
  margin-top: 6px;
}
.release-hint {
  margin-top: 8px;
  color: #909399;
  font-size: 12px;
  line-height: 1.5;
}
.latest-release {
  color: #606266;
  font-size: 13px;
}
.muted {
  color: #909399;
  font-size: 12px;
}
.empty-card {
  min-height: 240px;
}
.sim-bar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 20px;
  flex-wrap: wrap;
}
.sim-desc {
  flex: 1;
  min-width: 260px;
  font-size: 13px;
  color: #606266;
  line-height: 1.6;
}
.sim-controls {
  display: flex;
  align-items: center;
  gap: 10px;
}
.sim-summary {
  font-size: 13px;
  color: #303133;
  margin-bottom: 10px;
}
.sim-table {
  margin-top: 8px;
}
</style>
