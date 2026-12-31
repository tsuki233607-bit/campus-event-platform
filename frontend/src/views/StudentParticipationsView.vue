<template>
  <div class="page">
    <div class="page-heading">
      <div>
        <div class="eyebrow">MY ACTIVITIES · 参与记录</div>
        <h1 class="page-title">我的参与</h1>
        <p class="page-subtitle">每一次报名、取消、加入候补、退出与递补结果，都在这里留下清晰的状态。</p>
      </div>
      <router-link to="/student/recommend">
        <el-button type="primary" plain>
          <el-icon><Compass /></el-icon>
          <span>去发现活动</span>
        </el-button>
      </router-link>
    </div>

    <div class="summary-row">
      <div class="summary-card panel">
        <div class="summary-icon green"><el-icon><CircleCheckFilled /></el-icon></div>
        <div>
          <span class="summary-label">已确认报名</span>
          <strong>{{ counts.confirmed }}</strong>
        </div>
        <span class="summary-note">已被正式录取的名额</span>
      </div>
      <div class="summary-card panel">
        <div class="summary-icon amber"><el-icon><Timer /></el-icon></div>
        <div>
          <span class="summary-label">正在候补</span>
          <strong>{{ counts.waitlisted }}</strong>
        </div>
        <span class="summary-note">不占名额，也不锁定时间</span>
      </div>
      <div class="summary-card panel">
        <div class="summary-icon grey"><el-icon><Tickets /></el-icon></div>
        <div>
          <span class="summary-label">历史记录</span>
          <strong>{{ counts.history }}</strong>
        </div>
        <span class="summary-note">取消、退出与被跳过的记录</span>
      </div>
    </div>

    <div class="list-panel panel">
      <div class="list-toolbar">
        <div class="filter-tabs">
          <button
            v-for="tab in tabs"
            :key="tab.key"
            class="filter-tab"
            :class="{ active: activeTab === tab.key }"
            @click="setTab(tab.key)"
          >{{ tab.label }}<span>{{ tabCount(tab.key) }}</span></button>
        </div>
        <button class="refresh-btn" :disabled="loading" @click="load">
          <el-icon :class="{ spinning: loading }"><Refresh /></el-icon>
          刷新状态
        </button>
      </div>

      <div class="search-row">
        <el-input
          v-model="keyword"
          class="search-input"
          placeholder="搜索活动名称、地点或主办方"
          clearable
          maxlength="50"
          :prefix-icon="Search"
          @keyup.enter="applySearch"
          @clear="applySearch"
        />
        <span class="result-hint">共 {{ total }} 条{{ keyword.trim() ? '匹配记录' : '记录' }}</span>
      </div>

      <div v-if="loading" class="loading-box"><el-skeleton :rows="4" animated /></div>

      <div v-else-if="records.length === 0" class="empty-state">
        <strong>{{ counts.all ? '没有符合条件的参与记录' : '还没有参与记录' }}</strong>
        <p>{{ counts.all ? '换一个关键词或分类查看其他参与记录。' : '在推荐页挑一场感兴趣的活动报名，记录会出现在这里。' }}</p>
        <router-link v-if="!counts.all" to="/student/recommend">
          <el-button type="primary">浏览推荐活动</el-button>
        </router-link>
      </div>

      <div v-else class="record-list">
        <article v-for="row in records" :key="row.id" class="record" :class="`record-${row.status.toLowerCase()}`">
          <div class="record-date">
            <span>{{ dateMonth(row.startAt) }}</span>
            <strong>{{ dateDay(row.startAt) }}</strong>
            <small>{{ dateWeekday(row.startAt) }}</small>
          </div>
          <div class="record-main">
            <div class="record-heading">
              <h3>{{ row.title }}</h3>
              <span class="soft-chip" :class="statusTone(row.status)">
                <span class="status-dot"></span>{{ participationStatusMeta[row.status].label }}
              </span>
              <span v-if="row.phase !== 'UPCOMING'" class="soft-chip grey">{{ phaseMeta[row.phase]?.label || row.phase }}</span>
            </div>
            <div class="record-meta">
              <span><el-icon><Clock /></el-icon>{{ fmtRange(row.startAt, row.endAt) }}</span>
              <span><el-icon><Location /></el-icon>{{ row.campusName }} · {{ row.organizerName }}</span>
              <span v-if="row.location"><el-icon><Location /></el-icon>{{ row.location }}</span>
              <span v-if="row.contact"><el-icon><ChatDotRound /></el-icon>{{ row.contact }}</span>
              <span><el-icon><Ticket /></el-icon>名额 {{ row.capacity }}</span>
              <span v-if="row.queueTicket"><el-icon><Sort /></el-icon>排队号 {{ row.queueTicket }}</span>
            </div>

            <transition name="fade-up">
              <div v-if="row.status === 'SKIPPED'" class="skip-reason">
                <div class="reason-head">
                  <el-icon><WarningFilled /></el-icon>
                  <strong>递补复核未通过，已跳过</strong>
                  <span v-for="code in splitReasons(row.latestReasonCode)" :key="code" class="reason-code">{{ reasonLabel(code) }}</span>
                </div>
                <p>{{ row.latestReasonDetail || '复核时不符合当时活动的报名条件。' }}</p>
                <p class="reason-foot">被跳过后不会自动恢复原排队位置。若报名仍然开放，可在推荐页重新报名或重新加入候补。</p>
              </div>
            </transition>

            <div class="record-foot">
              <span>
                <template v-if="row.status === 'CONFIRMED'">报名窗口截止 {{ fmtDateTime(row.regEndAt) }}，截止前可取消。</template>
                <template v-else-if="row.status === 'WAITLISTED'">当前排在候补队列中，有已确认同学取消时，系统从队首开始复核。</template>
                <template v-else-if="row.status === 'CANCELLED'">报名已取消，不再占用名额，也不再与其它活动产生时间冲突。</template>
                <template v-else-if="row.status === 'WITHDRAWN'">已主动退出候补，未保留原排队顺序。</template>
                <template v-else>等待仍开放时可重新尝试报名或候补。</template>
                <span class="updated">更新于 {{ fmtDateTime(row.updatedAt) }}</span>
              </span>
              <div class="record-actions">
                <el-button
                  v-if="row.cancellable"
                  size="small"
                  plain
                  :loading="busyId === row.activityId"
                  @click="cancelRegistration(row)"
                >取消报名</el-button>
                <el-button
                  v-if="row.withdrawable"
                  size="small"
                  plain
                  :loading="busyId === row.activityId"
                  @click="leaveWaitlist(row)"
                >退出候补</el-button>
                <router-link v-if="row.status === 'SKIPPED'" to="/student/recommend">
                  <el-button size="small" type="primary" plain>返回推荐页</el-button>
                </router-link>
              </div>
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
import { onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Compass, CircleCheckFilled, Timer, Tickets, Refresh, Clock, Location, Ticket, Sort, WarningFilled,
  Search, ChatDotRound,
} from '@element-plus/icons-vue'
import dayjs from 'dayjs'
import { http, errorMessage } from '../api/http'
import type { EnrollmentResult, ParticipationPage, ParticipationView } from '../types'
import { participationStatusMeta, phaseMeta, fmtDateTime, fmtRange } from '../utils'

const records = ref<ParticipationView[]>([])
const loading = ref(true)
const busyId = ref<number | null>(null)
const activeTab = ref<'all' | 'confirmed' | 'waitlisted' | 'history'>('all')
const keyword = ref('')
const page = ref(1)
const pageSize = 5
const total = ref(0)
const counts = reactive({ all: 0, confirmed: 0, waitlisted: 0, history: 0 })
let requestSeq = 0
let keywordTimer: number | undefined

const tabs: { key: 'all' | 'confirmed' | 'waitlisted' | 'history'; label: string }[] = [
  { key: 'all', label: '全部' },
  { key: 'confirmed', label: '已报名' },
  { key: 'waitlisted', label: '候补中' },
  { key: 'history', label: '历史记录' },
]

function tabCount(key: string) {
  if (key === 'all') return counts.all
  if (key === 'confirmed') return counts.confirmed
  if (key === 'waitlisted') return counts.waitlisted
  return counts.history
}

function statusTone(status: string) {
  const map: Record<string, string> = { CONFIRMED: '', WAITLISTED: 'amber', SKIPPED: 'red', CANCELLED: 'grey', WITHDRAWN: 'grey' }
  return map[status] || ''
}

function reasonLabel(code: string) {
  const labels: Record<string, string> = {
    TIME_CONFLICT: '时间冲突',
    GRADE_MISMATCH: '年级不符',
    CAMPUS_NOT_ALLOWED: '校区不符',
    ACCOUNT_DISABLED: '账号停用',
    WINDOW_CLOSED: '报名窗口关闭',
  }
  return labels[code] || code
}

function splitReasons(code?: string) {
  return code ? code.split(',').filter(Boolean) : []
}

function dateMonth(value: string) {
  return dayjs(value).format('MM月')
}
function dateDay(value: string) {
  return dayjs(value).format('DD')
}
function dateWeekday(value: string) {
  return dayjs(value).format('ddd')
}

async function load() {
  const seq = ++requestSeq
  loading.value = true
  try {
    const params: Record<string, string | number> = { page: page.value, size: pageSize, tab: activeTab.value }
    if (keyword.value.trim()) params.keyword = keyword.value.trim()
    const { data } = await http.get<ParticipationPage>('/student/participations/page', { params })
    if (seq !== requestSeq) return
    records.value = data.items
    total.value = data.total
    page.value = data.page
    counts.all = data.counts.all || 0
    counts.confirmed = data.counts.confirmed || 0
    counts.waitlisted = data.counts.waitlisted || 0
    counts.history = data.counts.history || 0
    if (data.items.length === 0 && data.total > 0 && page.value > 1) {
      page.value = Math.max(1, Math.ceil(data.total / pageSize))
      void load()
    }
  } catch (error) {
    if (seq === requestSeq) ElMessage.error(errorMessage(error))
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

function setTab(key: 'all' | 'confirmed' | 'waitlisted' | 'history') {
  if (activeTab.value === key) return
  activeTab.value = key
  page.value = 1
  void load()
}

function applySearch() {
  window.clearTimeout(keywordTimer)
  page.value = 1
  void load()
}

function changePage(next: number) {
  page.value = next
  void load()
}

watch(keyword, () => {
  window.clearTimeout(keywordTimer)
  keywordTimer = window.setTimeout(() => {
    page.value = 1
    void load()
  }, 350)
})

async function cancelRegistration(row: ParticipationView) {
  try {
    await ElMessageBox.confirm(
      `取消《${row.title}》的报名后，名额会立即释放；若有合格候补，系统将在同一事务内完成递补。确定继续吗？`,
      '取消报名', { confirmButtonText: '确定取消', cancelButtonText: '保留报名', type: 'warning' },
    )
  } catch {
    return
  }
  busyId.value = row.activityId
  try {
    const { data } = await http.delete<EnrollmentResult>(`/student/activities/${row.activityId}/registration`)
    if (data.code.startsWith('ALREADY_')) ElMessage.info(data.message)
    else ElMessage.success(data.message)
    await load()
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    busyId.value = null
  }
}

async function leaveWaitlist(row: ParticipationView) {
  try {
    await ElMessageBox.confirm(
      `退出《${row.title}》的候补后，原排队号不会保留。重新加入需要重新排队。确定退出吗？`,
      '退出候补', { confirmButtonText: '确定退出', cancelButtonText: '再想想', type: 'warning' },
    )
  } catch {
    return
  }
  busyId.value = row.activityId
  try {
    const { data } = await http.delete<EnrollmentResult>(`/student/activities/${row.activityId}/waitlist`)
    if (data.code.startsWith('ALREADY_')) ElMessage.info(data.message)
    else ElMessage.success(data.message)
    await load()
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    busyId.value = null
  }
}

onMounted(load)
onBeforeUnmount(() => window.clearTimeout(keywordTimer))
</script>

<style scoped>
.summary-row {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 18px;
}

.summary-card {
  padding: 18px 19px;
  display: flex;
  align-items: center;
  gap: 13px;
  flex-wrap: wrap;
}

.summary-icon {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  display: grid;
  place-items: center;
  font-size: 22px;
  flex-shrink: 0;
}

.summary-icon.green { background: var(--brand-soft); color: var(--brand); }
.summary-icon.amber { background: var(--amber-soft); color: var(--amber); }
.summary-icon.grey { background: #eef2ef; color: #657b70; }

.summary-card > div:nth-child(2) {
  display: flex;
  flex-direction: column;
  line-height: 1.1;
}

.summary-label {
  font-size: 11.5px;
  color: var(--muted);
  margin-bottom: 4px;
}

.summary-card strong {
  font-size: 25px;
  font-weight: 800;
  letter-spacing: -0.03em;
  color: var(--ink);
}

.summary-note {
  margin-left: auto;
  font-size: 11px;
  color: #8b9d93;
  text-align: right;
}

.list-panel {
  padding: 8px 22px 22px;
}

.list-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  padding: 10px 0 3px;
  flex-wrap: wrap;
}

.filter-tabs {
  display: flex;
  gap: 3px;
}

.filter-tab {
  border: none;
  background: transparent;
  padding: 8px 12px;
  border-radius: 8px;
  color: #70867a;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  border-bottom: 2px solid transparent;
  border-radius: 8px 8px 0 0;
  transition: all 0.16s ease;
}

.filter-tab span {
  font-size: 10.5px;
  background: #edf3ee;
  color: #71877b;
  border-radius: 6px;
  padding: 0 5px;
}

.filter-tab.active {
  color: var(--brand-dark);
  border-bottom-color: var(--brand);
  background: var(--brand-mist);
}

.refresh-btn {
  border: none;
  background: transparent;
  color: var(--brand);
  font-size: 12px;
  font-weight: 600;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  cursor: pointer;
  padding: 7px 9px;
  border-radius: 8px;
}

.refresh-btn:hover {
  background: var(--brand-soft);
}

.refresh-btn:disabled {
  opacity: 0.55;
}

.spinning {
  animation: spin 0.9s linear infinite;
}

@keyframes spin {
  to { transform: rotate(360deg); }
}

.loading-box {
  padding: 28px 8px;
}

.record-list {
  margin-top: 10px;
}

.record {
  display: flex;
  gap: 17px;
  padding: 19px 2px;
  border-top: 1px solid #edf1ed;
}

.record-date {
  width: 56px;
  height: 66px;
  flex-shrink: 0;
  border-radius: 12px;
  background: #f1f6f2;
  border: 1px solid #e3ece6;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: #48695a;
  line-height: 1.1;
}

.record-date span {
  font-size: 10px;
  opacity: 0.8;
}

.record-date strong {
  font-family: Georgia, serif;
  font-size: 23px;
  letter-spacing: -0.02em;
  margin: 2px 0;
}

.record-date small {
  font-size: 9.5px;
  opacity: 0.7;
}

.record-skipped .record-date {
  background: #fbf0ee;
  border-color: #f3ded9;
  color: #9a5b51;
}

.record-main {
  min-width: 0;
  flex: 1;
}

.record-heading {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 9px;
}

.record-heading h3 {
  font-size: 16px;
  font-weight: 800;
  margin: 0;
  letter-spacing: -0.01em;
  color: var(--ink);
}

.status-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: currentColor;
  margin-right: 4px;
}

.record-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 7px 16px;
  margin-top: 8px;
  color: #748a7e;
  font-size: 11.5px;
}

.record-meta span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.record-meta .el-icon {
  font-size: 12px;
  color: #99aa9f;
}

.skip-reason {
  margin-top: 12px;
  background: #fff8f5;
  border: 1px solid #f5e3dc;
  border-left: 3px solid #cf806d;
  border-radius: 9px;
  padding: 11px 13px;
}

.reason-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  color: #9b5648;
  font-size: 12px;
}

.reason-head strong {
  font-weight: 700;
  margin-right: 4px;
}

.reason-code {
  font-size: 10px;
  background: #f9e8e2;
  color: #a85848;
  padding: 2px 7px;
  border-radius: 5px;
}

.skip-reason p {
  font-size: 12px;
  color: #8c645c;
  line-height: 1.65;
  margin: 6px 0 0;
}

.skip-reason .reason-foot {
  color: #a08a82;
  font-size: 11px;
  margin-top: 4px;
}

.record-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 13px;
  color: #7f9489;
  font-size: 11.5px;
  line-height: 1.65;
  flex-wrap: wrap;
}

.updated {
  margin-left: 8px;
  color: #9cad9f;
  white-space: nowrap;
}

.record-actions {
  display: flex;
  gap: 7px;
  align-items: center;
}

@media (max-width: 860px) {
  .summary-row {
    grid-template-columns: 1fr;
  }
  .summary-note {
    margin-left: 0;
    text-align: left;
  }
}

@media (max-width: 580px) {
  .list-panel {
    padding: 8px 14px 18px;
  }
  .record {
    gap: 11px;
  }
  .record-date {
    width: 47px;
    height: 58px;
  }
  .record-foot {
    align-items: flex-start;
    flex-direction: column;
  }
  .updated {
    display: block;
    margin-left: 0;
  }
}

.search-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-bottom: 12px;
}

.search-row .search-input {
  flex: 1 1 260px;
  max-width: 420px;
}

.result-hint {
  margin-left: auto;
  font-size: 11.5px;
  color: var(--muted);
}

.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
