<template>
  <div class="page">
    <div class="page-heading">
      <div>
        <div class="eyebrow">CAMPUS INSIGHT · 数据统计</div>
        <h1 class="page-title">{{ stats?.campusName || authState.user?.campusName }} · 参与概况</h1>
        <p class="page-subtitle">只统计本校区已通过审核的活动。有效报名以当前 <code>CONFIRMED</code> 记录为准，取消与退出不计入占用名额。</p>
      </div>
      <el-button plain :loading="loading" @click="load">
        <el-icon><Refresh /></el-icon><span>刷新数据</span>
      </el-button>
    </div>

    <div v-if="loading && !stats" class="panel loading-panel"><el-skeleton :rows="8" animated /></div>

    <template v-else-if="stats">
      <div class="stat-cards">
        <div class="stat-card panel">
          <div class="stat-top"><span class="stat-icon green"><el-icon><Calendar /></el-icon></span><span class="stat-label">已通过活动</span></div>
          <div class="stat-value">{{ stats.approvedActivityCount }}<small>场</small></div>
          <div class="stat-foot">另有 <b>{{ stats.pendingActivityCount }}</b> 场待审核</div>
        </div>
        <div class="stat-card panel">
          <div class="stat-top"><span class="stat-icon blue"><el-icon><UserFilled /></el-icon></span><span class="stat-label">当前有效报名</span></div>
          <div class="stat-value">{{ stats.confirmedTotal }}<small>人次</small></div>
          <div class="stat-foot">总名额 <b>{{ stats.capacityTotal }}</b> 个 · 剩余 {{ Math.max(0, stats.capacityTotal - stats.confirmedTotal) }}</div>
        </div>
        <div class="stat-card panel">
          <div class="stat-top"><span class="stat-icon amber"><el-icon><Timer /></el-icon></span><span class="stat-label">候补队列人数</span></div>
          <div class="stat-value">{{ stats.waitlistedTotal }}<small>人</small></div>
          <div class="stat-foot">候补不占名额，也不锁定个人时间</div>
        </div>
        <div class="stat-card panel emphasis">
          <div class="stat-top"><span class="stat-icon light"><el-icon><TrendCharts /></el-icon></span><span class="stat-label">整体名额使用率</span></div>
          <div class="stat-value">{{ (Number(stats.usageRate) * 100).toFixed(1) }}<small>%</small></div>
          <div class="usage-track"><i :style="{ width: `${Math.min(100, Number(stats.usageRate) * 100)}%` }"></i></div>
          <div class="stat-foot light-text">有效报名总数 ÷ 总名额（按容量加权）</div>
        </div>
      </div>

      <div class="sub-stats">
        <span class="sub-stat"><i class="dot green"></i>取消报名 <b>{{ stats.cancelledTotal }}</b></span>
        <span class="sub-stat"><i class="dot grey"></i>主动退出候补 <b>{{ stats.withdrawnTotal }}</b></span>
        <span class="sub-stat"><i class="dot red"></i>递补复核跳过 <b>{{ stats.skippedTotal }}</b></span>
        <span class="sub-note">取消、退出、跳过均作为历史操作单独统计，不会回补为有效报名。</span>
      </div>

      <section class="table-panel panel">
        <div class="table-head">
          <div>
            <h2>活动参与明细</h2>
            <p>使用率 = 当前有效报名数 ÷ 活动容量，保留一位小数展示。</p>
          </div>
          <div class="table-tools">
            <el-date-picker
              v-model="dateRange"
              class="date-filter"
              type="daterange"
              value-format="YYYY-MM-DD"
              range-separator="至"
              start-placeholder="活动开始日期"
              end-placeholder="结束日期"
              @change="applyDateFilter"
            />
            <el-input v-model="keyword" placeholder="按活动名称筛选" clearable :prefix-icon="Search" class="search-input" />
          </div>
        </div>

        <div v-if="filteredRows.length === 0" class="empty-state">
          <strong>{{ stats.approvedActivityCount === 0 ? '这个时间范围内没有已通过的活动' : '没有匹配的活动' }}</strong>
          <p>{{ stats.approvedActivityCount === 0 ? '可以调整活动日期范围，或等待活动审核通过并收到学生报名。' : '换一个关键词试试。' }}</p>
        </div>

        <el-table v-else :data="pagedRows" class="stats-table">
          <el-table-column label="活动名称" min-width="200">
            <template #default="{ row }">
              <div class="title-cell">
                <span class="title-mark"></span>
                <div>
                  <strong>{{ row.title }}</strong>
                  <small>{{ fmtDateTime(row.startAt) }} · {{ phaseMeta[row.phase]?.label || '已通过' }}</small>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="容量" width="70" align="center">
            <template #default="{ row }"><span class="num-cell">{{ row.capacity }}</span></template>
          </el-table-column>
          <el-table-column label="有效报名" width="88" align="center">
            <template #default="{ row }"><span class="num-cell strong green">{{ row.confirmed }}</span></template>
          </el-table-column>
          <el-table-column label="候补" width="70" align="center">
            <template #default="{ row }"><span class="num-cell amber">{{ row.waitlisted }}</span></template>
          </el-table-column>
          <el-table-column label="剩余名额" width="85" align="center">
            <template #default="{ row }"><span class="num-cell">{{ row.remaining }}</span></template>
          </el-table-column>
          <el-table-column label="历史操作" width="118" align="center">
            <template #default="{ row }">
              <span class="history-counts">取消 {{ row.cancelled }} · 退出 {{ row.withdrawn }} · 跳过 {{ row.skipped }}</span>
            </template>
          </el-table-column>
          <el-table-column label="名额使用率" min-width="160">
            <template #default="{ row }">
              <div class="usage-row">
                <div class="usage-mini"><i :style="{ width: `${Math.min(100, Number(row.usageRate) * 100)}%` }"></i></div>
                <strong>{{ (Number(row.usageRate) * 100).toFixed(1) }}%</strong>
              </div>
            </template>
          </el-table-column>
        </el-table>

        <div v-if="filteredRows.length > pageSize" class="pagination-wrap">
          <el-pagination
            background
            layout="prev, pager, next, total"
            :total="filteredRows.length"
            :page-size="pageSize"
            :current-page="page"
            @current-change="page = $event"
          />
        </div>
        <p class="table-note"><el-icon><InfoFilled /></el-icon>待审核、已驳回与草稿活动不计入上述容量与使用率；校区汇总使用“有效报名总数 ÷ 总名额”，不对各活动百分比做简单平均。</p>
      </section>
    </template>

    <div v-else class="panel empty-state">
      <strong>统计数据暂时不可用</strong>
      <p>请稍后刷新页面重试。</p>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh, Calendar, UserFilled, Timer, TrendCharts, Search, InfoFilled } from '@element-plus/icons-vue'
import { http, errorMessage } from '../api/http'
import { authState } from '../auth'
import type { CampusStatistics } from '../types'
import { fmtDateTime } from '../utils'
import { phaseMeta } from '../utils'

const stats = ref<CampusStatistics | null>(null)
const loading = ref(true)
const keyword = ref('')
const dateRange = ref<[string, string] | null>(null)
const page = ref(1)
const pageSize = 8

const filteredRows = computed(() => {
  const all = stats.value?.activities || []
  const kw = keyword.value.trim().toLowerCase()
  return kw ? all.filter((r) => r.title.toLowerCase().includes(kw)) : all
})
const pagedRows = computed(() => {
  const start = (page.value - 1) * pageSize
  return filteredRows.value.slice(start, start + pageSize)
})

watch(keyword, () => {
  page.value = 1
})

watch(filteredRows, (next) => {
  const maxPage = Math.max(1, Math.ceil(next.length / pageSize))
  if (page.value > maxPage) page.value = maxPage
})

function applyDateFilter() {
  page.value = 1
  void load()
}

async function load() {
  loading.value = true
  try {
    const params: Record<string, string> = {}
    if (dateRange.value?.[0]) params.from = dateRange.value[0]
    if (dateRange.value?.[1]) params.to = dateRange.value[1]
    const { data } = await http.get<CampusStatistics>('/admin/statistics', { params })
    stats.value = data
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.page-subtitle code {
  font-family: "SFMono-Regular", Consolas, monospace;
  font-size: 11px;
  background: var(--brand-soft);
  color: var(--brand-dark);
  padding: 2px 5px;
  border-radius: 5px;
}

.loading-panel {
  padding: 30px;
}

.stat-cards {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 14px;
}

.stat-card {
  padding: 18px 19px 15px;
  display: flex;
  flex-direction: column;
}

.stat-top {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.stat-icon {
  width: 31px;
  height: 31px;
  border-radius: 9px;
  display: grid;
  place-items: center;
  font-size: 15px;
  flex-shrink: 0;
}

.stat-icon.green { background: var(--brand-soft); color: var(--brand); }
.stat-icon.blue { background: #e9f2f8; color: #4c85a7; }
.stat-icon.amber { background: #fff1dd; color: var(--amber); }
.stat-icon.light { background: rgba(255,255,255,0.16); color: #f7ecd3; }

.stat-label {
  font-size: 12px;
  color: var(--muted);
  font-weight: 600;
}

.stat-card.emphasis {
  background: linear-gradient(150deg, #176b57, #0e4b3d);
  border-color: transparent;
  color: #f1f8f3;
  box-shadow: 0 10px 24px rgba(15, 79, 64, 0.18);
}

.stat-card.emphasis .stat-label {
  color: rgba(235, 247, 240, 0.78);
}

.stat-value {
  font-size: 33px;
  line-height: 1.15;
  font-weight: 800;
  letter-spacing: -0.04em;
  color: var(--ink);
  margin-bottom: 8px;
  font-variant-numeric: tabular-nums;
}

.stat-card.emphasis .stat-value {
  color: #fff;
}

.stat-value small {
  font-size: 12px;
  font-weight: 500;
  letter-spacing: 0;
  color: #82988b;
  margin-left: 4px;
}

.stat-card.emphasis .stat-value small {
  color: rgba(235, 247, 240, 0.7);
}

.stat-foot {
  font-size: 11px;
  color: #8b9e92;
  line-height: 1.55;
  margin-top: auto;
}

.stat-foot b {
  color: #5a7a68;
  font-weight: 700;
}

.light-text {
  color: rgba(228, 243, 235, 0.68);
  margin-top: 8px;
}

.usage-track {
  height: 4px;
  background: rgba(255, 255, 255, 0.18);
  border-radius: 99px;
  overflow: hidden;
  margin: -1px 0 4px;
}

.usage-track i {
  display: block;
  height: 100%;
  background: #f2d08e;
  border-radius: inherit;
}

.sub-stats {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 18px;
  padding: 10px 15px;
  margin-bottom: 15px;
  background: rgba(255, 255, 255, 0.55);
  border: 1px solid var(--line);
  border-radius: 11px;
}

.sub-stat {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 11.5px;
  color: #72897d;
}

.sub-stat b {
  color: #486757;
  font-weight: 700;
  margin-left: 2px;
}

.dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  display: inline-block;
}

.dot.green { background: #39947b; }
.dot.grey { background: #a3b3a8; }
.dot.red { background: #ca7a6d; }

.sub-note {
  margin-left: auto;
  font-size: 10.5px;
  color: #9aaba0;
}

.table-panel {
  padding: 21px 22px 16px;
}

.table-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 15px;
  flex-wrap: wrap;
}

.table-head h2 {
  font-size: 15px;
  font-weight: 800;
  color: var(--ink);
  margin: 0 0 4px;
}

.table-head p {
  font-size: 11.5px;
  color: #8a9d91;
  margin: 0;
  line-height: 1.55;
}

.search-input {
  width: 220px;
}

.search-input :deep(.el-input__wrapper) {
  border-radius: 9px;
  box-shadow: 0 0 0 1px #dfe9e1 inset;
  background: #fafcfa;
}

.title-cell {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 2px 0;
}

.title-mark {
  width: 3px;
  height: 27px;
  border-radius: 99px;
  background: #74ab96;
  flex-shrink: 0;
}

.title-cell > div {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.title-cell strong {
  font-size: 12.5px;
  font-weight: 700;
  color: var(--ink);
}

.title-cell small {
  font-size: 10.5px;
  color: #95a69b;
}

.num-cell {
  font-size: 13px;
  font-weight: 650;
  color: #516d5e;
  font-variant-numeric: tabular-nums;
}

.num-cell.strong {
  font-size: 14px;
  font-weight: 800;
}

.num-cell.green { color: var(--brand); }
.num-cell.amber { color: var(--amber); }

.history-counts {
  font-size: 10.5px;
  color: #8b9e92;
  line-height: 1.5;
}

.usage-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.usage-mini {
  flex: 1;
  max-width: 85px;
  height: 5px;
  border-radius: 99px;
  background: #eaf1eb;
  overflow: hidden;
}

.usage-mini i {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, #6aae99, #25836a);
}

.usage-row strong {
  font-size: 11.5px;
  color: #496b5a;
  font-weight: 700;
  min-width: 42px;
  font-variant-numeric: tabular-nums;
}

.table-note {
  display: flex;
  align-items: flex-start;
  gap: 5px;
  margin: 14px 0 0;
  padding-top: 12px;
  border-top: 1px dashed #e4ebe5;
  font-size: 10.5px;
  color: #91a196;
  line-height: 1.65;
}

.table-note .el-icon {
  margin-top: 2px;
  flex-shrink: 0;
}

@media (max-width: 1060px) {
  .stat-cards {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .sub-note {
    margin-left: 0;
    flex-basis: 100%;
  }
}

@media (max-width: 620px) {
  .stat-cards {
    grid-template-columns: 1fr;
  }
  .table-panel {
    padding: 17px 14px 12px;
  }
  .search-input {
    width: 100%;
  }
}

.table-tools {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.date-filter {
  width: 270px;
  max-width: 100%;
}

.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}

@media (max-width: 620px) {
  .table-tools {
    width: 100%;
    justify-content: flex-start;
  }
  .date-filter {
    width: 100%;
  }
}
</style>
