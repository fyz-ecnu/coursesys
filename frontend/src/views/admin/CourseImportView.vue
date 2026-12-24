<template>
  <div class="page">
    <el-card v-loading="loadingStatus">
      <div class="status-header">
        <div>
          <h3>课程数据导入</h3>
          <div class="sub">
            <span>当前活动状态：</span>
            <el-tag :type="isDraft ? 'success' : 'warning'">
              {{ CAMPAIGN_STATE_TEXT[campaignState] || campaignState || '未知' }}
            </el-tag>
            <span class="ml12">
              已入库：课程 <strong>{{ summary.courseCount }}</strong> 门 / 教学班
              <strong>{{ summary.classCount }}</strong> 个 / 时间片
              <strong>{{ summary.meetingCount }}</strong> 条
            </span>
          </div>
        </div>
        <el-button size="small" @click="loadStatus">刷新状态</el-button>
      </div>

      <el-alert
        v-if="campaignState && !isDraft"
        class="mt12"
        type="warning"
        show-icon
        :closable="false"
        title="当前选课活动已非草稿（DRAFT）状态，后端将拒绝课程导入；如需重新导入，请先重置活动。"
      />
    </el-card>

    <el-card>
      <template #header>上传排课 JSON 文件</template>

      <el-upload
        ref="uploadRef"
        drag
        action=""
        :auto-upload="false"
        :limit="1"
        accept=".json,application/json"
        :on-change="handleFileChange"
        :on-exceed="handleExceed"
        :on-remove="handleRemove"
      >
        <div class="upload-inner">
          <div class="upload-title">将课程 JSON 文件拖到此处，或点击选择文件</div>
          <div class="upload-hint">
            支持春季排课数据（如 Parsed_2026-2027_Spring_under.json，最大 20MB），支持幂等重复导入；不提供学生名单导入。
          </div>
        </div>
      </el-upload>

      <div class="action-bar">
        <div class="file-info" v-if="selectedFile">
          已选择：<strong>{{ selectedFile.name }}</strong>（{{ formatSize(selectedFile.size) }}）
        </div>
        <div class="file-info muted" v-else>尚未选择文件</div>

        <el-button
          type="primary"
          :disabled="!selectedFile || !isDraft"
          :loading="importing"
          @click="handleImport"
        >
          {{ importing ? '正在导入，请稍候...' : '开始导入课程' }}
        </el-button>
      </div>
    </el-card>

    <el-card v-if="result">
      <template #header>
        <div class="result-header">
          <span>本次导入统计</span>
          <div class="result-actions">
            <el-button size="small" type="primary" plain @click="router.push('/admin/courses')">
              查看教学班列表
            </el-button>
            <el-button size="small" @click="router.push('/admin/rounds')">
              前往时间线
            </el-button>
          </div>
        </div>
      </template>

      <el-descriptions :column="3" border>
        <el-descriptions-item label="原始 JSON 记录数">{{ result.rawRecords }}</el-descriptions-item>
        <el-descriptions-item label="写入 / 更新课程数">{{ result.coursesUpserted }}</el-descriptions-item>
        <el-descriptions-item label="写入 / 更新教学班数">{{ result.classesUpserted }}</el-descriptions-item>
        <el-descriptions-item label="写入 / 更新时间片数">{{ result.meetingsUpserted }}</el-descriptions-item>
        <el-descriptions-item label="跳过重复行数">{{ result.duplicateRowsSkipped }}</el-descriptions-item>
        <el-descriptions-item label="无固定时间教学班数">{{ result.noTimeClasses }}</el-descriptions-item>
        <el-descriptions-item label="导入耗时">{{ result.durationMs }} ms</el-descriptions-item>
      </el-descriptions>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, type UploadFile, type UploadInstance, type UploadRawFile } from 'element-plus'
import { getDashboard, importCourses, type CourseImportResult } from '@/api/admin'
import { CAMPAIGN_STATE_TEXT } from '@/utils/constants'

const router = useRouter()
const uploadRef = ref<UploadInstance>()
const loadingStatus = ref(false)
const importing = ref(false)
const campaignState = ref('')
const selectedFile = ref<File | null>(null)
const result = ref<CourseImportResult | null>(null)

const summary = reactive({
  courseCount: 0,
  classCount: 0,
  meetingCount: 0,
})

const isDraft = computed(() => campaignState.value === 'DRAFT')

async function loadStatus() {
  loadingStatus.value = true
  try {
    const data = await getDashboard()
    campaignState.value = data.campaign?.state || ''
    summary.courseCount = data.summary?.courseCount ?? 0
    summary.classCount = data.summary?.classCount ?? 0
    summary.meetingCount = data.summary?.meetingCount ?? 0
  } catch (e: any) {
    ElMessage.error(e?.message || '获取活动状态失败')
  } finally {
    loadingStatus.value = false
  }
}

function handleFileChange(file: UploadFile) {
  if (file.raw) {
    selectedFile.value = file.raw
  }
}

function handleExceed(files: File[]) {
  uploadRef.value?.clearFiles()
  const next = files[0] as UploadRawFile | undefined
  if (next) {
    uploadRef.value?.handleStart(next)
    selectedFile.value = next
  }
}

function handleRemove() {
  selectedFile.value = null
}

function formatSize(bytes: number) {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

async function handleImport() {
  if (!selectedFile.value) return
  importing.value = true
  try {
    result.value = await importCourses(selectedFile.value)
    ElMessage.success(
      `导入成功：课程 ${result.value.coursesUpserted} 门，教学班 ${result.value.classesUpserted} 个`
    )
    await loadStatus()
  } catch (e: any) {
    ElMessage.error(e?.message || '课程导入失败')
  } finally {
    importing.value = false
  }
}

onMounted(loadStatus)
</script>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.status-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.sub {
  margin-top: 8px;
  color: #606266;
  font-size: 14px;
}
.ml12 {
  margin-left: 12px;
}
.mt12 {
  margin-top: 12px;
}
.upload-inner {
  padding: 20px 12px;
}
.upload-title {
  font-size: 15px;
  font-weight: 500;
  color: #303133;
}
.upload-hint {
  margin-top: 8px;
  font-size: 13px;
  color: #909399;
}
.action-bar {
  margin-top: 16px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.file-info {
  font-size: 13px;
  color: #303133;
}
.muted {
  color: #909399;
}
.result-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.result-actions {
  display: flex;
  gap: 8px;
}
</style>
