<template>
  <div class="page">
    <el-card>
      <el-form :inline="true" :model="filters" class="filter-form" @submit.prevent="handleSearch">
        <el-form-item label="关键词">
          <el-input
            v-model="filters.keyword"
            placeholder="课程名 / 课程号 / 教学班 / 教师"
            clearable
            style="width: 240px"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="学院">
          <el-input
            v-model="filters.college"
            placeholder="开课学院"
            clearable
            style="width: 160px"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="课程性质">
          <el-input
            v-model="filters.courseType"
            placeholder="如 必修 / 选修"
            clearable
            style="width: 140px"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="名额状态">
          <el-select v-model="filters.seatMode" style="width: 130px" @change="handleSearch">
            <el-option label="全部教学班" value="all" />
            <el-option label="仅有余量" value="hasSeat" />
            <el-option label="仅已满员" value="isFull" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="handleSearch">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card v-loading="loading">
      <template #header>
        <div class="table-header">
          <span>教学班列表（共 {{ total }} 个）</span>
          <el-button size="small" @click="loadClasses">刷新</el-button>
        </div>
      </template>

      <el-table :data="records" size="small" border stripe>
        <el-table-column prop="jxbmc" label="教学班" min-width="150" show-overflow-tooltip />
        <el-table-column prop="courseCode" label="课程号" width="115" />
        <el-table-column prop="courseName" label="课程名称" min-width="160" show-overflow-tooltip />
        <el-table-column prop="teacher" label="主讲教师" width="100" show-overflow-tooltip />
        <el-table-column prop="college" label="开课学院" min-width="130" show-overflow-tooltip />
        <el-table-column prop="credits" label="学分" width="65" align="center">
          <template #default="{ row }">{{ row.credits ?? '-' }}</template>
        </el-table-column>
        <el-table-column prop="courseType" label="性质" width="95" show-overflow-tooltip />
        <el-table-column prop="scheduleText" label="上课时间" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.scheduleText || '无固定时间' }}</template>
        </el-table-column>
        <el-table-column prop="locationText" label="上课地点" min-width="130" show-overflow-tooltip>
          <template #default="{ row }">{{ row.locationText || '-' }}</template>
        </el-table-column>
        <el-table-column prop="capacity" label="容量" width="70" align="right" />
        <el-table-column prop="enrolledCount" label="已占" width="70" align="right" />
        <el-table-column prop="pendingReleaseCount" label="待释放" width="75" align="right">
          <template #default="{ row }">
            <el-tag v-if="row.pendingReleaseCount > 0" type="warning" size="small">
              {{ row.pendingReleaseCount }}
            </el-tag>
            <span v-else>0</span>
          </template>
        </el-table-column>
        <el-table-column prop="availableCount" label="公开余量" width="85" align="center">
          <template #default="{ row }">
            <el-tag :type="row.availableCount > 0 ? 'success' : 'danger'" size="small">
              {{ row.availableCount }}
            </el-tag>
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
          @current-change="loadClasses"
          @size-change="handleSizeChange"
        />
      </div>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getAdminClasses, type AdminClassItem } from '@/api/admin'

const loading = ref(false)
const records = ref<AdminClassItem[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(20)

const filters = reactive({
  keyword: '',
  college: '',
  courseType: '',
  seatMode: 'all' as 'all' | 'hasSeat' | 'isFull',
})

async function loadClasses() {
  loading.value = true
  try {
    const params: {
      keyword?: string
      college?: string
      courseType?: string
      hasSeat?: boolean
      isFull?: boolean
      page: number
      size: number
    } = {
      page: page.value,
      size: size.value,
    }
    if (filters.keyword.trim()) params.keyword = filters.keyword.trim()
    if (filters.college.trim()) params.college = filters.college.trim()
    if (filters.courseType.trim()) params.courseType = filters.courseType.trim()
    if (filters.seatMode === 'hasSeat') params.hasSeat = true
    if (filters.seatMode === 'isFull') params.isFull = true

    const res = await getAdminClasses(params)
    records.value = res.records || []
    total.value = res.total || 0
  } catch (e: any) {
    ElMessage.error(e?.message || '加载教学班列表失败')
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  page.value = 1
  loadClasses()
}

function handleReset() {
  filters.keyword = ''
  filters.college = ''
  filters.courseType = ''
  filters.seatMode = 'all'
  page.value = 1
  loadClasses()
}

function handleSizeChange() {
  page.value = 1
  loadClasses()
}

onMounted(loadClasses)
</script>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.filter-form {
  display: flex;
  flex-wrap: wrap;
  row-gap: 4px;
}
.table-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.pagination-box {
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}
</style>
