<template>
  <div class="page editor-page">
    <div class="editor-top">
      <button class="back-link" type="button" @click="$router.push('/organizer/activities')">
        <el-icon><ArrowLeft /></el-icon> 返回我的活动
      </button>
    </div>

    <div class="page-heading editor-heading">
      <div>
        <div class="eyebrow">{{ isEdit ? 'EDIT ACTIVITY' : 'NEW ACTIVITY' }} · 活动策划</div>
        <h1 class="page-title">{{ isEdit ? '修改活动' : '发布新活动' }}</h1>
        <p class="page-subtitle">先保存为草稿，再提交给本校区管理员审核。审核通过后，活动才会出现在学生的推荐列表中。</p>
      </div>
      <div v-if="isEdit" class="edit-state">
        <span class="soft-chip" :class="originalStatus === 'REJECTED' ? 'red' : 'grey'">
          当前状态 · {{ originalStatus === 'REJECTED' ? '已驳回，可修改重提' : '草稿' }}
        </span>
      </div>
    </div>

    <div v-if="loading" class="panel loading-card"><el-skeleton :rows="12" animated /></div>

    <el-alert
      v-else-if="originalStatus === 'REJECTED' && rejectReason"
      class="reject-alert"
      type="error"
      :closable="false"
      show-icon
      title="上次审核未通过，请根据原因修改后重新提交"
      :description="rejectReason"
    />

    <div v-if="!loading" class="editor-layout">
      <div class="editor-main">
        <section class="panel form-section">
          <div class="section-head">
            <span class="step-badge">01</span>
            <div><h2>活动基本信息</h2><p>告诉同学们这是什么活动、在哪里举办、有什么值得参加。</p></div>
          </div>
          <div class="field">
            <label for="title">活动主题 <em>*</em></label>
            <el-input id="title" v-model="form.title" size="large" maxlength="120" show-word-limit placeholder="例如：AI 应用实践讲座" />
          </div>
          <div class="field">
            <label for="description">活动介绍 <em>*</em></label>
            <el-input
              id="description"
              v-model="form.description"
              type="textarea"
              :rows="5"
              maxlength="3000"
              show-word-limit
              resize="none"
              placeholder="活动内容、流程、注意事项等，最多3000字"
            />
          </div>
          <div class="two-col">
            <div class="field">
              <label for="location">活动地点 <em>*</em></label>
              <el-input
                id="location"
                v-model="form.location"
                maxlength="160"
                show-word-limit
                placeholder="例如：主校区 · 图书馆报告厅"
              />
            </div>
            <div class="field">
              <label for="contact">咨询方式 <em>*</em></label>
              <el-input
                id="contact"
                v-model="form.contact"
                maxlength="160"
                show-word-limit
                placeholder="例如：周老师 · 校内邮箱 zhou@campus.example"
              />
            </div>
          </div>
          <p class="field-help">地点与咨询方式会展示在推荐卡片和学生的参与记录中，请在提交审核前核对。</p>
          <div class="field">
            <label>举办校区</label>
            <div class="locked-campus">
              <el-icon><LocationFilled /></el-icon>
              <strong>{{ authState.user?.campusName }}</strong>
              <span>活动归属主办方所在校区，审核由该校区管理员负责。</span>
            </div>
          </div>
        </section>

        <section class="panel form-section">
          <div class="section-head">
            <span class="step-badge amber">02</span>
            <div><h2>时间与报名窗口</h2><p>统一使用北京时间，精确到分钟。报名截止不能晚于活动开始时间。</p></div>
          </div>
          <div class="two-col">
            <div class="field">
              <label>活动开始时间 <em>*</em></label>
              <el-date-picker v-model="form.startAt" type="datetime" placeholder="选择开始时间" format="YYYY年MM月DD日 HH:mm" value-format="YYYY-MM-DDTHH:mm:ss" :clearable="false" style="width: 100%" />
            </div>
            <div class="field">
              <label>活动结束时间 <em>*</em></label>
              <el-date-picker v-model="form.endAt" type="datetime" placeholder="选择结束时间" format="YYYY年MM月DD日 HH:mm" value-format="YYYY-MM-DDTHH:mm:ss" :clearable="false" style="width: 100%" />
            </div>
            <div class="field">
              <label>报名开始时间 <em>*</em></label>
              <el-date-picker v-model="form.regStartAt" type="datetime" placeholder="选择开始时间" format="YYYY年MM月DD日 HH:mm" value-format="YYYY-MM-DDTHH:mm:ss" :clearable="false" style="width: 100%" />
            </div>
            <div class="field">
              <label>报名截止时间 <em>*</em></label>
              <el-date-picker v-model="form.regEndAt" type="datetime" placeholder="选择截止时间" format="YYYY年MM月DD日 HH:mm" value-format="YYYY-MM-DDTHH:mm:ss" :clearable="false" style="width: 100%" />
            </div>
          </div>
          <div class="time-rule">
            <el-icon><InfoFilled /></el-icon>
            <span>时间顺序须满足：报名开始 &lt; 报名截止 ≤ 活动开始 &lt; 活动结束。报名截止同时关闭报名、取消、候补与递补。</span>
          </div>
        </section>

        <section class="panel form-section">
          <div class="section-head">
            <span class="step-badge blue">03</span>
            <div><h2>名额与报名条件</h2><p>推荐排名不会绕过这些条件；提交报名时后端会逐项复核。</p></div>
          </div>
          <div class="two-col">
            <div class="field">
              <label>活动名额 <em>*</em></label>
              <div class="number-row">
                <el-input-number v-model="form.capacity" :min="1" :max="5000" controls-position="right" />
                <span>人 <small>，最多5000</small></span>
              </div>
            </div>
            <div class="field">
              <label>报名年级范围 <em>*</em></label>
              <div class="range-row">
                <el-select v-model="form.gradeMin" style="width: 50%">
                  <el-option v-for="g in reference?.grades || [1,2,3,4]" :key="g" :label="gradeLabel(g)" :value="g" />
                </el-select>
                <span>至</span>
                <el-select v-model="form.gradeMax" style="width: 50%">
                  <el-option v-for="g in reference?.grades || [1,2,3,4]" :key="g" :label="gradeLabel(g)" :value="g" />
                </el-select>
              </div>
            </div>
          </div>

          <div class="field">
            <label>允许报名的校区 <em>*</em><small class="label-hint">可多选，必须包含举办校区</small></label>
            <div class="campus-options">
              <button
                v-for="campus in reference?.campuses || []"
                :key="campus.id"
                type="button"
                class="select-card"
                :class="{ chosen: form.allowedCampusIds.includes(campus.id), locked: campus.id === authState.user?.campusId }"
                @click="toggleCampus(campus.id)"
              >
                <span class="check-box"><el-icon v-if="form.allowedCampusIds.includes(campus.id)"><Check /></el-icon></span>
                <div><strong>{{ campus.name }}</strong><small>{{ campus.id === authState.user?.campusId ? '举办校区 · 必选' : '允许跨校区报名' }}</small></div>
                <el-icon v-if="campus.id === authState.user?.campusId" class="lock-icon"><Lock /></el-icon>
              </button>
            </div>
            <p class="field-help">跨校区报名只放宽报名范围；校区分值仍按“是否同校区”独立计算，不影响资格判断。</p>
          </div>
        </section>

        <section class="panel form-section">
          <div class="section-head">
            <span class="step-badge rose">04</span>
            <div><h2>兴趣标签</h2><p>可多选也可不选。学生命中标签数 ÷ 本活动标签总数 × 50 为兴趣分。</p></div>
          </div>
          <div class="tag-selector">
            <button
              v-for="tag in reference?.tags || []"
              :key="tag.id"
              type="button"
              class="tag-option"
              :class="{ chosen: form.tagIds.includes(tag.id) }"
              @click="toggleTag(tag.id)"
            >
              <span class="tag-hash">#</span>{{ tag.name }}
              <el-icon v-if="form.tagIds.includes(tag.id)"><Check /></el-icon>
            </button>
          </div>
          <p class="field-help">已选 {{ form.tagIds.length }} 个标签。不设置标签时，所有学生的兴趣项均为0分。</p>
        </section>
      </div>

      <aside class="editor-side">
        <div class="side-panel panel">
          <div class="side-head">
            <span class="side-dot"></span>
            <h3>发布流程</h3>
          </div>
          <div class="flow-list">
            <div class="flow-item active">
              <span>1</span>
              <div><strong>填写并保存</strong><p>此刻仅为草稿，学生不可见。</p></div>
            </div>
            <div class="flow-line"></div>
            <div class="flow-item">
              <span>2</span>
              <div><strong>本校区管理员审核</strong><p>通过或驳回，驳回须写明原因。</p></div>
            </div>
            <div class="flow-line"></div>
            <div class="flow-item">
              <span>3</span>
              <div><strong>通过后公开发布</strong><p>进入推荐列表，核心字段锁定。</p></div>
            </div>
          </div>
          <div class="side-tip">
            <el-icon><Warning /></el-icon>
            <p>审核通过后，主题、时间、报名窗口、容量与条件都不能再修改；请提交前仔细核对。</p>
          </div>
        </div>

        <div class="side-panel panel action-panel">
          <el-button type="primary" size="large" class="publish-btn" :loading="saving && submitAfterSave" :disabled="saving" @click="save(true)">
            <el-icon v-if="!(saving && submitAfterSave)"><Promotion /></el-icon>
            {{ saving && submitAfterSave ? '正在提交…' : '保存并提交审核' }}
          </el-button>
          <el-button size="large" class="draft-btn" :loading="saving && !submitAfterSave" :disabled="saving" @click="save(false)">
            <el-icon v-if="!(saving && !submitAfterSave)"><DocumentAdd /></el-icon>
            {{ saving && !submitAfterSave ? '正在保存…' : '仅保存草稿' }}
          </el-button>
          <button type="button" class="cancel-link" :disabled="saving" @click="$router.push('/organizer/activities')">取消并返回</button>
        </div>
      </aside>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  ArrowLeft, LocationFilled, InfoFilled, Check, Lock, Warning, Promotion, DocumentAdd,
} from '@element-plus/icons-vue'
import dayjs from 'dayjs'
import { http, errorMessage } from '../api/http'
import { authState, loadReference } from '../auth'
import { gradeLabel } from '../utils'
import type { ActivityRequest, ActivityView } from '../types'

const route = useRoute()
const router = useRouter()
const reference = computed(() => authState.reference)
const isEdit = computed(() => Boolean(route.params.id))
const loading = ref(false)
const saving = ref(false)
const submitAfterSave = ref(false)
const originalStatus = ref<string>('DRAFT')
const rejectReason = ref('')

const form = reactive({
  title: '',
  description: '',
  location: '',
  contact: '',
  campusId: authState.user?.campusId || 0,
  startAt: '',
  endAt: '',
  regStartAt: '',
  regEndAt: '',
  capacity: 20,
  gradeMin: 1,
  gradeMax: 4,
  tagIds: [] as number[],
  allowedCampusIds: [] as number[],
})

function setNewDefaults() {
  const base = dayjs().add(1, 'day').minute(0).second(0).millisecond(0).hour(19)
  form.startAt = base.format('YYYY-MM-DDTHH:mm:ss')
  form.endAt = base.add(2, 'hour').format('YYYY-MM-DDTHH:mm:ss')
  form.regStartAt = dayjs().second(0).millisecond(0).format('YYYY-MM-DDTHH:mm:ss')
  form.regEndAt = base.subtract(2, 'hour').format('YYYY-MM-DDTHH:mm:ss')
  form.allowedCampusIds = authState.user ? [authState.user.campusId] : []
}

function populate(data: ActivityView) {
  form.title = data.title
  form.description = data.description
  form.location = data.location
  form.contact = data.contact
  form.campusId = data.campusId
  form.startAt = dayjs(data.startAt).format('YYYY-MM-DDTHH:mm:ss')
  form.endAt = dayjs(data.endAt).format('YYYY-MM-DDTHH:mm:ss')
  form.regStartAt = dayjs(data.regStartAt).format('YYYY-MM-DDTHH:mm:ss')
  form.regEndAt = dayjs(data.regEndAt).format('YYYY-MM-DDTHH:mm:ss')
  form.capacity = data.capacity
  form.gradeMin = data.gradeMin
  form.gradeMax = data.gradeMax
  form.tagIds = data.tags.map((tag) => tag.id)
  form.allowedCampusIds = data.allowedCampuses.map((campus) => campus.id)
}

function toggleTag(id: number) {
  const idx = form.tagIds.indexOf(id)
  if (idx >= 0) form.tagIds.splice(idx, 1)
  else form.tagIds.push(id)
}

function toggleCampus(id: number) {
  if (id === authState.user?.campusId) return
  const idx = form.allowedCampusIds.indexOf(id)
  if (idx >= 0) form.allowedCampusIds.splice(idx, 1)
  else form.allowedCampusIds.push(id)
}

async function init() {
  try {
    if (!authState.reference) await loadReference()
    if (isEdit.value) {
      loading.value = true
      const { data } = await http.get<ActivityView>(`/organizer/activities/${route.params.id}`)
      if (data.status !== 'DRAFT' && data.status !== 'REJECTED') {
        ElMessage.warning('待审核或已通过的活动不能修改')
        await router.replace('/organizer/activities')
        return
      }
      originalStatus.value = data.status
      rejectReason.value = data.rejectReason || ''
      populate(data)
    } else {
      setNewDefaults()
    }
  } catch (error) {
    ElMessage.error(errorMessage(error))
    await router.replace('/organizer/activities')
  } finally {
    loading.value = false
  }
}

function validate(): boolean {
  if (form.title.trim().length < 2 || form.title.trim().length > 120) {
    ElMessage.warning('活动主题需为2至120个字')
    return false
  }
  if (!form.description.trim()) {
    ElMessage.warning('请填写活动介绍')
    return false
  }
  if (!form.location.trim() || form.location.trim().length > 160) {
    ElMessage.warning('请填写活动地点，且不超过160个字')
    return false
  }
  if (!form.contact.trim() || form.contact.trim().length > 160) {
    ElMessage.warning('请填写咨询方式，且不超过160个字')
    return false
  }
  if (!form.startAt || !form.endAt || !form.regStartAt || !form.regEndAt) {
    ElMessage.warning('请完整填写活动时间与报名起止时间')
    return false
  }
  const s = dayjs(form.startAt)
  const e = dayjs(form.endAt)
  const rs = dayjs(form.regStartAt)
  const re = dayjs(form.regEndAt)
  if (!s.isBefore(e)) {
    ElMessage.warning('活动结束时间必须晚于开始时间')
    return false
  }
  if (!rs.isBefore(re)) {
    ElMessage.warning('报名截止时间必须晚于报名开始时间')
    return false
  }
  if (re.isAfter(s)) {
    ElMessage.warning('报名截止时间不能晚于活动开始时间')
    return false
  }
  if (!s.isAfter(dayjs()) || !re.isAfter(dayjs())) {
    ElMessage.warning('活动与报名窗口必须安排在未来的时间')
    return false
  }
  if (!Number.isInteger(form.capacity) || form.capacity < 1 || form.capacity > 5000) {
    ElMessage.warning('名额必须为1至5000的整数')
    return false
  }
  if (form.gradeMin > form.gradeMax) {
    ElMessage.warning('起始年级不能高于结束年级')
    return false
  }
  if (form.allowedCampusIds.length === 0) {
    ElMessage.warning('至少选择一个允许报名的校区')
    return false
  }
  return true
}

async function save(submit: boolean) {
  if (saving.value) return
  if (!validate()) return
  saving.value = true
  submitAfterSave.value = submit
  try {
    const payload: ActivityRequest = {
      title: form.title.trim(),
      description: form.description.trim(),
      location: form.location.trim(),
      contact: form.contact.trim(),
      campusId: form.campusId,
      startAt: form.startAt,
      endAt: form.endAt,
      regStartAt: form.regStartAt,
      regEndAt: form.regEndAt,
      capacity: form.capacity,
      gradeMin: form.gradeMin,
      gradeMax: form.gradeMax,
      tagIds: form.tagIds,
      allowedCampusIds: form.allowedCampusIds,
    }
    const { data: saved } = isEdit.value
      ? await http.put<ActivityView>(`/organizer/activities/${route.params.id}`, payload)
      : await http.post<ActivityView>('/organizer/activities', payload)
    if (submit) {
      await http.post(`/organizer/activities/${saved.id}/submit`)
      ElMessage.success('活动已保存并提交审核')
    } else {
      ElMessage.success('活动草稿已保存')
    }
    await router.push('/organizer/activities')
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    saving.value = false
  }
}

onMounted(init)
</script>

<style scoped>
.editor-top {
  margin-bottom: 14px;
}

.back-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: none;
  background: transparent;
  cursor: pointer;
  color: #748a7e;
  font-size: 12.5px;
  font-weight: 550;
  padding: 5px 0;
}

.back-link:hover {
  color: var(--brand);
}

.editor-heading {
  align-items: flex-start;
}

.reject-alert {
  margin-bottom: 16px;
  border-radius: 12px;
}

.loading-card {
  padding: 28px;
}

.editor-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  gap: 18px;
  align-items: start;
}

.editor-main {
  display: flex;
  flex-direction: column;
  gap: 15px;
}

.form-section {
  padding: 24px 25px 25px;
}

.section-head {
  display: flex;
  align-items: flex-start;
  gap: 11px;
  margin-bottom: 21px;
}

.step-badge {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  background: var(--brand-soft);
  color: var(--brand-dark);
  display: grid;
  place-items: center;
  font-family: Georgia, serif;
  font-size: 12px;
  font-weight: 700;
  flex-shrink: 0;
  margin-top: 1px;
}

.step-badge.amber { background: #fff2dd; color: var(--amber); }
.step-badge.blue { background: #eaf3f9; color: #427b9e; }
.step-badge.rose { background: #fcefea; color: #b26b59; }

.section-head h2 {
  font-size: 15px;
  font-weight: 800;
  margin: 0 0 4px;
  color: var(--ink);
}

.section-head p {
  font-size: 11.5px;
  color: #85998d;
  line-height: 1.55;
  margin: 0;
}

.field {
  margin-bottom: 18px;
}

.field:last-child {
  margin-bottom: 0;
}

.field label {
  display: flex;
  align-items: center;
  gap: 3px;
  font-size: 12px;
  font-weight: 650;
  color: #3f5c4e;
  margin-bottom: 7px;
}

.field label em {
  color: #c66c5c;
  font-style: normal;
}

.label-hint {
  margin-left: 6px;
  font-weight: 400;
  color: #94a69b;
  font-size: 10.5px;
}

.two-col {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px 18px;
}

.two-col .field {
  margin-bottom: 0;
}

.two-col + .field {
  margin-top: 18px;
}

.form-section :deep(.el-input__wrapper),
.form-section :deep(.el-textarea__inner),
.form-section :deep(.el-select__wrapper) {
  border-radius: 10px;
  box-shadow: 0 0 0 1px #dde8e0 inset;
  background: #fbfcfa;
}

.form-section :deep(.el-input__wrapper.is-focus),
.form-section :deep(.el-textarea__inner:focus),
.form-section :deep(.el-select__wrapper.is-focused) {
  box-shadow: 0 0 0 1.5px var(--brand) inset, 0 0 0 3px rgba(23, 107, 87, 0.065);
  background: #fff;
}

.form-section :deep(.el-textarea__inner) {
  line-height: 1.8;
  padding: 11px 13px;
  font-size: 13px;
}

.locked-campus {
  display: flex;
  align-items: center;
  gap: 8px;
  background: #f5f9f6;
  border: 1px solid #e3ede6;
  border-radius: 11px;
  padding: 11px 13px;
  color: #416252;
}

.locked-campus .el-icon {
  color: #729b88;
}

.locked-campus strong {
  font-size: 12.5px;
}

.locked-campus span {
  font-size: 11px;
  color: #8a9f92;
  margin-left: 2px;
}

.time-rule {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  margin-top: 17px;
  padding: 10px 12px;
  border-radius: 9px;
  background: #f3f8fa;
  border: 1px solid #e4eef3;
  color: #668392;
  font-size: 11px;
  line-height: 1.65;
}

.time-rule .el-icon {
  margin-top: 2px;
  flex-shrink: 0;
  color: #7197aa;
}

.number-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: #536d60;
}

.number-row small {
  color: #96a79c;
  font-size: 10.5px;
}

.range-row {
  display: flex;
  align-items: center;
  gap: 8px;
  color: #85988c;
  font-size: 12px;
}

.campus-options {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 9px;
}

.select-card {
  display: flex;
  align-items: center;
  gap: 10px;
  text-align: left;
  border: 1px solid #dfe9e1;
  background: #fbfcfa;
  border-radius: 11px;
  padding: 11px 12px;
  cursor: pointer;
  transition: all 0.16s ease;
}

.select-card:hover {
  border-color: #afccbd;
}

.select-card.chosen {
  border-color: #74ad98;
  background: #eef8f3;
}

.select-card.locked {
  cursor: default;
}

.check-box {
  width: 17px;
  height: 17px;
  border-radius: 5px;
  border: 1.5px solid #cbdad0;
  display: grid;
  place-items: center;
  background: white;
  color: #fff;
  font-size: 11px;
  flex-shrink: 0;
}

.select-card.chosen .check-box {
  background: var(--brand);
  border-color: var(--brand);
}

.select-card > div {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.select-card strong {
  font-size: 12.5px;
  color: #3e5b4d;
  font-weight: 650;
}

.select-card small {
  font-size: 10.5px;
  color: #8da095;
}

.lock-icon {
  margin-left: auto;
  font-size: 12px;
  color: #92ad9e;
}

.field-help {
  margin: 9px 0 0;
  font-size: 11px;
  color: #8d9f94;
  line-height: 1.6;
}

.tag-selector {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.tag-option {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: 1px solid #dfe9e1;
  background: #fafcfa;
  color: #567063;
  border-radius: 9px;
  padding: 7px 12px;
  font-size: 12px;
  font-weight: 550;
  cursor: pointer;
  transition: all 0.15s ease;
}

.tag-option:hover {
  border-color: #a8c9bb;
}

.tag-option.chosen {
  background: var(--brand-soft);
  border-color: #7ab29d;
  color: var(--brand-dark);
}

.tag-hash {
  color: #9cb5a7;
  font-weight: 500;
}

.tag-option .el-icon {
  margin-left: 3px;
  font-size: 11px;
}

.editor-side {
  position: sticky;
  top: 96px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.side-panel {
  padding: 19px 18px;
  border-radius: 16px;
}

.side-head {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-bottom: 16px;
}

.side-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--brand);
}

.side-head h3 {
  margin: 0;
  font-size: 13px;
  font-weight: 800;
  color: var(--ink);
}

.flow-item {
  display: flex;
  gap: 10px;
  align-items: flex-start;
}

.flow-item > span {
  width: 23px;
  height: 23px;
  border-radius: 50%;
  background: #eff4ef;
  color: #84998d;
  display: grid;
  place-items: center;
  font-size: 10.5px;
  font-weight: 700;
  flex-shrink: 0;
  margin-top: 1px;
}

.flow-item.active > span {
  background: var(--brand);
  color: white;
  box-shadow: 0 0 0 4px var(--brand-soft);
}

.flow-item strong {
  font-size: 12px;
  color: #486557;
  display: block;
  margin-bottom: 3px;
}

.flow-item p {
  font-size: 10.5px;
  color: #8c9f93;
  line-height: 1.55;
  margin: 0;
}

.flow-line {
  width: 1px;
  height: 18px;
  background: #dce8df;
  margin: 3px 0 3px 11px;
}

.side-tip {
  display: flex;
  gap: 7px;
  align-items: flex-start;
  margin-top: 17px;
  padding-top: 14px;
  border-top: 1px dashed #e2ebe3;
  color: #92775b;
  font-size: 11px;
  line-height: 1.65;
}

.side-tip .el-icon {
  color: #c6935c;
  margin-top: 2px;
  flex-shrink: 0;
}

.side-tip p {
  margin: 0;
}

.action-panel {
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.action-panel .el-button {
  width: 100%;
  height: 41px;
  border-radius: 10px;
  font-size: 12.5px;
  margin-left: 0;
}

.publish-btn {
  background: linear-gradient(135deg, #176b57, #125646);
  border: none;
}

.draft-btn {
  background: #fff;
  color: var(--ink-soft);
  border-color: #d5e2d8;
}

.cancel-link {
  border: none;
  background: transparent;
  cursor: pointer;
  color: #8da095;
  font-size: 11.5px;
  padding: 4px;
}

.cancel-link:hover {
  color: var(--brand);
}

@media (max-width: 930px) {
  .editor-layout {
    grid-template-columns: 1fr;
  }
  .editor-side {
    position: static;
  }
  .side-panel:first-child {
    display: none;
  }
  .action-panel {
    flex-direction: row;
    flex-wrap: wrap;
    align-items: center;
  }
  .action-panel .el-button {
    flex: 1;
    min-width: 150px;
  }
  .cancel-link {
    width: 100%;
  }
}

@media (max-width: 620px) {
  .form-section {
    padding: 18px 16px;
  }
  .two-col {
    grid-template-columns: 1fr;
  }
  .campus-options {
    grid-template-columns: 1fr;
  }
  .locked-campus {
    flex-wrap: wrap;
  }
  .locked-campus span {
    flex-basis: 100%;
    margin-left: 22px;
  }
}
</style>
