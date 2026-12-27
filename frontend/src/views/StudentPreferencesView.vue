<template>
  <div class="page">
    <div class="page-heading">
      <div>
        <div class="eyebrow">YOUR SIGNALS · 个性化设置</div>
        <h1 class="page-title">兴趣与空闲时间</h1>
        <p class="page-subtitle">告诉系统你喜欢什么、什么时候有空。偏好只影响推荐排序，不会锁定你的时间，也不代表一定具备报名资格。</p>
      </div>
      <div class="profile-badge panel">
        <div class="profile-avatar">{{ usernameInitial }}</div>
        <div>
          <strong>{{ authState.user?.username }}</strong>
          <span>{{ authState.user?.campusName }} · {{ gradeLabel(authState.user?.grade) }}（来自学生档案）</span>
        </div>
      </div>
    </div>

    <div class="pref-layout">
      <div class="pref-main">
        <section class="panel pref-panel">
          <div class="panel-heading">
            <div class="icon-tile"><el-icon><CollectionTag /></el-icon></div>
            <div>
              <h2>我的兴趣标签</h2>
              <p>最多影响推荐分的 <strong>50 分</strong>：命中标签数 ÷ 活动标签总数。</p>
            </div>
            <span class="panel-count">{{ selectedTagIds.length }} 项已选</span>
          </div>
          <div v-if="loading" class="skeleton-box"><el-skeleton :rows="3" animated /></div>
          <div v-else class="tag-selector">
            <button
              v-for="tag in reference?.tags || []"
              :key="tag.id"
              type="button"
              class="tag-option"
              :class="{ chosen: selectedTagIds.includes(tag.id) }"
              @click="toggleTag(tag.id)"
            >
              <span class="tag-check">
                <el-icon v-if="selectedTagIds.includes(tag.id)"><Check /></el-icon>
              </span>
              {{ tag.name }}
            </button>
          </div>
          <p class="field-tip">没有选中的兴趣不会得分，但活动仍可能出现在推荐列表中。可以随时回来调整。</p>
        </section>

        <section class="panel pref-panel">
          <div class="panel-heading">
            <div class="icon-tile warm"><el-icon><Calendar /></el-icon></div>
            <div>
              <h2>我可支配的空闲时段</h2>
              <p>最多影响推荐分的 <strong>30 分</strong>：活动与你的空闲时段并集的重叠分钟数 ÷ 活动总分钟数。</p>
            </div>
            <span class="panel-count">{{ slots.length }} 个时段</span>
          </div>

          <div v-if="loading" class="skeleton-box"><el-skeleton :rows="3" animated /></div>
          <div v-else-if="slots.length === 0" class="no-slots">
            <div class="no-slot-icon"><el-icon><Coffee /></el-icon></div>
            <div>
              <strong>还没有填写空闲时段</strong>
              <p>未填写时，空闲时间项为 0 分，活动仍可以正常推荐和报名。你可以添加具体的日期与时间区间。</p>
            </div>
          </div>
          <div v-else class="slot-list">
            <div class="slot-head">
              <span>开始时间</span>
              <span>结束时间</span>
              <span></span>
            </div>
            <div v-for="(slot, idx) in slots" :key="slot.key" class="slot-row">
              <el-date-picker
                v-model="slot.startAt"
                type="datetime"
                placeholder="选择开始时间"
                format="YYYY年MM月DD日 HH:mm"
                value-format="YYYY-MM-DDTHH:mm:ss"
                :clearable="false"
              />
              <span class="slot-arrow">→</span>
              <el-date-picker
                v-model="slot.endAt"
                type="datetime"
                placeholder="选择结束时间"
                format="YYYY年MM月DD日 HH:mm"
                value-format="YYYY-MM-DDTHH:mm:ss"
                :clearable="false"
              />
              <button type="button" class="remove-slot" title="删除这个时段" @click="removeSlot(idx)">
                <el-icon><Delete /></el-icon>
              </button>
            </div>
          </div>
          <button type="button" class="add-slot" @click="addSlot">
            <span><el-icon><Plus /></el-icon></span>
            <div>
              <strong>添加一个空闲时段</strong>
              <small>可以添加同一天的多段空闲，计算时会自动合并重叠区间</small>
            </div>
          </button>
        </section>
      </div>

      <aside class="pref-side">
        <div class="side-card panel">
          <h3>推荐分是怎么来的？</h3>
          <p class="side-intro">满分 100 分，三项权重固定。相同分数时，更早开始的活动排在前面。</p>
          <div class="weight-item">
            <div class="weight-top"><span><b>01</b> 兴趣匹配</span><strong>50</strong></div>
            <div class="weight-bar"><i style="width: 50%"></i></div>
            <p>学生兴趣与活动标签的交集 ÷ 活动标签数</p>
          </div>
          <div class="weight-item">
            <div class="weight-top"><span><b>02</b> 校区匹配</span><strong>20</strong></div>
            <div class="weight-bar campus"><i style="width: 20%"></i></div>
            <p>活动举办校区与所属校区相同得满分</p>
          </div>
          <div class="weight-item">
            <div class="weight-top"><span><b>03</b> 空闲时间</span><strong>30</strong></div>
            <div class="weight-bar time"><i style="width: 30%"></i></div>
            <p>活动时长中被你的空闲区间覆盖的比例</p>
          </div>

          <div class="side-rule"></div>
          <div class="reminder">
            <el-icon><InfoFilled /></el-icon>
            <div>
              <strong>偏好不等于资格</strong>
              <p>年级、所属校区、是否与已报名活动时间冲突，以及剩余名额会在提交报名时重新校验。</p>
            </div>
          </div>
          <div class="reminder calm">
            <el-icon><CircleCheck /></el-icon>
            <div>
              <strong>候补不锁定时间</strong>
              <p>候补期间你可以继续报名其它活动；若递补复核时发生冲突，系统会记录原因并跳过。</p>
            </div>
          </div>
        </div>

        <div class="save-card panel">
          <div class="save-text">
            <strong>{{ dirty ? '你有尚未保存的更改' : '偏好已是最新' }}</strong>
            <span>{{ dirty ? '保存后会立即影响推荐排序与理由。' : '调整兴趣或时段后记得点击保存。' }}</span>
          </div>
          <el-button type="primary" :loading="saving" :disabled="loading" @click="save">
            <el-icon v-if="!saving"><Select /></el-icon>
            <span>{{ saving ? '正在保存…' : '保存偏好设置' }}</span>
          </el-button>
        </div>
      </aside>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  CollectionTag, Calendar, Check, Delete, Plus, InfoFilled, CircleCheck, Select, Coffee,
} from '@element-plus/icons-vue'
import dayjs from 'dayjs'
import { http, errorMessage } from '../api/http'
import { authState, loadReference } from '../auth'
import { gradeLabel } from '../utils'
import type { PreferenceView } from '../types'

interface EditableSlot { key: number; startAt: string; endAt: string }

const loading = ref(true)
const saving = ref(false)
const reference = computed(() => authState.reference)
const selectedTagIds = ref<number[]>([])
const slots = ref<EditableSlot[]>([])
const snapshot = ref('')
let slotKeySeed = 1

const usernameInitial = computed(() => (authState.user?.username || '?').slice(0, 1).toUpperCase())
const currentSignature = computed(() => JSON.stringify({
  tags: [...selectedTagIds.value].sort((a, b) => a - b),
  slots: slots.value.map((s) => [s.startAt, s.endAt]).sort(),
}))
const dirty = computed(() => currentSignature.value !== snapshot.value)

function toggleTag(id: number) {
  const idx = selectedTagIds.value.indexOf(id)
  if (idx >= 0) selectedTagIds.value.splice(idx, 1)
  else selectedTagIds.value.push(id)
}

function addSlot() {
  if (slots.value.length >= 100) {
    ElMessage.warning('最多填写100个空闲时段')
    return
  }
  const start = dayjs().add(1, 'day').hour(9).minute(0).second(0).millisecond(0)
  slots.value.push({
    key: slotKeySeed++,
    startAt: start.format('YYYY-MM-DDTHH:mm:ss'),
    endAt: start.add(2, 'hour').format('YYYY-MM-DDTHH:mm:ss'),
  })
}

function removeSlot(index: number) {
  slots.value.splice(index, 1)
}

function takeSnapshot() {
  snapshot.value = currentSignature.value
}

async function load() {
  loading.value = true
  try {
    if (!reference.value) await loadReference()
    const { data } = await http.get<PreferenceView>('/student/preferences')
    selectedTagIds.value = data.interests.map((tag) => tag.id)
    slots.value = data.availabilities.map((slot) => ({
      key: slotKeySeed++,
      startAt: dayjs(slot.startAt).format('YYYY-MM-DDTHH:mm:ss'),
      endAt: dayjs(slot.endAt).format('YYYY-MM-DDTHH:mm:ss'),
    }))
    takeSnapshot()
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    loading.value = false
  }
}

async function save() {
  for (const slot of slots.value) {
    if (!slot.startAt || !slot.endAt) {
      ElMessage.warning('请完整填写每个空闲时段的开始和结束时间')
      return
    }
    if (!dayjs(slot.startAt).isBefore(dayjs(slot.endAt))) {
      ElMessage.warning('每个空闲时段的结束时间必须晚于开始时间')
      return
    }
  }
  saving.value = true
  try {
    const { data } = await http.put<PreferenceView>('/student/preferences', {
      interestTagIds: selectedTagIds.value,
      availabilities: slots.value.map((s) => ({ startAt: s.startAt, endAt: s.endAt })),
    })
    selectedTagIds.value = data.interests.map((tag) => tag.id)
    slots.value = data.availabilities.map((slot) => ({
      key: slotKeySeed++,
      startAt: dayjs(slot.startAt).format('YYYY-MM-DDTHH:mm:ss'),
      endAt: dayjs(slot.endAt).format('YYYY-MM-DDTHH:mm:ss'),
    }))
    takeSnapshot()
    ElMessage.success('偏好已保存，推荐排序与理由已更新')
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.profile-badge {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 15px 10px 10px;
  border-radius: 14px;
  flex-shrink: 0;
}

.profile-avatar {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: var(--brand-soft);
  color: var(--brand);
  display: grid;
  place-items: center;
  font-weight: 800;
  font-size: 14px;
}

.profile-badge > div:last-child {
  display: flex;
  flex-direction: column;
  line-height: 1.45;
}

.profile-badge strong {
  font-size: 12.5px;
  color: var(--ink);
}

.profile-badge span {
  font-size: 10.5px;
  color: var(--muted);
}

.pref-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 318px;
  gap: 18px;
  align-items: start;
}

.pref-main {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.pref-panel {
  padding: 24px 25px;
}

.panel-heading {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 21px;
}

.icon-tile {
  width: 38px;
  height: 38px;
  border-radius: 11px;
  background: var(--brand-soft);
  color: var(--brand);
  display: grid;
  place-items: center;
  font-size: 18px;
  flex-shrink: 0;
}

.icon-tile.warm {
  background: #fff2dd;
  color: var(--amber);
}

.panel-heading h2 {
  font-size: 16px;
  font-weight: 800;
  margin: 0 0 4px;
  color: var(--ink);
}

.panel-heading p {
  font-size: 12px;
  color: var(--muted);
  line-height: 1.6;
  margin: 0;
}

.panel-heading p strong {
  color: var(--brand);
  font-weight: 700;
}

.panel-count {
  margin-left: auto;
  font-size: 11px;
  font-weight: 600;
  color: var(--brand-dark);
  background: var(--brand-mist);
  padding: 4px 9px;
  border-radius: 7px;
  white-space: nowrap;
  flex-shrink: 0;
}

.skeleton-box {
  padding: 5px 0 10px;
}

.tag-selector {
  display: flex;
  flex-wrap: wrap;
  gap: 9px;
}

.tag-option {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 8px 14px 8px 10px;
  border-radius: 11px;
  border: 1px solid #dfe9e1;
  background: #fafcfa;
  color: #567063;
  font-size: 12.5px;
  font-weight: 550;
  cursor: pointer;
  transition: all 0.17s ease;
}

.tag-option:hover {
  border-color: #a8c9bb;
  background: #f5faf7;
  transform: translateY(-1px);
}

.tag-option.chosen {
  border-color: #73ad97;
  background: #e9f5ef;
  color: var(--brand-dark);
  box-shadow: 0 2px 7px rgba(23, 107, 87, 0.07);
}

.tag-check {
  width: 17px;
  height: 17px;
  border-radius: 6px;
  border: 1.5px solid #ccdad1;
  display: grid;
  place-items: center;
  font-size: 11px;
  color: white;
  background: #fff;
  transition: all 0.15s ease;
}

.tag-option.chosen .tag-check {
  background: var(--brand);
  border-color: var(--brand);
}

.field-tip {
  margin: 16px 0 0;
  font-size: 11.5px;
  color: #8b9c92;
  line-height: 1.6;
}

.no-slots {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding: 16px;
  background: #f8faf7;
  border: 1px dashed #d6e3da;
  border-radius: 12px;
}

.no-slot-icon {
  width: 32px;
  height: 32px;
  background: #fff;
  border: 1px solid #e4ede6;
  border-radius: 9px;
  display: grid;
  place-items: center;
  color: #8ba899;
  flex-shrink: 0;
}

.no-slots strong {
  font-size: 12.5px;
  color: var(--ink-soft);
}

.no-slots p {
  margin: 4px 0 0;
  color: #84968c;
  font-size: 11.5px;
  line-height: 1.65;
}

.slot-list {
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.slot-head {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 24px minmax(0, 1fr) 32px;
  gap: 7px;
  padding: 0 2px 3px;
  font-size: 10.5px;
  color: #8da095;
  letter-spacing: 0.02em;
}

.slot-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 24px minmax(0, 1fr) 32px;
  gap: 7px;
  align-items: center;
}

.slot-row :deep(.el-date-editor.el-input) {
  width: 100%;
}

.slot-row :deep(.el-input__wrapper) {
  border-radius: 9px;
  box-shadow: 0 0 0 1px #e2ebe4 inset;
  background: #fbfcfa;
  padding: 2px 10px;
}

.slot-arrow {
  text-align: center;
  color: #9fb2a6;
  font-size: 14px;
}

.remove-slot {
  width: 30px;
  height: 30px;
  border: 1px solid #e1e9e2;
  background: #fff;
  border-radius: 9px;
  color: #8b9d92;
  display: grid;
  place-items: center;
  cursor: pointer;
  transition: all 0.16s ease;
}

.remove-slot:hover {
  color: var(--red);
  border-color: #edc9c3;
  background: var(--red-soft);
}

.add-slot {
  margin-top: 13px;
  width: 100%;
  display: flex;
  align-items: center;
  gap: 10px;
  text-align: left;
  padding: 10px;
  border-radius: 11px;
  border: 1px dashed #cbded3;
  background: transparent;
  cursor: pointer;
  transition: all 0.17s ease;
}

.add-slot:hover {
  background: var(--brand-mist);
  border-color: #98c1af;
}

.add-slot > span {
  width: 30px;
  height: 30px;
  border-radius: 9px;
  background: var(--brand-soft);
  color: var(--brand);
  display: grid;
  place-items: center;
  font-size: 15px;
  flex-shrink: 0;
}

.add-slot > div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.add-slot strong {
  font-size: 12px;
  color: var(--brand-dark);
  font-weight: 650;
}

.add-slot small {
  font-size: 10.5px;
  color: #8ea297;
}

.pref-side {
  display: flex;
  flex-direction: column;
  gap: 14px;
  position: sticky;
  top: 98px;
}

.side-card {
  padding: 22px 21px;
}

.side-card h3 {
  font-size: 15px;
  font-weight: 800;
  margin: 0 0 7px;
  color: var(--ink);
}

.side-intro {
  font-size: 11.5px;
  color: #7e9388;
  line-height: 1.7;
  margin: 0 0 17px;
}

.weight-item {
  margin-bottom: 15px;
}

.weight-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 5px;
  font-size: 12px;
  color: #4d6a5d;
  font-weight: 600;
}

.weight-top b {
  font-family: Georgia, serif;
  font-weight: 400;
  font-size: 11px;
  color: #a0b2a7;
  margin-right: 5px;
}

.weight-top strong {
  font-size: 15px;
  color: var(--brand-dark);
  font-weight: 800;
}

.weight-bar {
  height: 5px;
  border-radius: 99px;
  background: #edf1ed;
  overflow: hidden;
  margin-bottom: 5px;
}

.weight-bar i {
  display: block;
  height: 100%;
  background: #3b9177;
  border-radius: inherit;
}

.weight-bar.campus i {
  background: #e0a250;
}

.weight-bar.time i {
  background: #6a9bba;
}

.weight-item p {
  font-size: 10.5px;
  color: #8a9d91;
  line-height: 1.55;
  margin: 0;
}

.side-rule {
  height: 1px;
  background: #e9efea;
  margin: 16px 0 15px;
}

.reminder {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  background: #fff7ed;
  border: 1px solid #f6e8d8;
  border-radius: 10px;
  padding: 10px 11px;
  margin-bottom: 8px;
}

.reminder .el-icon {
  color: #c68842;
  font-size: 15px;
  margin-top: 1px;
  flex-shrink: 0;
}

.reminder strong {
  font-size: 11.5px;
  color: #85613a;
  display: block;
  margin-bottom: 3px;
}

.reminder p {
  font-size: 10.5px;
  color: #9b8163;
  line-height: 1.6;
  margin: 0;
}

.reminder.calm {
  background: #f1f8f4;
  border-color: #deede4;
  margin-bottom: 0;
}

.reminder.calm .el-icon {
  color: var(--brand);
}

.reminder.calm strong {
  color: #3a6554;
}

.reminder.calm p {
  color: #6f8d7e;
}

.save-card {
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.save-text {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.save-text strong {
  font-size: 12px;
  color: var(--ink-soft);
}

.save-text span {
  font-size: 10.5px;
  color: #8a9d91;
}

.save-card .el-button {
  width: 100%;
  height: 38px;
  border-radius: 10px;
  font-size: 12.5px;
}

@media (max-width: 960px) {
  .pref-layout {
    grid-template-columns: 1fr;
  }
  .pref-side {
    position: static;
  }
  .side-card .reminder {
    margin-bottom: 9px;
  }
  .save-card {
    flex-direction: row;
    align-items: center;
    justify-content: space-between;
  }
  .save-card .el-button {
    width: auto;
    min-width: 150px;
  }
}

@media (max-width: 600px) {
  .pref-panel {
    padding: 18px 16px;
  }
  .panel-heading {
    flex-wrap: wrap;
  }
  .panel-count {
    margin-left: 50px;
  }
  .slot-head {
    display: none;
  }
  .slot-row {
    grid-template-columns: 1fr;
    padding: 10px;
    background: #f7faf7;
    border-radius: 11px;
    border: 1px solid #e5eee7;
    gap: 5px;
    position: relative;
  }
  .slot-arrow {
    display: none;
  }
  .remove-slot {
    position: absolute;
    right: 6px;
    top: 6px;
  }
  .save-card {
    flex-direction: column;
    align-items: stretch;
  }
  .save-card .el-button {
    width: 100%;
  }
}
</style>
