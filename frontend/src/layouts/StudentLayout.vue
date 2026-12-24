<template>
  <el-container class="layout-root">
    <el-header class="layout-header">
      <div class="brand">高校选课系统 · 学生端</div>
      <el-menu mode="horizontal" :default-active="route.path" router class="nav-menu">
        <el-menu-item index="/student/selection">选课</el-menu-item>
        <el-menu-item index="/student/bids">我的志愿</el-menu-item>
        <el-menu-item index="/student/enrollments">我的课程</el-menu-item>
        <el-menu-item index="/student/timetable">我的课表</el-menu-item>
      </el-menu>
      <div class="user-box">
        <span>{{ auth.user?.displayName || auth.user?.username }}</span>
        <el-button link type="primary" @click="handleLogout">退出</el-button>
      </div>
    </el-header>
    <el-main class="layout-main">
      <router-view />
    </el-main>
  </el-container>
</template>

<script setup lang="ts">
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

function handleLogout() {
  auth.logout()
  router.push('/login')
}
</script>

<style scoped>
.layout-root {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}
.layout-header {
  display: flex;
  align-items: center;
  gap: 24px;
  border-bottom: 1px solid #e5e7eb;
  background: #fff;
}
.brand {
  font-weight: 700;
  white-space: nowrap;
}
.nav-menu {
  flex: 1;
  border-bottom: none;
}
.user-box {
  display: flex;
  align-items: center;
  gap: 8px;
  white-space: nowrap;
}
.layout-main {
  flex: 1;
  background: #f5f7fa;
  padding: 16px;
}
</style>