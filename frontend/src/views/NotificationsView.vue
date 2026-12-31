<template>
  <div class="page">
    <div class="page-heading">
      <div>
        <div class="eyebrow">INBOX · 消息中心</div>
        <h1 class="page-title">消息中心</h1>
        <p class="page-subtitle">审核结果、候补递补和活动提醒会出现在这里；未读消息会在页面右上角显示角标。</p>
      </div>
      <el-button plain :loading="loading" @click="load">
        <el-icon><Refresh /></el-icon><span>刷新消息</span>
      </el-button>
    </div>

    <div class="panel notice-panel">
      <div class="list-toolbar">
        <div class="filter-tabs">
          <button class="filter-tab" :class="{ active: tab === 'all' }" @click="setTab('all')">
            全部消息<span>{{ total }}</span>
          </button>
          <button class="filter-tab" :class="{ active: tab === 'unread' }" @click="setTab('unread')">
            未读<span>{{ notificationState.unread }}</span>
          </button>
        </div>
        <el-button size="small" plain :disabled="notificationState.unread === 0 || loading" @click="readAll">
          全部标为已读
        </el-button>
      </div>

      <div v-if="loading" class="loading-box"><el-skeleton :rows="5" animated /></div>

      <div v-else-if="items.length === 0" class="empty-state">
        <strong>{{ tab === 'unread' ? '没有未读消息' : '暂时没有消息' }}</strong>
        <p>{{ tab === 'unread' ? '所有消息都已查看，可以切换到“全部消息”。' : '活动审核、候补递补和临近提醒产生后，会保存在这里。' }}</p>
      </div>

      <div v-else class="notice-list">
        <article v-for="item in items" :key="item.id" class="notice-item" :class="{ unread: !item.read }">
          <span class="notice-dot"></span>
          <div class="notice-main">
            <div class="notice-head">
              <strong>{{ item.title }}</strong>
              <el-tag :type="typeMeta(item.type).type" effect="plain" size="small" round>
                {{ typeMeta(item.type).label }}
              </el-tag>
              <time>{{ fmtDateTime(item.createdAt) }}</time>
            </div>
            <p>{{ item.body }}</p>
            <div class="notice-actions">
              <el-button v-if="!item.read" size="small" text type="primary" :loading="busyId === item.id" :disabled="busyId !== null" @click="markRead(item)">
                标为已读
              </el-button>
              <el-button v-if="item.activityId" size="small" text :disabled="busyId !== null" @click="openActivity(item)">
                {{ activityActionLabel }}
              </el-button>
            </div>
          </div>
        </article>
      </div>

      <div v-if="total > pageSize" class="pagination-wrap">
        <el-pagination
          background
          layout="prev, pager, next, total"
          :total="total"
          :page-size="pageSize"
          :current-page="page"
          @current-change="changePage"
        />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { http, errorMessage } from '../api/http'
import { authState } from '../auth'
import { notificationState, setUnreadCount } from '../notifications'
import type { NotificationPage, NotificationView } from '../types'
import { fmtDateTime } from '../utils'

const router = useRouter()
const items = ref<NotificationView[]>([])
const loading = ref(true)
const tab = ref<'all' | 'unread'>('all')
const page = ref(1)
const pageSize = 10
const total = ref(0)
const busyId = ref<number | null>(null)

const typeLabels: Record<string, { label: string; type: 'info' | 'warning' | 'success' | 'danger' }> = {
  ACTIVITY_APPROVED: { label: '审核通过', type: 'success' },
  ACTIVITY_REJECTED: { label: '审核驳回', type: 'danger' },
  WAITLIST_PROMOTED: { label: '候补递补', type: 'success' },
  WAITLIST_SKIPPED: { label: '递补跳过', type: 'danger' },
  ACTIVITY_STARTING_SOON: { label: '活动提醒', type: 'warning' },
  REGISTRATION_CLOSING_SOON: { label: '截止提醒', type: 'warning' },
}

const activityActionLabel = computed(() => {
  if (authState.user?.role === 'STUDENT') return '查看我的参与'
  if (authState.user?.role === 'ORGANIZER') return '查看我的活动'
  return '前往审核台'
})

function typeMeta(type: string) {
  return typeLabels[type] || { label: '通知', type: 'info' as const }
}

async function load() {
  loading.value = true
  try {
    const { data } = await http.get<NotificationPage>('/notifications', {
      params: { unreadOnly: tab.value === 'unread', page: page.value, size: pageSize },
    })
    items.value = data.items
    total.value = data.total
    page.value = data.page
    setUnreadCount(data.unreadCount)
    if (data.items.length === 0 && data.total > 0 && page.value > 1) {
      page.value = Math.max(1, Math.ceil(data.total / pageSize))
      await load()
    }
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    loading.value = false
  }
}

function setTab(next: 'all' | 'unread') {
  if (tab.value === next) return
  tab.value = next
  page.value = 1
  void load()
}

function changePage(next: number) {
  page.value = next
  void load()
}

async function markRead(item: NotificationView) {
  if (busyId.value !== null || item.read) return
  busyId.value = item.id
  try {
    const { data } = await http.post<{ unreadCount: number }>(`/notifications/${item.id}/read`)
    setUnreadCount(data.unreadCount)
    item.read = true
    if (tab.value === 'unread') await load()
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    busyId.value = null
  }
}

async function readAll() {
  if (busyId.value !== null || notificationState.unread === 0) return
  busyId.value = -1
  try {
    await http.post('/notifications/read-all')
    setUnreadCount(0)
    ElMessage.success('全部消息已标为已读')
    await load()
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    busyId.value = null
  }
}

async function openActivity(item: NotificationView) {
  if (busyId.value !== null) return
  if (!item.read) {
    busyId.value = item.id
    try {
      const { data } = await http.post<{ unreadCount: number }>(`/notifications/${item.id}/read`)
      setUnreadCount(data.unreadCount)
    } catch (error) {
      ElMessage.error(errorMessage(error))
      busyId.value = null
      return
    }
    busyId.value = null
  }
  const role = authState.user?.role
  if (role === 'STUDENT') await router.push('/student/participations')
  else if (role === 'ORGANIZER') await router.push('/organizer/activities')
  else await router.push('/admin/review')
}

onMounted(load)
</script>

<style scoped>
.notice-panel {
  padding: 18px 20px 22px;
}

.list-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.filter-tabs {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

.filter-tab {
  border: none;
  background: transparent;
  color: #6e8377;
  font-size: 12.5px;
  font-weight: 600;
  padding: 8px 13px;
  border-radius: 9px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.filter-tab span {
  font-size: 10.5px;
  padding: 1px 6px;
  border-radius: 6px;
  background: #e9efea;
  color: #758d7f;
}

.filter-tab.active {
  background: #fff;
  color: var(--brand-dark);
  box-shadow: var(--shadow-sm);
}

.loading-box {
  padding: 12px 4px;
}

.notice-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.notice-item {
  display: flex;
  gap: 12px;
  padding: 14px 16px;
  border-radius: 14px;
  border: 1px solid #e6eee8;
  background: #fbfdfb;
}

.notice-item.unread {
  border-color: #cfe3d8;
  background: #f4faf6;
}

.notice-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #c4d2c8;
  margin-top: 7px;
  flex-shrink: 0;
}

.notice-item.unread .notice-dot {
  background: var(--brand);
  box-shadow: 0 0 0 4px rgba(23, 107, 87, 0.1);
}

.notice-main {
  min-width: 0;
  flex: 1;
}

.notice-head {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.notice-head strong {
  font-size: 14px;
  color: var(--ink);
}

.notice-head time {
  margin-left: auto;
  font-size: 11px;
  color: var(--muted);
}

.notice-main p {
  margin: 7px 0 4px;
  font-size: 12.5px;
  line-height: 1.75;
  color: #52695c;
  white-space: pre-wrap;
  word-break: break-word;
}

.notice-actions {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

@media (max-width: 640px) {
  .notice-head time {
    margin-left: 0;
    width: 100%;
  }
}
</style>
