<template>
  <div class="page">
    <div class="page-heading">
      <div>
        <div class="eyebrow">ORGANIZER STUDIO · 活动管理</div>
        <h1 class="page-title">我的活动</h1>
        <p class="page-subtitle">{{ authState.user?.campusName }} · 创建活动草稿并提交审核，通过后学生即可在推荐页看到并报名。</p>
      </div>
      <el-button type="primary" size="large" @click="$router.push('/organizer/activities/new')">
        <el-icon><Plus /></el-icon>
        <span>发布新活动</span>
      </el-button>
    </div>

    <div class="organizer-summary panel">
      <div class="summary-line">
        <div class="summary-title">活动流转</div>
        <div class="flow-steps">
          <div class="flow-step"><span class="flow-dot draft"></span><b>{{ counts.DRAFT }}</b><small>草稿待提交</small></div>
          <el-icon class="flow-arrow"><ArrowRight /></el-icon>
          <div class="flow-step"><span class="flow-dot pending"></span><b>{{ counts.PENDING }}</b><small>等待审核</small></div>
          <el-icon class="flow-arrow"><ArrowRight /></el-icon>
          <div class="flow-step"><span class="flow-dot approved"></span><b>{{ counts.APPROVED }}</b><small>已通过 · 学生可见</small></div>
          <div class="flow-divider"></div>
          <div class="flow-step"><span class="flow-dot rejected"></span><b>{{ counts.REJECTED }}</b><small>已驳回 · 可修改重提</small></div>
        </div>
      </div>
      <p class="flow-note"><el-icon><InfoFilled /></el-icon>活动提交审核后不能再修改；被驳回后可查看原因、修改并重新提交；通过后所有核心字段锁定。</p>
    </div>

    <div class="status-tabs">
      <button
        v-for="tab in tabs"
        :key="tab.key"
        class="status-tab"
        :class="{ active: activeStatus === tab.key }"
        @click="setStatus(tab.key)"
      >{{ tab.label }}<span>{{ tab.key === 'ALL' ? allCount : counts[tab.key as keyof typeof counts] }}</span></button>
    </div>

    <div class="list-search panel">
      <el-input
        v-model="keyword"
        class="search-input"
        placeholder="搜索活动名称、地点或介绍"
        clearable
        maxlength="50"
        :prefix-icon="Search"
        @keyup.enter="applySearch"
        @clear="applySearch"
      />
      <el-button plain @click="applySearch">搜索</el-button>
      <span class="result-hint">共 {{ total }} 场{{ keyword.trim() ? '符合条件的活动' : '活动' }}</span>
    </div>

    <div v-if="loading" class="panel loading-panel"><el-skeleton :rows="6" animated /></div>

    <div v-else-if="activities.length === 0" class="panel empty-state">
      <strong>{{ hasFilters ? '没有符合条件的活动' : '还没有创建过活动' }}</strong>
      <p>{{ hasFilters ? '换一个关键词或状态再试试。' : '点击右上角“发布新活动”，填写活动信息并保存草稿。' }}</p>
      <el-button v-if="hasFilters" plain @click="clearFilters">清空筛选</el-button>
      <el-button v-else type="primary" @click="$router.push('/organizer/activities/new')">创建第一场活动</el-button>
    </div>

    <div v-else class="activity-grid">
      <article v-for="item in activities" :key="item.id" class="org-card panel">
        <div class="card-top">
          <div class="top-left">
            <el-tag :type="activityStatusMeta[item.status].type" effect="light" round size="small">
              {{ activityStatusMeta[item.status].label }}
            </el-tag>
            <el-tag v-if="item.status === 'APPROVED'" :type="phaseMeta[item.phase]?.type || 'info'" effect="plain" round size="small">
              {{ phaseMeta[item.phase]?.label || item.phase }}
            </el-tag>
            <span class="campus-tag"><el-icon><Location /></el-icon>{{ item.campusName }}</span>
          </div>
          <span class="card-id">#{{ String(item.id).padStart(3, '0') }}</span>
        </div>

        <h2>{{ item.title }}</h2>
        <p class="card-desc">{{ item.description }}</p>

        <div class="tag-row">
          <span v-for="tag in item.tags" :key="tag.id" class="tag-pill">{{ tag.name }}</span>
          <span v-if="item.tags.length === 0" class="no-tag">未设置兴趣标签</span>
        </div>

        <div class="info-block">
          <div class="info-row">
            <span class="info-label"><el-icon><Clock /></el-icon>活动时间</span>
            <span class="info-value">{{ fmtRange(item.startAt, item.endAt) }}</span>
          </div>
          <div class="info-row">
            <span class="info-label"><el-icon><Location /></el-icon>活动地点</span>
            <span class="info-value">{{ item.location || '未填写' }}</span>
          </div>
          <div class="info-row">
            <span class="info-label"><el-icon><ChatDotRound /></el-icon>咨询方式</span>
            <span class="info-value">{{ item.contact || '未填写' }}</span>
          </div>
          <div class="info-row">
            <span class="info-label"><el-icon><Calendar /></el-icon>报名窗口</span>
            <span class="info-value">{{ fmtDateTime(item.regStartAt) }} 至 {{ fmtDateTime(item.regEndAt) }}</span>
          </div>
          <div class="info-row">
            <span class="info-label"><el-icon><User /></el-icon>报名条件</span>
            <span class="info-value">{{ gradeRangeText(item.gradeMin, item.gradeMax) }} · {{ item.allowedCampuses.map((c) => c.name).join('、') }}</span>
          </div>
        </div>

        <div class="seat-block">
          <div class="seat-numbers">
            <div><span>名额</span><strong>{{ item.capacity }}</strong></div>
            <div><span>已报名</span><strong class="green-num">{{ item.confirmedCount }}</strong></div>
            <div><span>候补中</span><strong class="amber-num">{{ item.waitlistedCount }}</strong></div>
            <div><span>剩余</span><strong>{{ item.remaining }}</strong></div>
          </div>
          <div class="seat-track"><i :style="{ width: `${seatPercent(item)}%` }"></i></div>
        </div>

        <div v-if="item.status === 'REJECTED' && item.rejectReason" class="reject-banner">
          <el-icon><WarningFilled /></el-icon>
          <div><strong>审核驳回原因</strong><p>{{ item.rejectReason }}</p></div>
        </div>
        <div v-else-if="item.status === 'PENDING'" class="pending-banner">
          <span class="spinner-dot"></span>已提交给{{ item.campusName }}校区管理员，等待审核结果。
        </div>
        <div v-else-if="item.status === 'APPROVED'" class="approved-banner" :class="{ ended: item.phase === 'ENDED' }">
          <el-icon><CircleCheckFilled /></el-icon>
          {{ item.phase === 'ENDED' ? '活动已结束，名单与操作日志仍可查看。' : item.phase === 'ONGOING' ? '活动正在进行中。' : '已发布至推荐列表，活动时间、容量与资格条件已锁定。' }}
        </div>

        <div class="card-footer">
          <div class="footer-left">
            <span v-if="item.reviewedAt" class="review-time">处理于 {{ fmtDateTime(item.reviewedAt) }}</span>
            <span v-else class="review-time">创建于 {{ fmtDateTime(item.createdAt) }}</span>
          </div>
          <div class="card-actions">
            <el-button
              v-if="item.status === 'DRAFT' || item.status === 'REJECTED'"
              size="small"
              plain
              @click="$router.push(`/organizer/activities/${item.id}/edit`)"
            ><el-icon><EditPen /></el-icon>修改</el-button>
            <el-button
              v-if="item.status === 'DRAFT' || item.status === 'REJECTED'"
              size="small"
              type="primary"
              :loading="submittingId === item.id"
              @click="submit(item)"
            >{{ item.status === 'REJECTED' ? '重新提交' : '提交审核' }}</el-button>
            <el-button size="small" :type="item.status === 'APPROVED' ? 'primary' : 'default'" plain @click="openParticipants(item.id)">
              <el-icon><Tickets /></el-icon>名单与记录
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

    <el-drawer v-model="drawerVisible" size="min(760px, 96vw)" :title="drawerTitle" destroy-on-close>
      <div v-if="participantsLoading" class="drawer-loading"><el-skeleton :rows="8" animated /></div>
      <div v-else-if="participantsData" class="drawer-body">
        <div class="drawer-summary">
          <div class="d-stat"><span>活动名额</span><strong>{{ participantsData.activity.capacity }}</strong></div>
          <div class="d-stat green"><span>已确认报名</span><strong>{{ participantsData.activity.confirmedCount }}</strong></div>
          <div class="d-stat amber"><span>候补中</span><strong>{{ participantsData.activity.waitlistedCount }}</strong></div>
          <div class="d-stat"><span>剩余名额</span><strong>{{ participantsData.activity.remaining }}</strong></div>
        </div>
        <el-tabs v-model="drawerTab">
          <el-tab-pane label="报名与候补名单" name="list">
            <div v-if="participantsData.participants.length === 0" class="drawer-empty">
              <el-icon><Tickets /></el-icon>
              <p>还没有学生报名或加入候补。</p>
            </div>
            <el-table v-else :data="participantsData.participants" size="small">
              <el-table-column label="学生" min-width="110">
                <template #default="{ row }">
                  <div class="student-cell">
                    <span class="stu-avatar">{{ row.username.slice(0, 1).toUpperCase() }}</span>
                    <div><strong>{{ row.username }}</strong><small>{{ row.campusName }} · {{ gradeLabel(row.grade) }}</small></div>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="状态" width="112">
                <template #default="{ row }">
                  <el-tag :type="participationStatusMeta[row.status as ParticipationStatus].type" effect="light" size="small" round>
                    {{ participationStatusMeta[row.status as ParticipationStatus].label }}
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="候补号" width="74" align="center">
                <template #default="{ row }">{{ row.queueTicket || '—' }}</template>
              </el-table-column>
              <el-table-column label="更新时间 / 跳过说明" min-width="155">
                <template #default="{ row }">
                  <div class="table-date">{{ fmtDateTime(row.updatedAt) }}</div>
                  <div v-if="row.status === 'SKIPPED' && row.latestReasonDetail" class="table-reason">{{ row.latestReasonDetail }}</div>
                </template>
              </el-table-column>
            </el-table>
          </el-tab-pane>
          <el-tab-pane :label="`操作日志（${participantsData.logs.length}）`" name="logs">
            <div v-if="participantsData.logs.length === 0" class="drawer-empty">
              <el-icon><Document /></el-icon>
              <p>暂无状态变更日志。学生报名、取消或候补后会记录在这里。</p>
            </div>
            <div v-else class="log-list">
              <div v-for="log in [...participantsData.logs].reverse()" :key="log.id" class="log-item">
                <div class="log-dot" :class="logTone(log.action)"></div>
                <div class="log-main">
                  <div class="log-head">
                    <strong>{{ logActionLabel(log.action) }}</strong>
                    <span v-if="log.reasonCode" class="soft-chip red">{{ log.reasonCode }}</span>
                    <span class="log-time">{{ fmtDateTime(log.createdAt) }}</span>
                  </div>
                  <p>{{ log.detail || '状态已更新' }}</p>
                  <small>{{ statusLabel(log.fromStatus) }} → {{ statusLabel(log.toStatus) }}</small>
                </div>
              </div>
            </div>
          </el-tab-pane>
        </el-tabs>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Plus, ArrowRight, InfoFilled, Location, Clock, Calendar, User, WarningFilled, CircleCheckFilled,
  EditPen, Tickets, Document, Search, ChatDotRound,
} from '@element-plus/icons-vue'
import { http, errorMessage } from '../api/http'
import { authState } from '../auth'
import type { ActivityPage, ActivityStatus, ActivityView, OperationLog, ParticipantsView, ParticipationStatus } from '../types'
import {
  activityStatusMeta, phaseMeta, participationStatusMeta, fmtDateTime, fmtRange, gradeRangeText, gradeLabel,
} from '../utils'

const activities = ref<ActivityView[]>([])
const loading = ref(true)
const activeStatus = ref<'ALL' | ActivityStatus>('ALL')
const submittingId = ref<number | null>(null)
const keyword = ref('')
const page = ref(1)
const pageSize = 6
const total = ref(0)
let requestSeq = 0
let keywordTimer: number | undefined

const tabs: { key: 'ALL' | ActivityStatus; label: string }[] = [
  { key: 'ALL', label: '全部' },
  { key: 'DRAFT', label: '草稿' },
  { key: 'PENDING', label: '待审核' },
  { key: 'APPROVED', label: '已通过' },
  { key: 'REJECTED', label: '已驳回' },
]

const counts = reactive<Record<ActivityStatus, number>>({ DRAFT: 0, PENDING: 0, APPROVED: 0, REJECTED: 0 })
const allCount = computed(() => counts.DRAFT + counts.PENDING + counts.APPROVED + counts.REJECTED)
const hasFilters = computed(() => Boolean(keyword.value.trim() || activeStatus.value !== 'ALL'))

async function load() {
  const seq = ++requestSeq
  loading.value = true
  try {
    const params: Record<string, string | number> = { page: page.value, size: pageSize }
    if (keyword.value.trim()) params.keyword = keyword.value.trim()
    if (activeStatus.value !== 'ALL') params.status = activeStatus.value
    const { data } = await http.get<ActivityPage>('/organizer/activities/page', { params })
    if (seq !== requestSeq) return
    activities.value = data.items
    total.value = data.total
    page.value = data.page
    for (const status of ['DRAFT', 'PENDING', 'APPROVED', 'REJECTED'] as ActivityStatus[]) {
      counts[status] = data.statusCounts[status] || 0
    }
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

function setStatus(key: 'ALL' | ActivityStatus) {
  if (activeStatus.value === key) return
  activeStatus.value = key
  page.value = 1
  void load()
}

function applySearch() {
  window.clearTimeout(keywordTimer)
  page.value = 1
  void load()
}

function clearFilters() {
  keyword.value = ''
  activeStatus.value = 'ALL'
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

function seatPercent(item: ActivityView) {
  return Math.min(100, Math.round((item.confirmedCount / Math.max(1, item.capacity)) * 100))
}

async function submit(item: ActivityView) {
  try {
    await ElMessageBox.confirm(
      `提交审核后，《${item.title}》的核心内容将暂时锁定，等待${item.campusName}校区管理员处理。确定提交吗？`,
      '提交审核', { confirmButtonText: '提交审核', cancelButtonText: '再检查一下', type: 'info' },
    )
  } catch {
    return
  }
  submittingId.value = item.id
  try {
    await http.post(`/organizer/activities/${item.id}/submit`)
    ElMessage.success('已提交审核，等待校区管理员处理')
    await load()
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    submittingId.value = null
  }
}

const drawerVisible = ref(false)
const participantsLoading = ref(false)
const participantsData = ref<ParticipantsView | null>(null)
const drawerTab = ref('list')
const drawerTitle = computed(() => participantsData.value ? `名单与记录 · ${participantsData.value.activity.title}` : '名单与记录')

async function openParticipants(id: number) {
  drawerVisible.value = true
  drawerTab.value = 'list'
  participantsLoading.value = true
  participantsData.value = null
  try {
    const { data } = await http.get<ParticipantsView>(`/organizer/activities/${id}/participants`)
    participantsData.value = data
  } catch (error) {
    ElMessage.error(errorMessage(error))
    drawerVisible.value = false
  } finally {
    participantsLoading.value = false
  }
}

function logActionLabel(action: string) {
  const labels: Record<string, string> = {
    REGISTER: '学生报名成功', WAITLIST_JOIN: '加入候补队列', CANCEL: '取消已确认报名',
    WAITLIST_WITHDRAW: '主动退出候补', PROMOTE: '候补递补成功', PROMOTE_SKIP: '递补复核跳过',
  }
  return labels[action] || action
}

function logTone(action: string) {
  if (action === 'PROMOTE' || action === 'REGISTER') return 'green'
  if (action === 'PROMOTE_SKIP' || action === 'CANCEL') return 'red'
  if (action === 'WAITLIST_JOIN') return 'amber'
  return 'grey'
}

function statusLabel(status?: string) {
  if (!status) return '无记录'
  return participationStatusMeta[status as ParticipationStatus]?.label || status
}

onMounted(load)
onBeforeUnmount(() => window.clearTimeout(keywordTimer))
</script>

<style scoped>
.organizer-summary {
  padding: 20px 24px 16px;
  margin-bottom: 18px;
  background: linear-gradient(120deg, #fff, #f8fbf7);
}

.summary-line {
  display: flex;
  align-items: center;
  gap: 28px;
  flex-wrap: wrap;
}

.summary-title {
  font-size: 12px;
  color: var(--muted);
  font-weight: 650;
  letter-spacing: 0.03em;
  flex-shrink: 0;
}

.flow-steps {
  display: flex;
  align-items: center;
  gap: 13px;
  flex-wrap: wrap;
}

.flow-step {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  color: #4c665a;
}

.flow-step b {
  font-size: 18px;
  font-weight: 800;
  color: var(--ink);
  margin: 0 2px;
  font-variant-numeric: tabular-nums;
}

.flow-step small {
  font-size: 11px;
  color: #7f9387;
}

.flow-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  display: inline-block;
  margin-right: 3px;
}

.flow-dot.draft { background: #9eada4; }
.flow-dot.pending { background: #d29a4e; }
.flow-dot.approved { background: #2a8a70; }
.flow-dot.rejected { background: #c26b5e; }

.flow-arrow {
  color: #b6c5bb;
  font-size: 12px;
}

.flow-divider {
  width: 1px;
  height: 22px;
  background: #dfe9e1;
  margin: 0 8px;
}

.flow-note {
  margin: 13px 0 0;
  padding-top: 11px;
  border-top: 1px dashed #e3ebe4;
  font-size: 11px;
  color: #87998e;
  display: flex;
  align-items: center;
  gap: 5px;
  line-height: 1.6;
}

.status-tabs {
  display: flex;
  gap: 4px;
  margin-bottom: 15px;
  overflow-x: auto;
}

.status-tab {
  border: none;
  background: transparent;
  font-size: 12.5px;
  font-weight: 600;
  color: #6e8377;
  padding: 8px 13px;
  border-radius: 9px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  white-space: nowrap;
  transition: all 0.16s ease;
}

.status-tab span {
  font-size: 10.5px;
  padding: 1px 6px;
  border-radius: 6px;
  background: #e9efea;
  color: #758d7f;
}

.status-tab.active {
  background: #fff;
  color: var(--brand-dark);
  box-shadow: var(--shadow-sm);
}

.status-tab.active span {
  background: var(--brand-soft);
  color: var(--brand);
}

.loading-panel {
  padding: 28px;
}

.activity-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.org-card {
  padding: 20px 21px 16px;
  display: flex;
  flex-direction: column;
  transition: box-shadow 0.2s ease, transform 0.2s ease;
}

.org-card:hover {
  box-shadow: 0 11px 28px rgba(24, 61, 48, 0.075);
  transform: translateY(-1px);
}

.card-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 11px;
}

.top-left {
  display: flex;
  align-items: center;
  gap: 8px;
}

.campus-tag {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  font-size: 11px;
  color: #7b9084;
}

.card-id {
  font-family: Georgia, serif;
  color: #b5c3b8;
  font-size: 12px;
  letter-spacing: 0.04em;
}

.org-card h2 {
  font-size: 18px;
  line-height: 1.4;
  font-weight: 800;
  letter-spacing: -0.015em;
  margin: 0 0 8px;
  color: var(--ink);
}

.card-desc {
  font-size: 12.5px;
  line-height: 1.75;
  color: #657c70;
  margin: 0 0 11px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 44px;
}

.tag-row {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  margin-bottom: 13px;
}

.tag-pill {
  font-size: 10.5px;
  color: #5f8172;
  background: #f1f6f2;
  border: 1px solid #e2ece5;
  padding: 2px 8px;
  border-radius: 6px;
}

.no-tag {
  font-size: 10.5px;
  color: #9aa9a0;
}

.info-block {
  display: flex;
  flex-direction: column;
  gap: 8px;
  background: #f8faf7;
  border: 1px solid #edf2ec;
  border-radius: 11px;
  padding: 11px 12px;
  margin-bottom: 12px;
}

.info-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  font-size: 11.5px;
  line-height: 1.5;
}

.info-label {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: #84978d;
  min-width: 74px;
  flex-shrink: 0;
}

.info-label .el-icon {
  font-size: 12px;
  color: #9eb0a4;
}

.info-value {
  color: #456052;
  font-weight: 550;
  min-width: 0;
}

.seat-block {
  margin-bottom: 12px;
}

.seat-numbers {
  display: flex;
  gap: 22px;
  margin-bottom: 7px;
}

.seat-numbers > div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.seat-numbers span {
  font-size: 10px;
  color: #8e9f95;
}

.seat-numbers strong {
  font-size: 16px;
  color: var(--ink-soft);
  font-weight: 800;
  line-height: 1.2;
  font-variant-numeric: tabular-nums;
}

.seat-numbers strong.green-num { color: var(--brand); }
.seat-numbers strong.amber-num { color: var(--amber); }

.seat-track {
  height: 4px;
  background: #edf2ed;
  border-radius: 99px;
  overflow: hidden;
  max-width: 240px;
}

.seat-track i {
  display: block;
  height: 100%;
  background: linear-gradient(90deg, #58a48d, #176b57);
  border-radius: inherit;
}

.reject-banner,
.pending-banner,
.approved-banner {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  border-radius: 9px;
  padding: 9px 11px;
  font-size: 11.5px;
  line-height: 1.55;
  margin-bottom: 12px;
}

.reject-banner {
  background: #fff4f2;
  border: 1px solid #f5dfd9;
  color: #a45c50;
}

.reject-banner strong {
  display: block;
  font-size: 11px;
  margin-bottom: 2px;
  font-weight: 700;
}

.reject-banner p {
  margin: 0;
  color: #8f6258;
}

.pending-banner {
  background: #fff8ed;
  border: 1px solid #f5e8d2;
  color: #987142;
  align-items: center;
}

.approved-banner {
  background: #f1f8f3;
  border: 1px solid #deede4;
  color: #4c7866;
}

.approved-banner .el-icon {
  flex-shrink: 0;
  margin-top: 1px;
}

.spinner-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #d49a4c;
  box-shadow: 0 0 0 3px rgba(212, 154, 76, 0.14);
  margin: 0 3px 0 2px;
  flex-shrink: 0;
}

.card-footer {
  margin-top: auto;
  padding-top: 13px;
  border-top: 1px solid #eef2ed;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 9px;
  flex-wrap: wrap;
}

.review-time {
  font-size: 10.5px;
  color: #9aab9f;
  white-space: nowrap;
}

.card-actions {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

.card-actions .el-button {
  margin-left: 0;
  font-size: 11.5px;
}

.card-actions .el-button span {
  gap: 3px;
}

.drawer-loading {
  padding: 10px;
}

.drawer-body {
  padding-bottom: 24px;
}

.drawer-summary {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 10px;
  margin-bottom: 15px;
}

.d-stat {
  background: #f6f9f6;
  border: 1px solid #e8efe9;
  border-radius: 12px;
  padding: 12px 14px;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.d-stat span {
  font-size: 11px;
  color: var(--muted);
}

.d-stat strong {
  font-size: 23px;
  color: var(--ink);
  font-weight: 800;
  line-height: 1.2;
}

.d-stat.green strong { color: var(--brand); }
.d-stat.amber strong { color: var(--amber); }

.student-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.stu-avatar {
  width: 30px;
  height: 30px;
  border-radius: 9px;
  background: var(--brand-soft);
  color: var(--brand-dark);
  display: grid;
  place-items: center;
  font-weight: 700;
  font-size: 12px;
  flex-shrink: 0;
}

.student-cell > div {
  display: flex;
  flex-direction: column;
  line-height: 1.4;
}

.student-cell strong {
  font-size: 12.5px;
  color: var(--ink);
}

.student-cell small {
  font-size: 10.5px;
  color: var(--muted);
}

.table-date {
  font-size: 11px;
  color: #798c81;
  line-height: 1.4;
}

.table-reason {
  font-size: 10.5px;
  color: #a76154;
  margin-top: 4px;
  line-height: 1.5;
}

.drawer-empty {
  text-align: center;
  padding: 42px 10px;
  color: #8b9f92;
}

.drawer-empty .el-icon {
  font-size: 30px;
  color: #aec3b5;
  margin-bottom: 9px;
}

.drawer-empty p {
  font-size: 12.5px;
  margin: 0;
}

.log-list {
  padding: 4px 2px 8px;
}

.log-item {
  display: flex;
  gap: 11px;
  padding: 11px 0;
  border-bottom: 1px dashed #e6ede6;
}

.log-item:last-child {
  border-bottom: none;
}

.log-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  margin-top: 5px;
  flex-shrink: 0;
  background: #a2b4a8;
}

.log-dot.green { background: #2e8d72; }
.log-dot.red { background: #c46d60; }
.log-dot.amber { background: #d29b4e; }

.log-main {
  flex: 1;
  min-width: 0;
}

.log-head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
}

.log-head strong {
  font-size: 12.5px;
  color: var(--ink-soft);
  font-weight: 700;
}

.log-time {
  margin-left: auto;
  font-size: 10.5px;
  color: #95a79b;
}

.log-main p {
  margin: 5px 0 3px;
  font-size: 12px;
  color: #6e8578;
  line-height: 1.6;
  word-break: break-word;
}

.log-main small {
  font-size: 10.5px;
  color: #99aba0;
}

@media (max-width: 900px) {
  .activity-grid {
    grid-template-columns: 1fr;
  }
  .drawer-summary {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 600px) {
  .organizer-summary {
    padding: 16px;
  }
  .flow-divider {
    display: none;
  }
  .org-card {
    padding: 17px 16px 14px;
  }
  .card-footer {
    align-items: flex-start;
    flex-direction: column;
  }
  .flow-step b {
    font-size: 16px;
  }
}

.list-search {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  padding: 12px 14px;
  margin-bottom: 14px;
}

.list-search .search-input {
  flex: 1 1 260px;
  max-width: 420px;
}

.result-hint {
  margin-left: auto;
  font-size: 11.5px;
  color: var(--muted);
}

.approved-banner.ended {
  background: #f2f5f3;
  border-color: #e0e8e2;
  color: #6e8377;
}

.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  margin-top: 18px;
}
</style>
