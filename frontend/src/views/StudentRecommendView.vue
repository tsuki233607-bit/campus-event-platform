<template>
  <div class="page">
    <section class="welcome-strip">
      <div class="welcome-copy">
        <div class="eyebrow">FOR YOU · 个性化推荐</div>
        <h1 class="page-title">发现适合你的下一场活动</h1>
        <p class="page-subtitle">
          {{ greeting }}，{{ displayName }}同学。你的偏好只影响排序，报名资格、时间冲突与余量会在提交时由后端重新校验。
        </p>
      </div>
      <div class="welcome-side">
        <div class="mini-stat">
          <span class="mini-num">{{ stats.allCount }}</span>
          <span class="mini-label">近期可关注</span>
        </div>
        <div class="mini-divider"></div>
        <div class="mini-stat">
          <span class="mini-num accent">{{ stats.availableCount }}</span>
          <span class="mini-label">当前可报名</span>
        </div>
        <div class="mini-divider"></div>
        <div class="mini-stat">
          <span class="mini-num">{{ stats.mineCount }}</span>
          <span class="mini-label">我的有效参与</span>
        </div>
      </div>
    </section>

    <div class="toolbar">
      <div class="filter-tabs">
        <button
          v-for="tab in filters"
          :key="tab.key"
          class="filter-tab"
          :class="{ active: filter === tab.key }"
          @click="setScope(tab.key)"
        >
          {{ tab.label }}
          <span>{{ countFor(tab.key) }}</span>
        </button>
      </div>
      <router-link to="/student/preferences" class="pref-link">
        <el-icon><Setting /></el-icon>
        调整兴趣与空闲时间
      </router-link>
    </div>

    <div class="search-bar panel">
      <el-input
        v-model="query.keyword"
        class="search-keyword"
        placeholder="搜索活动名称、地点、标签或主办方"
        clearable
        maxlength="50"
        :prefix-icon="Search"
        @keyup.enter="applyFilters"
        @clear="applyFilters"
      />
      <el-select v-model="query.campusId" class="filter-select" placeholder="举办校区" clearable @change="applyFilters">
        <el-option v-for="campus in authState.reference?.campuses || []" :key="campus.id" :label="campus.name" :value="campus.id" />
      </el-select>
      <el-select v-model="query.tagId" class="filter-select" placeholder="兴趣标签" clearable @change="applyFilters">
        <el-option v-for="tag in authState.reference?.tags || []" :key="tag.id" :label="tag.name" :value="tag.id" />
      </el-select>
      <el-date-picker
        v-model="query.dateRange"
        class="filter-date"
        type="daterange"
        value-format="YYYY-MM-DD"
        range-separator="至"
        start-placeholder="活动开始日期"
        end-placeholder="结束日期"
        @change="applyFilters"
      />
      <el-select v-model="query.sort" class="filter-select" @change="applyFilters">
        <el-option label="按匹配分排序" value="score" />
        <el-option label="按报名截止排序" value="deadline" />
        <el-option label="按活动开始排序" value="start" />
      </el-select>
      <el-button type="primary" plain @click="applyFilters">
        <el-icon><Search /></el-icon>搜索
      </el-button>
      <el-button text :disabled="!hasActiveQuery && query.sort === 'score'" @click="resetFilters">重置筛选</el-button>
    </div>

    <div v-if="loading" class="loading-wrap panel">
      <el-skeleton :rows="6" animated />
    </div>

    <div v-else-if="loadError" class="panel empty-state">
      <strong>推荐暂时没有加载出来</strong>
      <p>{{ loadError }}</p>
      <el-button type="primary" plain @click="load">重新加载</el-button>
    </div>

    <div v-else-if="items.length === 0" class="panel empty-state">
      <strong>{{ stats.allCount ? '没有符合条件活动' : '最近还没有可推荐的活动' }}</strong>
      <p>{{ stats.allCount ? '换一个关键词或筛选条件看看。' : '等待主办方提交并审核通过新的校园活动，稍后再来看看。' }}</p>
      <el-button v-if="stats.allCount" plain @click="resetFilters">清空筛选</el-button>
    </div>

    <div v-else class="recommend-list">
      <article
        v-for="(item, index) in items"
        :key="item.id"
        class="rec-card panel"
        :style="{ animationDelay: `${Math.min(index, 6) * 50}ms` }"
      >
        <div class="date-block" :class="dateTone(item)">
          <span class="date-month">{{ dateParts(item.startAt).month }}</span>
          <strong class="date-day">{{ dateParts(item.startAt).day }}</strong>
          <span class="date-week">{{ dateParts(item.startAt).weekday }} · {{ dateParts(item.startAt).time }}</span>
        </div>

        <div class="rec-main">
          <div class="rec-heading">
            <div class="title-wrap">
              <h2>{{ item.title }}</h2>
              <div class="tag-row">
                <span class="soft-chip" :class="actionTone(item)">{{ actionLabel(item) }}</span>
                <span v-for="tag in item.tags" :key="tag.id" class="tag-pill"># {{ tag.name }}</span>
                <span v-if="item.myStatus === 'CONFIRMED'" class="ticket-note">已锁定名额</span>
                <span v-else-if="item.myStatus === 'WAITLISTED'" class="ticket-note">候补号 {{ item.myQueueTicket }}</span>
              </div>
            </div>
          </div>

          <p class="rec-desc">{{ item.description }}</p>

          <div class="meta-grid">
            <div class="meta-item">
              <el-icon><Clock /></el-icon>
              <div>
                <span class="meta-k">活动时间</span>
                <span class="meta-v">{{ fmtRange(item.startAt, item.endAt) }}</span>
              </div>
            </div>
            <div class="meta-item">
              <el-icon><Location /></el-icon>
              <div>
                <span class="meta-k">活动地点</span>
                <span class="meta-v">{{ item.location || '地点待确认' }}</span>
              </div>
            </div>
            <div class="meta-item">
              <el-icon><ChatDotRound /></el-icon>
              <div>
                <span class="meta-k">咨询方式</span>
                <span class="meta-v">{{ item.contact || '请联系主办方' }}</span>
              </div>
            </div>
            <div class="meta-item">
              <el-icon><Location /></el-icon>
              <div>
                <span class="meta-k">举办校区</span>
                <span class="meta-v">{{ item.campusName }} · {{ item.organizerName }}</span>
              </div>
            </div>
            <div class="meta-item">
              <el-icon><Calendar /></el-icon>
              <div>
                <span class="meta-k">报名截止</span>
                <span class="meta-v">{{ fmtDateTime(item.regEndAt) }}</span>
              </div>
            </div>
            <div class="meta-item">
              <el-icon><User /></el-icon>
              <div>
                <span class="meta-k">报名对象</span>
                <span class="meta-v">{{ gradeRangeText(item.gradeMin, item.gradeMax) }} · {{ allowedNames(item) }}</span>
              </div>
            </div>
          </div>

          <div class="capacity-row">
            <div class="capacity-text">
              <span>名额</span>
              <strong>{{ item.confirmedCount }} / {{ item.capacity }}</strong>
              <span v-if="item.full" class="full-note">已满</span>
              <span v-else-if="item.waitlistedCount" class="wait-note">另有 {{ item.waitlistedCount }} 人候补</span>
            </div>
            <div class="capacity-track">
              <span
                class="capacity-fill"
                :class="{ full: item.full }"
                :style="{ width: `${progress(item)}%` }"
              ></span>
            </div>
          </div>

          <div v-if="item.blockingReasons?.length" class="blocker-box">
            <el-icon><WarningFilled /></el-icon>
            <div>
              <span v-for="(reason, rIdx) in item.blockingReasons" :key="rIdx">{{ reason }}{{ rIdx < item.blockingReasons.length - 1 ? '；' : '' }}</span>
            </div>
          </div>
          <div v-else-if="item.actionState === 'FULL_WAITLISTABLE'" class="hint-box amber-hint">
            当前名额已满。你可以加入候补，之后若有人取消，系统会按排队顺序复核并递补。
          </div>
          <div v-else-if="item.actionState === 'CLOSED'" class="hint-box">报名窗口已经关闭，报名、取消、候补与递补均已停止；此前已确认的报名仍然有效。</div>
          <div v-else-if="item.actionState === 'NOT_OPEN'" class="hint-box">报名将于 {{ fmtDateTime(item.regStartAt) }} 开放。</div>

          <div class="action-row">
            <el-button
              v-if="item.actionState === 'AVAILABLE'"
              type="primary"
              :loading="busyId === item.id"
              :disabled="busyId !== null && busyId !== item.id"
              @click="act(item)"
            >
              立即报名
              <el-icon class="el-icon--right"><Right /></el-icon>
            </el-button>
            <el-button
              v-else-if="item.actionState === 'FULL_WAITLISTABLE'"
              class="waitlist-btn"
              :loading="busyId === item.id"
              :disabled="busyId !== null && busyId !== item.id"
              @click="act(item)"
            >
              加入候补
              <el-icon class="el-icon--right"><Right /></el-icon>
            </el-button>
            <el-button
              v-else-if="item.actionState === 'CONFIRMED'"
              plain
              :loading="busyId === item.id"
              :disabled="busyId !== null && busyId !== item.id"
              @click="act(item)"
            >取消报名</el-button>
            <el-button
              v-else-if="item.actionState === 'WAITLISTED'"
              plain
              :loading="busyId === item.id"
              :disabled="busyId !== null && busyId !== item.id"
              @click="act(item)"
            >退出候补</el-button>
            <el-button v-else disabled>{{ actionLabel(item) }}</el-button>
            <span class="action-footnote">
              {{ item.registrationOpen ? `报名开放至 ${fmtDateTime(item.regEndAt)}` : item.registrationOpen ? '' : '当前不在报名窗口内' }}
            </span>
          </div>
        </div>

        <aside class="score-panel">
          <div class="score-ring" :style="ringStyle(item.totalScore)">
            <div class="score-ring-inner">
              <strong>{{ scoreText(item.totalScore) }}</strong>
              <span>匹配分 / 100</span>
            </div>
          </div>
          <div class="score-bars">
            <div class="score-bar-row">
              <span>兴趣 <b>{{ scoreText(item.interestScore) }}</b></span>
              <div><i :style="{ width: `${pct(item.interestScore, 50)}%` }"></i></div>
            </div>
            <div class="score-bar-row">
              <span>校区 <b>{{ scoreText(item.campusScore) }}</b></span>
              <div><i :style="{ width: `${pct(item.campusScore, 20)}%` }"></i></div>
            </div>
            <div class="score-bar-row">
              <span>空闲 <b>{{ scoreText(item.timeScore) }}</b></span>
              <div><i :style="{ width: `${pct(item.timeScore, 30)}%` }"></i></div>
            </div>
          </div>
          <button class="reason-toggle" @click="toggleReason(item.id)">
            {{ expanded.has(item.id) ? '收起推荐理由' : '查看推荐理由' }}
            <span>{{ expanded.has(item.id) ? '−' : '+' }}</span>
          </button>
          <transition name="fade-up">
            <div v-if="expanded.has(item.id)" class="reason-box">
              <p v-for="(detail, dIdx) in item.scoreDetails" :key="dIdx">{{ detail }}</p>
            </div>
          </transition>
        </aside>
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
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Setting, Clock, Location, Calendar, User, Right, WarningFilled, Search, ChatDotRound } from '@element-plus/icons-vue'
import { http, errorMessage } from '../api/http'
import { authState } from '../auth'
import type { EnrollmentResult, RecommendationPage, RecommendationView } from '../types'
import {
  actionStateMeta, dateParts, fmtDateTime, fmtRange, gradeRangeText,
} from '../utils'

const items = ref<RecommendationView[]>([])
const loading = ref(true)
const loadError = ref('')
const filter = ref<'all' | 'open' | 'mine'>('all')
const busyId = ref<number | null>(null)
const expanded = reactive(new Set<number>())
const page = ref(1)
const pageSize = 6
const total = ref(0)
const stats = reactive({ allCount: 0, availableCount: 0, mineCount: 0 })
const query = reactive<{
  keyword: string
  campusId?: number
  tagId?: number
  dateRange: [string, string] | null
  sort: 'score' | 'deadline' | 'start'
}>({ keyword: '', campusId: undefined, tagId: undefined, dateRange: null, sort: 'score' })
let requestSeq = 0

const filters: { key: 'all' | 'open' | 'mine'; label: string }[] = [
  { key: 'all', label: '全部推荐' },
  { key: 'open', label: '可参与' },
  { key: 'mine', label: '已报名 / 候补' },
]

const displayName = computed(() => {
  const names: Record<string, string> = { student1: '知夏', student2: '陈屿', student3: '小满', student4: '星河', student5: '嘉木' }
  return names[authState.user?.username || ''] || authState.user?.username || '同学'
})
const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 11) return '早上好'
  if (hour < 14) return '中午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})
const hasActiveQuery = computed(() => Boolean(
  query.keyword.trim() || query.campusId || query.tagId || query.dateRange?.length,
))

function countFor(key: 'all' | 'open' | 'mine') {
  if (key === 'all') return stats.allCount
  if (key === 'open') return stats.availableCount
  return stats.mineCount
}

async function load() {
  const seq = ++requestSeq
  loading.value = true
  loadError.value = ''
  try {
    const params: Record<string, string | number> = {
      page: page.value,
      size: pageSize,
      scope: filter.value,
      sort: query.sort,
    }
    const keyword = query.keyword.trim()
    if (keyword) params.keyword = keyword
    if (query.campusId) params.campusId = query.campusId
    if (query.tagId) params.tagId = query.tagId
    if (query.dateRange?.[0]) params.dateFrom = query.dateRange[0]
    if (query.dateRange?.[1]) params.dateTo = query.dateRange[1]
    const { data } = await http.get<RecommendationPage>('/student/recommendations/page', { params })
    if (seq !== requestSeq) return
    items.value = data.items
    total.value = data.total
    page.value = data.page
    stats.allCount = data.allCount
    stats.availableCount = data.availableCount
    stats.mineCount = data.mineCount
    if (data.items.length === 0 && data.total > 0 && page.value > 1) {
      page.value = Math.max(1, Math.ceil(data.total / pageSize))
      void load()
    }
  } catch (error) {
    if (seq === requestSeq) loadError.value = errorMessage(error)
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

function applyFilters() {
  page.value = 1
  void load()
}

function resetFilters() {
  query.keyword = ''
  query.campusId = undefined
  query.tagId = undefined
  query.dateRange = null
  query.sort = 'score'
  applyFilters()
}

function setScope(key: 'all' | 'open' | 'mine') {
  if (filter.value === key) return
  filter.value = key
  page.value = 1
  void load()
}

function changePage(next: number) {
  page.value = next
  void load()
}

function actionLabel(item: RecommendationView) {
  return actionStateMeta[item.actionState]?.label || item.actionState
}

function actionTone(item: RecommendationView) {
  const tone = actionStateMeta[item.actionState]?.tone || 'grey'
  if (tone === 'grey') return 'grey'
  if (tone === 'amber') return 'amber'
  if (tone === 'red') return 'red'
  return ''
}

function dateTone(item: RecommendationView) {
  return ['CONFIRMED', 'WAITLISTED', 'CLOSED'].includes(item.actionState) ? 'muted-date' : ''
}

function allowedNames(item: RecommendationView) {
  return item.allowedCampuses.map((c) => c.name).join('、')
}

function progress(item: RecommendationView) {
  return Math.min(100, Math.round((item.confirmedCount / Math.max(1, item.capacity)) * 100))
}

function scoreText(value: number) {
  const n = Number(value)
  return Number.isInteger(n) ? String(n) : n.toFixed(1).replace(/\.0$/, '')
}

function pct(value: number, max: number) {
  return Math.min(100, Math.round((Number(value) / max) * 100))
}

function ringStyle(score: number) {
  const safe = Math.max(0, Math.min(100, Number(score)))
  const color = safe >= 75 ? '#176b57' : safe >= 50 ? '#3b8b74' : '#d99a4e'
  return { background: `conic-gradient(${color} ${safe * 3.6}deg, #e9efea 0deg)` }
}

function toggleReason(id: number) {
  if (expanded.has(id)) expanded.delete(id)
  else expanded.add(id)
}

async function act(item: RecommendationView) {
  if (busyId.value !== null) return
  let confirmation: string | null = null
  if (item.actionState === 'CONFIRMED') confirmation = `确定取消《${item.title}》的报名吗？若有人候补，系统会按队列顺序复核递补。`
  if (item.actionState === 'WAITLISTED') confirmation = `确定退出《${item.title}》的候补队列吗？退出后原排队号不再保留。`
  if (confirmation) {
    try {
      await ElMessageBox.confirm(confirmation, '请确认操作', {
        confirmButtonText: '确定', cancelButtonText: '再想想', type: 'warning',
      })
    } catch {
      return
    }
  }
  busyId.value = item.id
  try {
    let data: EnrollmentResult
    if (item.actionState === 'AVAILABLE') {
      data = (await http.post<EnrollmentResult>(`/student/activities/${item.id}/register`)).data
    } else if (item.actionState === 'FULL_WAITLISTABLE') {
      data = (await http.post<EnrollmentResult>(`/student/activities/${item.id}/waitlist`)).data
    } else if (item.actionState === 'CONFIRMED') {
      data = (await http.delete<EnrollmentResult>(`/student/activities/${item.id}/registration`)).data
    } else {
      data = (await http.delete<EnrollmentResult>(`/student/activities/${item.id}/waitlist`)).data
    }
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
</script>

<style scoped>
.welcome-strip {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 24px;
  padding: 26px 30px;
  margin-bottom: 18px;
  border-radius: 22px;
  background:
    radial-gradient(circle at 90% 20%, rgba(242, 199, 107, 0.28), transparent 26%),
    linear-gradient(120deg, #eff7f2 0%, #f9fbf6 58%, #f6efe1 100%);
  border: 1px solid #dfece4;
}

.welcome-copy .page-title {
  font-size: clamp(24px, 2.7vw, 32px);
}

.welcome-copy .page-subtitle {
  max-width: 680px;
}

.welcome-side {
  display: flex;
  align-items: center;
  gap: 15px;
  flex-shrink: 0;
  padding: 10px 4px;
}

.mini-stat {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-width: 66px;
}

.mini-num {
  font-size: 27px;
  font-weight: 800;
  line-height: 1.2;
  color: var(--ink);
  letter-spacing: -0.04em;
}

.mini-num.accent {
  color: var(--brand);
}

.mini-label {
  margin-top: 4px;
  font-size: 11px;
  color: var(--muted);
  white-space: nowrap;
}

.mini-divider {
  width: 1px;
  height: 30px;
  background: #d5e2da;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 16px;
  flex-wrap: wrap;
}

.filter-tabs {
  display: flex;
  gap: 5px;
  background: rgba(226, 234, 227, 0.7);
  padding: 4px;
  border-radius: 12px;
}

.filter-tab {
  border: none;
  background: transparent;
  padding: 7px 14px;
  border-radius: 9px;
  font-size: 12.5px;
  font-weight: 600;
  color: #648075;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  transition: all 0.16s ease;
}

.filter-tab span {
  font-size: 10.5px;
  padding: 1px 6px;
  border-radius: 6px;
  background: rgba(255, 255, 255, 0.55);
  color: #6c8478;
}

.filter-tab.active {
  background: #fff;
  color: var(--brand-dark);
  box-shadow: 0 2px 7px rgba(32, 76, 59, 0.08);
}

.filter-tab.active span {
  background: var(--brand-soft);
  color: var(--brand);
}

.pref-link {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12.5px;
  font-weight: 600;
  color: var(--brand-dark);
  padding: 8px 12px;
  border-radius: 9px;
  transition: background 0.16s ease;
}

.pref-link:hover {
  background: var(--brand-soft);
}

.loading-wrap {
  padding: 32px;
}

.recommend-list {
  display: flex;
  flex-direction: column;
  gap: 15px;
}

.rec-card {
  display: grid;
  grid-template-columns: 80px minmax(0, 1fr) 182px;
  gap: 20px;
  padding: 21px 22px 20px 20px;
  animation: cardIn 0.38s ease both;
  transition: box-shadow 0.2s ease, transform 0.2s ease;
}

.rec-card:hover {
  box-shadow: 0 12px 30px rgba(24, 61, 48, 0.075);
  transform: translateY(-1px);
}

@keyframes cardIn {
  from { opacity: 0; transform: translateY(9px); }
  to { opacity: 1; transform: translateY(0); }
}

.date-block {
  border-radius: 13px;
  background: linear-gradient(155deg, #eef7f2, #e5f1ea);
  border: 1px solid #d8e9df;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  color: var(--brand-dark);
  min-height: 90px;
  padding: 10px 4px;
  align-self: start;
}

.date-block.muted-date {
  background: #f1f4f1;
  border-color: #e3e9e3;
  color: #62756b;
}

.date-month {
  font-size: 11px;
  font-weight: 600;
  opacity: 0.8;
}

.date-day {
  font-family: Georgia, "Times New Roman", serif;
  font-size: 32px;
  line-height: 1.1;
  letter-spacing: -0.03em;
  margin: 1px 0 3px;
}

.date-week {
  font-size: 9.5px;
  opacity: 0.75;
  white-space: nowrap;
}

.rec-main {
  min-width: 0;
}

.title-wrap h2 {
  font-size: 18.5px;
  line-height: 1.35;
  letter-spacing: -0.015em;
  margin: 0 0 8px;
  font-weight: 800;
  color: var(--ink);
}

.tag-row {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
}

.tag-pill {
  font-size: 11px;
  font-weight: 500;
  color: #5d7f70;
  background: #f3f7f4;
  border: 1px solid #e4ece6;
  border-radius: 7px;
  padding: 3px 8px;
}

.ticket-note {
  font-size: 11px;
  color: var(--amber);
  font-weight: 600;
  margin-left: 2px;
}

.rec-desc {
  color: #5f746a;
  font-size: 12.5px;
  line-height: 1.75;
  margin: 12px 0 13px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.meta-grid {
  display: grid;
  grid-template-columns: 1.22fr 1fr 0.95fr 1.25fr;
  gap: 10px;
  padding: 12px 0;
  border-top: 1px dashed #e5ece6;
  border-bottom: 1px dashed #e5ece6;
}

.meta-item {
  display: flex;
  gap: 7px;
  align-items: flex-start;
  min-width: 0;
}

.meta-item .el-icon {
  color: #8ca99a;
  font-size: 13px;
  margin-top: 2px;
  flex-shrink: 0;
}

.meta-item > div {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.meta-k {
  font-size: 10px;
  color: #8a9c93;
  letter-spacing: 0.02em;
}

.meta-v {
  font-size: 11.5px;
  font-weight: 600;
  color: #3f5c50;
  line-height: 1.45;
  word-break: break-word;
}

.capacity-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 12px;
}

.capacity-text {
  display: flex;
  align-items: baseline;
  gap: 6px;
  font-size: 11px;
  color: #758a7f;
  white-space: nowrap;
}

.capacity-text strong {
  color: var(--ink-soft);
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.full-note {
  color: var(--red);
  font-weight: 600;
  margin-left: 3px;
}

.wait-note {
  color: var(--amber);
  font-weight: 500;
  margin-left: 3px;
}

.capacity-track {
  flex: 1;
  height: 5px;
  background: #edf2ed;
  border-radius: 99px;
  overflow: hidden;
  max-width: 240px;
}

.capacity-fill {
  display: block;
  height: 100%;
  background: linear-gradient(90deg, #4d9e87, #176b57);
  border-radius: inherit;
  transition: width 0.35s ease;
}

.capacity-fill.full {
  background: linear-gradient(90deg, #d5a061, #bd7a39);
}

.blocker-box {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  margin-top: 11px;
  padding: 8px 11px;
  border-radius: 9px;
  background: #fff7ef;
  border: 1px solid #f6e6d3;
  color: #98652d;
  font-size: 11.5px;
  line-height: 1.6;
}

.blocker-box .el-icon {
  margin-top: 2px;
  flex-shrink: 0;
  color: #d28c45;
}

.hint-box {
  margin-top: 11px;
  padding: 8px 11px;
  border-radius: 9px;
  background: #f6f8f5;
  color: #73877c;
  font-size: 11.5px;
  line-height: 1.55;
}

.hint-box.amber-hint {
  background: var(--amber-soft);
  color: #98652d;
}

.action-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 14px;
  flex-wrap: wrap;
}

.action-row .el-button {
  min-width: 106px;
  height: 34px;
  border-radius: 9px;
  font-size: 12.5px;
}

.action-row .waitlist-btn {
  color: #9c5e1e;
  background: #fff5e7;
  border: 1px solid #ecceab;
  box-shadow: none;
}

.action-row .waitlist-btn:hover {
  background: #ffefd9;
  border-color: #e2b983;
  color: #8b5218;
}

.action-footnote {
  color: #8b9e94;
  font-size: 11px;
}

.score-panel {
  border-left: 1px solid #edf1ec;
  padding-left: 19px;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.score-ring {
  width: 94px;
  height: 94px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  margin-top: 2px;
  margin-bottom: 12px;
}

.score-ring-inner {
  width: 78px;
  height: 78px;
  border-radius: 50%;
  background: #fff;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  box-shadow: 0 1px 4px rgba(25, 61, 47, 0.06);
}

.score-ring-inner strong {
  font-size: 25px;
  line-height: 1.05;
  color: var(--ink);
  font-weight: 800;
  letter-spacing: -0.04em;
  font-variant-numeric: tabular-nums;
}

.score-ring-inner span {
  font-size: 9px;
  color: #8da095;
  margin-top: 3px;
}

.score-bars {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.score-bar-row > span {
  display: flex;
  justify-content: space-between;
  font-size: 10.5px;
  color: #7b9084;
  margin-bottom: 3px;
}

.score-bar-row b {
  color: #456355;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.score-bar-row > div {
  height: 4px;
  background: #edf2ed;
  border-radius: 99px;
  overflow: hidden;
}

.score-bar-row i {
  display: block;
  height: 100%;
  background: #6ca792;
  border-radius: inherit;
}

.reason-toggle {
  margin-top: 13px;
  border: none;
  background: transparent;
  color: var(--brand);
  font-size: 11px;
  font-weight: 650;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 6px;
}

.reason-toggle:hover {
  color: var(--brand-dark);
}

.reason-toggle span {
  border: 1px solid #bcd3c7;
  border-radius: 50%;
  width: 14px;
  height: 14px;
  line-height: 12px;
  text-align: center;
  font-size: 11px;
}

.reason-box {
  width: 100%;
  background: #f6f9f6;
  border: 1px solid #e4ece6;
  border-radius: 9px;
  padding: 9px 10px;
  margin-top: 7px;
}

.reason-box p {
  font-size: 10.5px;
  color: #557166;
  line-height: 1.6;
  margin: 0 0 5px;
}

.reason-box p:last-child {
  margin-bottom: 0;
}

@media (max-width: 1010px) {
  .meta-grid {
    grid-template-columns: 1fr 1fr;
    row-gap: 10px;
  }
}

@media (max-width: 840px) {
  .welcome-strip {
    flex-direction: column;
    align-items: flex-start;
    padding: 22px;
  }
  .rec-card {
    grid-template-columns: 66px minmax(0, 1fr);
    padding: 17px;
    gap: 14px;
  }
  .score-panel {
    grid-column: 1 / -1;
    border-left: none;
    border-top: 1px solid #edf1ec;
    padding: 15px 0 0;
    flex-direction: row;
    flex-wrap: wrap;
    align-items: flex-start;
    gap: 12px 18px;
  }
  .score-ring {
    width: 74px;
    height: 74px;
    margin: 0;
  }
  .score-ring-inner {
    width: 60px;
    height: 60px;
  }
  .score-ring-inner strong {
    font-size: 20px;
  }
  .score-ring-inner span {
    font-size: 8px;
  }
  .score-bars {
    flex: 1;
    min-width: 150px;
  }
  .reason-toggle {
    margin-top: 0;
  }
  .reason-box {
    flex-basis: 100%;
    margin-top: 0;
  }
}

@media (max-width: 520px) {
  .meta-grid {
    grid-template-columns: 1fr;
    gap: 8px;
  }
  .rec-card {
    grid-template-columns: 1fr;
  }
  .date-block {
    flex-direction: row;
    gap: 7px;
    min-height: 0;
    padding: 6px 10px;
    width: max-content;
  }
  .date-day {
    font-size: 18px;
    margin: 0;
  }
  .welcome-side {
    width: 100%;
    justify-content: space-between;
    gap: 4px;
  }
  .capacity-row {
    align-items: flex-start;
    flex-direction: column;
    gap: 5px;
  }
  .capacity-track {
    width: 100%;
    max-width: none;
  }
}

.search-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  padding: 14px 16px;
  margin-bottom: 16px;
}

.search-keyword {
  flex: 1 1 240px;
  min-width: 200px;
}

.filter-select {
  width: 140px;
}

.filter-date {
  width: 260px;
}

.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  margin-top: 18px;
}

@media (max-width: 700px) {
  .search-keyword,
  .filter-select,
  .filter-date {
    width: 100%;
    flex-basis: 100%;
  }
}
</style>
