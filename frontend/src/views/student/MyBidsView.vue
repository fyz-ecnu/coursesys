<template>
  <div class="page">
    <el-card>
      <div class="toolbar">
        <div class="toolbar-left">
          <el-radio-group v-model="roundNo" @change="loadBids">
            <el-radio-button :value="1">第 1 轮</el-radio-button>
            <el-radio-button :value="2">第 2 轮</el-radio-button>
          </el-radio-group>
          <el-tag v-if="currentRoundNo === roundNo && currentRoundState" type="info" class="ml8">
            当前轮次 · {{ ROUND_STATE_TEXT[currentRoundState] || currentRoundState }}
          </el-tag>
          <span v-if="currentRoundNo === roundNo && remainingPoints !== null" class="points-tip">
            剩余意愿值：<strong>{{ remainingPoints }}</strong>
          </span>
        </div>
        <el-button :loading="loading" @click="refreshAll">刷新</el-button>
      </div>

      <el-alert
        v-if="notPublished"
        type="info"
        show-icon
        :closable="false"
        title="本轮已抽签但尚未发布，请等待教务发布结果后再查看中签状态"
      />
      <el-alert
        v-else-if="notStarted"
        type="info"
        show-icon
        :closable="false"
        :title="`第 ${roundNo} 轮尚未开始`"
      />

      <el-table v-else :data="bids" v-loading="loading" stripe border>
        <el-table-column prop="courseCode" label="课程号" width="120" />
        <el-table-column prop="courseName" label="课程名" min-width="160" show-overflow-tooltip />
        <el-table-column prop="jxbmc" label="教学班" min-width="180" show-overflow-tooltip />
        <el-table-column prop="points" label="投点" width="80" align="center" />
        <el-table-column prop="weightSnapshot" label="抽签权重" width="95" align="center">
          <template #default="{ row }">
            <span v-if="row.weightSnapshot != null">{{ row.weightSnapshot }}</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="105" align="center">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)" size="small">
              {{ BID_STATUS_TEXT[row.status] || row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="resultRank" label="抽签名次" width="95" align="center">
          <template #default="{ row }">
            <span v-if="row.resultRank != null">第 {{ row.resultRank }} 名</span>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" align="center">
          <template #default="{ row }">
            <template v-if="row.status === 'ACTIVE' && canModifyCurrentRound">
              <el-button link type="primary" @click="openEdit(row)">修改点数</el-button>
              <el-button link type="danger" @click="handleWithdraw(row)">撤回</el-button>
            </template>
            <span v-else class="muted">—</span>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="editVisible" title="修改志愿点数" width="360px">
      <div class="dialog-tip" v-if="editingRow">
        {{ editingRow.courseName }}（{{ editingRow.jxbmc }}）
      </div>
      <el-input-number v-model="editPoints" :min="1" :max="100" />
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" @click="handleEditSubmit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getBids,
  getSelectionInfo,
  updateBid,
  withdrawBid,
  type BidItem,
} from '@/api/student'
import { BID_STATUS_TEXT, ROUND_STATE_TEXT } from '@/utils/constants'

const roundNo = ref(1)
const currentRoundNo = ref<number | null>(null)
const currentRoundState = ref<string>('')
const remainingPoints = ref<number | null>(null)

const bids = ref<BidItem[]>([])
const loading = ref(false)
const notPublished = ref(false)
const notStarted = ref(false)

const editVisible = ref(false)
const editPoints = ref(1)
const editingRow = ref<BidItem | null>(null)

const canModifyCurrentRound = computed(
  () => currentRoundNo.value === roundNo.value && currentRoundState.value === 'BIDDING'
)

function statusTagType(status: string): 'primary' | 'success' | 'danger' | 'info' {
  if (status === 'WON') return 'success'
  if (status === 'LOST') return 'danger'
  if (status === 'ACTIVE') return 'primary'
  return 'info'
}

async function syncSelectionInfo(selectDefaultRound = false) {
  try {
    const info = await getSelectionInfo()
    currentRoundNo.value = info.round?.roundNo ?? null
    currentRoundState.value = info.round?.state ?? ''
    remainingPoints.value = info.points?.remaining ?? null
    if (selectDefaultRound && info.round?.roundNo >= 2) {
      roundNo.value = 2
    }
  } catch {
    // 忽略概览加载失败，继续加载志愿列表
  }
}

async function loadBids() {
  loading.value = true
  notPublished.value = false
  notStarted.value = false
  try {
    bids.value = await getBids(roundNo.value)
  } catch (e: any) {
    if (e?.code === 'RESULT_NOT_PUBLISHED') {
      notPublished.value = true
      bids.value = []
    } else if (e?.code === 'ROUND_NOT_OPEN') {
      notStarted.value = true
      bids.value = []
    } else {
      ElMessage.error(e?.message || '加载志愿与结果失败')
    }
  } finally {
    loading.value = false
  }
}

async function refreshAll() {
  await syncSelectionInfo(false)
  await loadBids()
}

function openEdit(row: BidItem) {
  editingRow.value = row
  editPoints.value = row.points
  editVisible.value = true
}

async function handleEditSubmit() {
  if (!editingRow.value) return
  try {
    await updateBid(editingRow.value.bidId, editPoints.value)
    ElMessage.success('修改成功')
    editVisible.value = false
    await refreshAll()
  } catch (e: any) {
    ElMessage.error(e?.message || '修改失败')
  }
}

async function handleWithdraw(row: BidItem) {
  try {
    await ElMessageBox.confirm('确认撤回该志愿？撤回后将返还本轮意愿值。', '提示', {
      type: 'warning',
    })
    await withdrawBid(row.bidId)
    ElMessage.success('已撤回')
    await refreshAll()
  } catch (e: any) {
    if (e !== 'cancel') {
      ElMessage.error(e?.message || '撤回失败')
    }
  }
}

onMounted(async () => {
  await syncSelectionInfo(true)
  await loadBids()
})
</script>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
  gap: 12px;
  flex-wrap: wrap;
}
.toolbar-left {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.ml8 {
  margin-left: 4px;
}
.points-tip {
  font-size: 13px;
  color: #606266;
  margin-left: 8px;
}
.dialog-tip {
  margin-bottom: 12px;
  font-size: 13px;
  color: #606266;
}
.muted {
  color: #c0c4cc;
}
</style>
