<template>
  <div class="page">
    <el-card v-loading="loading">
      <template #header>
        <div class="table-header">
          <span>教务操作审计日志（共 {{ total }} 条）</span>
          <el-button size="small" @click="loadLogs">刷新</el-button>
        </div>
      </template>

      <el-table :data="records" size="small" border stripe>
        <el-table-column prop="id" label="ID" width="75" align="center" />
        <el-table-column prop="createdAt" label="操作时间" width="175">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column prop="actorName" label="操作人" width="120" />
        <el-table-column prop="action" label="操作类型" width="170">
          <template #default="{ row }">
            <el-tag :type="actionTagType(row.action)" size="small">
              {{ ACTION_TEXT[row.action] || row.action }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="targetType" label="目标类型" width="120" />
        <el-table-column prop="targetId" label="目标 ID" width="120" show-overflow-tooltip />
        <el-table-column label="操作详情" min-width="260">
          <template #default="{ row }">
            <div class="detail-cell">
              <span class="detail-preview">{{ formatDetailPreview(row.detail) }}</span>
              <el-button
                v-if="row.detail"
                link
                type="primary"
                size="small"
                @click="openDetail(row)"
              >
                查看 JSON
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-box">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :total="total"
          :page-sizes="[20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          @current-change="loadLogs"
          @size-change="handleSizeChange"
        />
      </div>
    </el-card>

    <el-dialog v-model="detailVisible" title="审计日志详情" width="600px">
      <div v-if="activeLog" class="dialog-meta">
        <span>操作人：<strong>{{ activeLog.actorName }}</strong></span>
        <span>操作：<strong>{{ ACTION_TEXT[activeLog.action] || activeLog.action }}</strong></span>
        <span>时间：<strong>{{ formatDateTime(activeLog.createdAt) }}</strong></span>
      </div>
      <pre class="json-block">{{ formattedActiveDetail }}</pre>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getAuditLogs, type AuditLogItem } from '@/api/admin'

const ACTION_TEXT: Record<string, string> = {
  IMPORT_COURSES: '导入课程数据',
  START_ROUND: '开始轮次',
  CLOSE_ROUND: '截止轮次',
  DRAW_ROUND: '执行抽签',
  PUBLISH_ROUND: '发布结果',
  RELEASE_PENDING: '释放待释放名额',
  SIMULATE_BIDS: '仿真模拟选课',
}

const loading = ref(false)
const records = ref<AuditLogItem[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(20)

const detailVisible = ref(false)
const activeLog = ref<AuditLogItem | null>(null)

const formattedActiveDetail = computed(() => {
  if (!activeLog.value?.detail) return ''
  try {
    return JSON.stringify(activeLog.value.detail, null, 2)
  } catch {
    return String(activeLog.value.detail)
  }
})

function actionTagType(action: string): '' | 'success' | 'warning' | 'info' | 'danger' {
  if (action === 'IMPORT_COURSES') return 'success'
  if (action === 'DRAW_ROUND' || action === 'RELEASE_PENDING') return 'warning'
  if (action === 'PUBLISH_ROUND') return 'success'
  return 'info'
}

function formatDateTime(value?: string) {
  if (!value) return '-'
  return value.replace('T', ' ').slice(0, 19)
}

function formatDetailPreview(detail: unknown) {
  if (detail == null) return '-'
  const raw = typeof detail === 'string' ? detail : JSON.stringify(detail)
  return raw.length > 80 ? `${raw.slice(0, 80)}...` : raw
}

function openDetail(row: AuditLogItem) {
  activeLog.value = row
  detailVisible.value = true
}

async function loadLogs() {
  loading.value = true
  try {
    const res = await getAuditLogs({ page: page.value, size: size.value })
    records.value = res.records || []
    total.value = res.total || 0
  } catch (e: any) {
    ElMessage.error(e?.message || '加载操作审计日志失败')
  } finally {
    loading.value = false
  }
}

function handleSizeChange() {
  page.value = 1
  loadLogs()
}

onMounted(loadLogs)
</script>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.table-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.detail-cell {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.detail-preview {
  color: #606266;
  font-family: Consolas, Monaco, monospace;
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.pagination-box {
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}
.dialog-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 12px;
  font-size: 13px;
  color: #606266;
}
.json-block {
  margin: 0;
  padding: 12px;
  background: #f5f7fa;
  border-radius: 6px;
  font-family: Consolas, Monaco, monospace;
  font-size: 12px;
  max-height: 360px;
  overflow: auto;
}
</style>
