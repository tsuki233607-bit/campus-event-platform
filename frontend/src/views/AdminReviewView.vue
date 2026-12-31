<template>
  <div class="page">
    <div class="page-heading">
      <div>
        <div class="eyebrow">REVIEW DESK · 校区审核台</div>
        <h1 class="page-title">活动审核</h1>
        <p class="page-subtitle">你正在以 <strong>{{ authState.user?.campusName }}校区管理员</strong> 身份工作，只可查看和审核本校区主办方提交的活动。</p>
      </div>
      <div v-if="counts.PENDING > 0" class="pending-alert panel">
        <span class="pulse-dot"></span>
        <div><strong>{{ counts.PENDING }} 个活动等待处理</strong><span>审核通过后，学生即可看到并报名。</span></div>
      </div>
      <div v-else class="pending-alert calm panel">
        <el-icon><CircleCheckFilled /></el-icon>
        <div><strong>待审核列表已清空</strong><span>新的提交会出现在这里。</span></div>
      </div>
    </div>

    <div class="review-tabs">
      <button
        v-for="tab in tabs"
        :key="tab.key"
        class="review-tab"
        :class="{ active: active === tab.key }"
        @click="setStatus(tab.key)"
      >
        <span class="tab-dot" :class="tab.key.toLowerCase()"></span>
        {{ tab.label }}
        <span class="tab-count">{{ tab.key === 'ALL' ? allCount : counts[tab.key] }}</span>
      </button>
      <button class="refresh-btn" :disabled="loading" @click="load">
        <el-icon :class="{ spinning: loading }"><Refresh /></el-icon>刷新
      </button>
    </div>

    <div class="review-search panel">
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

    <div v-if="loading" class="panel loading-panel"><el-skeleton :rows="7" animated /></div>

    <div v-else-if="activities.length === 0" class="panel empty-state">
      <strong>{{ hasFilters ? '没有符合条件的活动' : (active === 'PENDING' ? '当前没有待审核的活动' : '这个分类下没有活动') }}</strong>
      <p>{{ hasFilters ? '换一个关键词或状态再试试。' : (active === 'PENDING' ? '主办方提交活动后，这里会出现审核卡片。可以切换到其它分类查看历史记录。' : '切换上方分类查看其它审核状态的活动。') }}</p>
      <el-button v-if="hasFilters" plain @click="clearFilters">清空筛选</el-button>
    </div>

    <div v-else class="review-list">
      <article v-for="item in activities" :key="item.id" class="review-card panel">
        <div class="card-accent" :class="item.status.toLowerCase()"></div>
        <div class="review-head">
          <div class="head-main">
            <div class="status-row">
              <el-tag :type="activityStatusMeta[item.status].type" effect="light" round size="small">
                {{ activityStatusMeta[item.status].label }}
              </el-tag>
              <el-tag v-if="item.status === 'APPROVED'" :type="phaseMeta[item.phase]?.type || 'info'" effect="plain" round size="small">
                {{ phaseMeta[item.phase]?.label || item.phase }}
              </el-tag>
              <span class="submitted-by">由 <strong>{{ item.organizerName }}</strong> 提交 · {{ item.campusName }}</span>
            </div>
            <h2>{{ item.title }}</h2>
          </div>
          <div class="head-right">
            <span class="activity-code">ACT-{{ String(item.id).padStart(4, '0') }}</span>
            <button class="desc-toggle" type="button" @click="toggle(item.id)">
              {{ expanded.has(item.id) ? '收起活动介绍' : '展开活动介绍' }}
            </button>
          </div>
        </div>

        <div class="tag-row">
          <span v-for="tag in item.tags" :key="tag.id" class="tag-pill"># {{ tag.name }}</span>
          <span v-if="item.tags.length === 0" class="tag-pill empty-tag">未设置兴趣标签</span>
        </div>

        <p class="desc" :class="{ expanded: expanded.has(item.id) }">{{ item.description }}</p>

        <div class="facts-grid">
          <div class="fact">
            <span class="fact-icon green"><el-icon><Clock /></el-icon></span>
            <div><span>活动时间</span><strong>{{ fmtRange(item.startAt, item.endAt) }}</strong></div>
          </div>
          <div class="fact">
            <span class="fact-icon amber"><el-icon><Calendar /></el-icon></span>
            <div><span>报名窗口</span><strong>{{ fmtDateTime(item.regStartAt) }} 至 {{ fmtDateTime(item.regEndAt) }}</strong></div>
          </div>
          <div class="fact">
            <span class="fact-icon blue"><el-icon><User /></el-icon></span>
            <div><span>报名资格</span><strong>{{ gradeRangeText(item.gradeMin, item.gradeMax) }} · {{ allowedNames(item) }}</strong></div>
          </div>
          <div class="fact">
            <span class="fact-icon green"><el-icon><Location /></el-icon></span>
            <div><span>活动地点</span><strong>{{ item.location || '未填写' }}</strong></div>
          </div>
          <div class="fact">
            <span class="fact-icon amber"><el-icon><ChatDotRound /></el-icon></span>
            <div><span>咨询方式</span><strong>{{ item.contact || '未填写' }}</strong></div>
          </div>
          <div class="fact">
            <span class="fact-icon rose"><el-icon><Tickets /></el-icon></span>
            <div><span>名额设置</span><strong>{{ item.capacity }} 人 <small>已报 {{ item.confirmedCount }} · 候补 {{ item.waitlistedCount }}</small></strong></div>
          </div>
        </div>

        <div v-if="item.status === 'REJECTED' && item.rejectReason" class="reject-reason">
          <el-icon><WarningFilled /></el-icon>
          <div>
            <strong>驳回原因</strong>
            <p>{{ item.rejectReason }}</p>
          </div>
        </div>
        <div v-else-if="item.status === 'APPROVED'" class="approved-note">
          <el-icon><CircleCheckFilled /></el-icon>
          {{ item.phase === 'ENDED' ? '活动已结束，核心字段保持锁定。' : item.phase === 'ONGOING' ? '活动正在进行中，核心字段保持锁定。' : '已通过并进入学生的推荐候选集，核心字段已锁定。' }}
        </div>

        <div class="review-foot">
          <div class="history">
            <div class="history-title">审核轨迹</div>
            <div class="history-items">
              <div v-for="review in item.reviews" :key="review.id" class="history-item">
                <span class="history-dot" :class="review.action.toLowerCase()"></span>
                <span class="history-text">
                  <b>{{ reviewAction(review.action) }}</b>
                  <em>{{ review.actorName }}</em>
                  <small>{{ fmtDateTime(review.createdAt) }}</small>
                </span>
              </div>
              <span v-if="item.reviews.length === 0" class="history-empty">暂无轨迹</span>
            </div>
          </div>

          <div v-if="item.status === 'PENDING'" class="review-actions">
            <el-button plain class="reject-btn" :disabled="actingId === item.id" @click="openReject(item)">
              <el-icon><CloseBold /></el-icon>驳回并说明原因
            </el-button>
            <el-button type="primary" :loading="actingId === item.id && approvingId === item.id" :disabled="actingId !== null" @click="approve(item)">
              <el-icon v-if="!(actingId === item.id && approvingId === item.id)"><CircleCheck /></el-icon>
              通过并发布
            </el-button>
          </div>
          <div v-else class="review-result">
            <span>提交于 {{ fmtDateTime(item.createdAt) }}</span>
            <span v-if="item.reviewedAt">审核于 {{ fmtDateTime(item.reviewedAt) }}</span>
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

    <el-dialog v-model="rejectVisible" title="驳回活动申请" width="min(520px, 94vw)" :close-on-click-modal="!rejecting">
      <div v-if="rejectTarget" class="reject-dialog-body">
        <div class="reject-target">
          <span class="soft-chip red">已驳回后主办方可修改重提</span>
          <h3>{{ rejectTarget.title }}</h3>
          <p>主办方：{{ rejectTarget.organizerName }} · {{ rejectTarget.campusName }}</p>
        </div>
        <label class="reject-label">驳回原因 <em>*</em></label>
        <el-input
          v-model="rejectReason"
          type="textarea"
          :rows="4"
          maxlength="500"
          show-word-limit
          resize="none"
          placeholder="请具体说明需要补充或修改的内容，便于主办方修改后重新提交。"
        />
        <div class="quick-reasons">
          <span>常用表述：</span>
          <button v-for="text in quickReasons" :key="text" type="button" @click="rejectReason = text">{{ text }}</button>
        </div>
        <p class="reject-hint">驳回原因会保留在审核轨迹中，并展示给主办方。</p>
      </div>
      <template #footer>
        <el-button :disabled="rejecting" @click="rejectVisible = false">取消</el-button>
        <el-button type="danger" :loading="rejecting" :disabled="!rejectReason.trim()" @click="confirmReject">确认驳回</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Refresh, CircleCheckFilled, Clock, Calendar, User, Tickets, WarningFilled, CloseBold, CircleCheck,
  Search, Location, ChatDotRound,
} from '@element-plus/icons-vue'
import { http, errorMessage } from '../api/http'
import { authState } from '../auth'
import type { ActivityPage, ActivityStatus, ActivityView } from '../types'
import { activityStatusMeta, phaseMeta, fmtDateTime, fmtRange, gradeRangeText } from '../utils'

const activities = ref<ActivityView[]>([])
const loading = ref(true)
const active = ref<'ALL' | ActivityStatus>('PENDING')
const expanded = reactive(new Set<number>())
const counts = reactive<Record<ActivityStatus, number>>({ DRAFT: 0, PENDING: 0, APPROVED: 0, REJECTED: 0 })
const actingId = ref<number | null>(null)
const approvingId = ref<number | null>(null)
const rejectVisible = ref(false)
const rejectTarget = ref<ActivityView | null>(null)
const rejectReason = ref('')
const rejecting = ref(false)
const keyword = ref('')
const page = ref(1)
const pageSize = 6
const total = ref(0)
let requestSeq = 0
let keywordTimer: number | undefined

const tabs: { key: 'ALL' | ActivityStatus; label: string }[] = [
  { key: 'PENDING', label: '待我审核' },
  { key: 'APPROVED', label: '已通过' },
  { key: 'REJECTED', label: '已驳回' },
  { key: 'ALL', label: '全部' },
]
const quickReasons = [
  '活动信息不完整，请补充活动流程与参与说明后重新提交。',
  '时间或地点安排存在冲突，请调整后重新提交。',
  '请补充安全预案或交通安排说明后重新提交。',
]

const allCount = computed(() => counts.DRAFT + counts.PENDING + counts.APPROVED + counts.REJECTED)
const hasFilters = computed(() => Boolean(keyword.value.trim() || active.value !== 'PENDING'))

function allowedNames(item: ActivityView) {
  return item.allowedCampuses.map((c) => c.name).join('、')
}

function reviewAction(action: string) {
  return { SUBMIT: '提交审核', APPROVE: '审核通过', REJECT: '审核驳回' }[action] || action
}

function toggle(id: number) {
  if (expanded.has(id)) expanded.delete(id)
  else expanded.add(id)
}

async function load() {
  const seq = ++requestSeq
  loading.value = true
  try {
    const params: Record<string, string | number> = { page: page.value, size: pageSize }
    if (keyword.value.trim()) params.keyword = keyword.value.trim()
    if (active.value !== 'ALL') params.status = active.value
    const { data } = await http.get<ActivityPage>('/admin/activities/page', { params })
    if (seq !== requestSeq) return
    activities.value = data.items
    total.value = data.total
    page.value = data.page
    for (const key of ['DRAFT', 'PENDING', 'APPROVED', 'REJECTED'] as ActivityStatus[]) {
      counts[key] = data.statusCounts[key] || 0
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
  if (active.value === key) return
  active.value = key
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
  active.value = 'PENDING'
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

async function approve(item: ActivityView) {
  try {
    await ElMessageBox.confirm(
      `通过后，《${item.title}》会立刻出现在符合条件学生的推荐候选集中，且时间、名额与报名条件将锁定，不能再修改。确定通过吗？`,
      '通过并发布活动', { confirmButtonText: '确认通过', cancelButtonText: '再检查一下', type: 'info' },
    )
  } catch {
    return
  }
  actingId.value = item.id
  approvingId.value = item.id
  try {
    await http.post(`/admin/activities/${item.id}/approve`)
    ElMessage.success(`《${item.title}》已通过审核并发布`)
    await load()
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    actingId.value = null
    approvingId.value = null
  }
}

function openReject(item: ActivityView) {
  rejectTarget.value = item
  rejectReason.value = ''
  rejectVisible.value = true
}

async function confirmReject() {
  if (!rejectTarget.value || !rejectReason.value.trim()) return
  rejecting.value = true
  actingId.value = rejectTarget.value.id
  try {
    await http.post(`/admin/activities/${rejectTarget.value.id}/reject`, { reason: rejectReason.value.trim() })
    ElMessage.success('已驳回并记录原因')
    rejectVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    rejecting.value = false
    actingId.value = null
  }
}

onMounted(load)
onBeforeUnmount(() => window.clearTimeout(keywordTimer))
</script>

<style scoped>
.page-subtitle strong {
  color: var(--ink-soft);
  font-weight: 650;
}

.pending-alert {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 15px;
  border-radius: 13px;
  background: #fffaf1;
  border-color: #f2e4cd;
}

.pending-alert.calm {
  background: #f4faf6;
  border-color: #e0ede5;
  color: #3d8069;
}

.pending-alert > div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.pending-alert strong {
  font-size: 12px;
  color: #8f632d;
  font-weight: 700;
}

.pending-alert.calm strong {
  color: #356c59;
}

.pending-alert span {
  font-size: 10.5px;
  color: #9b876b;
}

.pending-alert.calm span {
  color: #789a8a;
}

.pending-alert .el-icon {
  font-size: 18px;
}

.pulse-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #d29848;
  box-shadow: 0 0 0 4px rgba(210, 152, 72, 0.15);
  margin: 0 2px 0 3px;
  flex-shrink: 0;
}

.review-tabs {
  display: flex;
  align-items: center;
  gap: 4px;
  margin-bottom: 15px;
  border-bottom: 1px solid var(--line);
}

.review-tab {
  border: none;
  background: transparent;
  font-size: 13px;
  font-weight: 650;
  color: #71867a;
  padding: 10px 14px 11px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  border-bottom: 2px solid transparent;
  margin-bottom: -1px;
  transition: all 0.16s ease;
  white-space: nowrap;
}

.review-tab:hover {
  color: var(--brand);
}

.review-tab.active {
  color: var(--brand-dark);
  border-bottom-color: var(--brand);
}

.tab-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #a5b3a9;
}

.tab-dot.pending { background: #d39b4e; }
.tab-dot.approved { background: #38947b; }
.tab-dot.rejected { background: #c16d5c; }

.tab-count {
  font-size: 10.5px;
  background: #eaf0eb;
  color: #6e8578;
  padding: 1px 6px;
  border-radius: 6px;
  font-weight: 600;
}

.review-tab.active .tab-count {
  background: var(--brand-soft);
  color: var(--brand);
}

.refresh-btn {
  margin-left: auto;
  border: none;
  background: transparent;
  color: #7d9286;
  font-size: 11.5px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 6px 8px;
  border-radius: 7px;
}

.refresh-btn:hover {
  color: var(--brand);
  background: var(--brand-mist);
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

.loading-panel {
  padding: 28px;
}

.review-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.review-card {
  position: relative;
  overflow: hidden;
  padding: 22px 24px 17px 27px;
}

.card-accent {
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 4px;
  background: #a9b9ae;
}

.card-accent.pending { background: #d39b4e; }
.card-accent.approved { background: #23836a; }
.card-accent.rejected { background: #c66a5c; }

.review-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 18px;
}

.status-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 8px;
}

.submitted-by {
  font-size: 11px;
  color: #8a9e91;
}

.submitted-by strong {
  color: #637e6f;
  font-weight: 650;
}

.head-main h2 {
  font-size: 19.5px;
  font-weight: 800;
  line-height: 1.35;
  letter-spacing: -0.015em;
  color: var(--ink);
  margin: 0;
}

.head-right {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 7px;
  flex-shrink: 0;
}

.activity-code {
  font-family: Georgia, serif;
  font-size: 11px;
  color: #9fb1a5;
  letter-spacing: 0.07em;
}

.desc-toggle {
  border: none;
  background: transparent;
  cursor: pointer;
  color: var(--brand);
  font-size: 11.5px;
  font-weight: 600;
  padding: 3px 0;
}

.tag-row {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  margin: 11px 0 9px;
}

.tag-pill {
  font-size: 10.5px;
  color: #5f8172;
  background: #f1f6f2;
  border: 1px solid #e3ece6;
  padding: 2px 8px;
  border-radius: 6px;
}

.tag-pill.empty-tag {
  color: #96a59c;
  background: transparent;
  border-style: dashed;
}

.desc {
  color: #62786d;
  font-size: 12.5px;
  line-height: 1.8;
  margin: 0 0 15px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  white-space: pre-wrap;
  transition: all 0.25s ease;
}

.desc.expanded {
  display: block;
  -webkit-line-clamp: unset;
}

.facts-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 14px;
  background: #f8faf7;
  border: 1px solid #ebf1eb;
  border-radius: 12px;
  padding: 13px 14px;
}

.fact {
  display: flex;
  gap: 9px;
  align-items: flex-start;
  min-width: 0;
}

.fact-icon {
  width: 28px;
  height: 28px;
  border-radius: 8px;
  display: grid;
  place-items: center;
  font-size: 13px;
  flex-shrink: 0;
}

.fact-icon.green { background: #e8f3ed; color: #267c65; }
.fact-icon.amber { background: #fff1dd; color: #b87a36; }
.fact-icon.blue { background: #eaf2f8; color: #4e83a3; }
.fact-icon.rose { background: #fbedeb; color: #b3685d; }

.fact > div {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.fact span {
  font-size: 10px;
  color: #8fa096;
}

.fact strong {
  font-size: 11.5px;
  font-weight: 600;
  color: #466153;
  line-height: 1.5;
}

.fact small {
  font-size: 10.5px;
  color: #8ea095;
  font-weight: 400;
  margin-left: 5px;
}

.reject-reason {
  display: flex;
  gap: 8px;
  align-items: flex-start;
  margin-top: 12px;
  padding: 10px 12px;
  border-radius: 10px;
  background: #fff5f2;
  border: 1px solid #f4e1dc;
  color: #a45f53;
  font-size: 12px;
  line-height: 1.6;
}

.reject-reason .el-icon {
  margin-top: 2px;
  flex-shrink: 0;
}

.reject-reason strong {
  display: block;
  font-size: 11px;
  font-weight: 700;
  margin-bottom: 2px;
}

.reject-reason p {
  margin: 0;
  color: #8d6158;
}

.approved-note {
  margin-top: 12px;
  display: flex;
  align-items: center;
  gap: 6px;
  color: #4d806c;
  font-size: 11.5px;
  padding: 0 1px;
}

.review-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid #eef2ed;
  flex-wrap: wrap;
}

.history {
  min-width: 0;
  flex: 1;
}

.history-title {
  font-size: 10.5px;
  color: #91a398;
  margin-bottom: 6px;
  letter-spacing: 0.02em;
}

.history-items {
  display: flex;
  flex-wrap: wrap;
  gap: 5px 18px;
  align-items: center;
}

.history-item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  white-space: nowrap;
}

.history-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #a2b4a8;
}

.history-dot.approve { background: #38947b; }
.history-dot.reject { background: #c16d5c; }
.history-dot.submit { background: #d39b4e; }

.history-text {
  font-size: 10.5px;
  color: #7f9488;
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.history-text b {
  color: #5a7667;
  font-weight: 650;
}

.history-text em {
  font-style: normal;
  color: #91a397;
}

.history-text small {
  font-size: 10px;
  color: #9fb0a5;
}

.history-empty {
  font-size: 10.5px;
  color: #a2b1a7;
}

.review-actions {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}

.review-actions .el-button {
  height: 34px;
  border-radius: 9px;
  font-size: 12px;
  margin-left: 0;
}

.reject-btn {
  color: #a45e52;
  border-color: #e6c9c2;
  background: #fffaf9;
}

.reject-btn:hover {
  color: #9b4438;
  border-color: #dca99f;
  background: #fff2ef;
}

.review-result {
  display: flex;
  gap: 12px;
  font-size: 10.5px;
  color: #97a89d;
  flex-wrap: wrap;
}

.reject-dialog-body {
  padding: 2px 0;
}

.reject-target {
  background: #f8faf8;
  border: 1px solid #e9efe9;
  border-radius: 12px;
  padding: 12px 14px;
  margin-bottom: 16px;
}

.reject-target h3 {
  font-size: 15px;
  font-weight: 800;
  color: var(--ink);
  margin: 8px 0 3px;
}

.reject-target p {
  margin: 0;
  font-size: 11.5px;
  color: #83988b;
}

.reject-label {
  display: block;
  font-size: 12px;
  font-weight: 650;
  color: #466153;
  margin-bottom: 7px;
}

.reject-label em {
  color: #c36b5e;
  font-style: normal;
}

.reject-dialog-body :deep(.el-textarea__inner) {
  border-radius: 10px;
  line-height: 1.75;
  padding: 10px 12px;
  font-size: 12.5px;
}

.quick-reasons {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 5px;
  margin-top: 11px;
}

.quick-reasons > span {
  font-size: 10.5px;
  color: #90a297;
}

.quick-reasons button {
  border: 1px solid #e1ebe4;
  background: #f7faf8;
  border-radius: 6px;
  padding: 3px 7px;
  font-size: 10.5px;
  color: #6b8676;
  cursor: pointer;
}

.quick-reasons button:hover {
  border-color: #a7c8b8;
  color: var(--brand);
}

.reject-hint {
  margin: 11px 0 0;
  font-size: 10.5px;
  color: #93a499;
}

@media (max-width: 760px) {
  .review-head {
    flex-direction: column;
    gap: 6px;
  }
  .head-right {
    flex-direction: row;
    align-items: center;
    gap: 12px;
  }
  .facts-grid {
    grid-template-columns: 1fr;
  }
  .review-foot {
    align-items: flex-start;
    flex-direction: column;
  }
  .review-actions {
    width: 100%;
  }
  .review-actions .el-button {
    flex: 1;
  }
}

@media (max-width: 520px) {
  .review-card {
    padding: 18px 15px 14px 19px;
  }
  .review-head h2 {
    font-size: 17px;
  }
  .review-actions {
    flex-direction: column;
  }
  .pending-alert {
    width: 100%;
  }
}

.review-search {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  padding: 12px 14px;
  margin-bottom: 14px;
}

.review-search .search-input {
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
  margin-top: 18px;
}
</style>
