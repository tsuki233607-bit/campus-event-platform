<template>
  <div class="page">
    <div class="page-heading">
      <div>
        <div class="eyebrow">ACCOUNT DIRECTORY · 账号管理</div>
        <h1 class="page-title">用户管理</h1>
        <p class="page-subtitle">维护本校区学生与活动主办方账号：新建、编辑、启停用与重置口令。管理员账号不在此处管理。</p>
      </div>
      <el-button type="primary" size="large" @click="openCreate">
        <el-icon><Plus /></el-icon>
        <span>新建账号</span>
      </el-button>
    </div>

    <section class="user-summary panel">
      <div class="summary-copy">
        <strong>{{ authState.user?.campusName }} · 账号目录</strong>
        <span>停用账号会立即使其现有登录会话失效；重置口令后该账号需用新口令重新登录。</span>
      </div>
      <div class="summary-stats">
        <div><span>当前结果</span><b>{{ counts.total }}</b></div>
        <div><span>启用中</span><b>{{ counts.enabled }}</b></div>
        <div><span>已停用</span><b>{{ counts.disabled }}</b></div>
        <div><span>学生 / 主办方</span><b>{{ counts.students }} / {{ counts.organizers }}</b></div>
      </div>
    </section>

    <section class="table-panel panel">
      <div class="toolbar">
        <el-input
          v-model="keyword"
          class="search-input"
          placeholder="按账号名搜索"
          clearable
          :prefix-icon="Search"
        />
        <el-select v-model="roleFilter" class="filter-select" placeholder="全部角色" aria-label="按角色筛选">
          <el-option label="全部角色" value="" />
          <el-option label="学生" value="STUDENT" />
          <el-option label="活动主办方" value="ORGANIZER" />
        </el-select>
        <el-select v-model="statusFilter" class="filter-select" placeholder="全部状态" aria-label="按状态筛选">
          <el-option label="全部状态" value="" />
          <el-option label="启用中" value="enabled" />
          <el-option label="已停用" value="disabled" />
        </el-select>
        <el-button plain :loading="loading" @click="load">
          <el-icon><Refresh /></el-icon>
          <span>刷新</span>
        </el-button>
      </div>

      <div v-if="loading && users.length === 0" class="loading-box">
        <el-skeleton :rows="6" animated />
      </div>
      <div v-else-if="loadError" class="empty-state">
        <strong>账号列表暂时不可用</strong>
        <p>{{ loadError }}</p>
        <el-button type="primary" plain @click="load">重新加载</el-button>
      </div>
      <div v-else-if="users.length === 0" class="empty-state">
        <strong>{{ hasFilters ? '没有符合条件的账号' : '本校区还没有可管理的账号' }}</strong>
        <p>{{ hasFilters ? '换一个搜索词或清除筛选条件再试试。' : '点击右上角“新建账号”创建第一名学生或活动主办方。' }}</p>
        <el-button v-if="hasFilters" plain @click="clearFilters">清除筛选</el-button>
        <el-button v-else type="primary" plain @click="openCreate">新建账号</el-button>
      </div>
      <el-table v-else v-loading="loading" :data="pagedUsers" class="users-table">
        <el-table-column label="账号" min-width="170">
          <template #default="{ row }">
            <div class="user-cell">
              <span class="user-avatar">{{ row.username.slice(0, 1).toUpperCase() }}</span>
              <div>
                <strong>{{ row.username }}</strong>
                <small>#{{ String(row.id).padStart(3, '0') }} · {{ row.campusName }}</small>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="角色" width="122">
          <template #default="{ row }">
            <el-tag :type="row.role === 'STUDENT' ? 'primary' : 'warning'" effect="light" size="small" round>
              {{ roleNames[row.role as Role] }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="年级" width="84" align="center">
          <template #default="{ row }">
            {{ row.role === 'STUDENT' ? gradeLabel(row.grade) : '—' }}
          </template>
        </el-table-column>
        <el-table-column label="状态" width="96" align="center">
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'" effect="light" size="small" round>
              {{ row.enabled ? '启用中' : '已停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="145">
          <template #default="{ row }">
            <span class="muted-cell">{{ fmtDateTime(row.createdAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" min-width="205">
          <template #default="{ row }">
            <div class="row-actions">
              <el-button link type="primary" size="small" :disabled="rowBusy === row.id" @click="openEdit(row)">
                编辑
              </el-button>
              <el-button link type="primary" size="small" :disabled="rowBusy === row.id" @click="openReset(row)">
                重置口令
              </el-button>
              <el-button
                link
                :type="row.enabled ? 'danger' : 'success'"
                size="small"
                :loading="rowBusy === row.id"
                @click="toggleEnabled(row)"
              >
                {{ row.enabled ? '停用' : '启用' }}
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div v-if="users.length > pageSize" class="pagination-wrap">
        <el-pagination
          background
          layout="prev, pager, next, total"
          :total="users.length"
          :page-size="pageSize"
          :current-page="page"
          @current-change="page = $event"
        />
      </div>

      <p class="table-footnote">
        <el-icon><InfoFilled /></el-icon>
        <span>账号名为 3–50 位字母、数字或下划线；学生必须填写年级，主办方不需要年级。角色与所属校区创建后不可修改，其他校区的账号请由对应校区管理员维护。</span>
      </p>
    </section>

    <!-- 新建账号 -->
    <el-dialog
      v-model="createVisible"
      title="新建账号"
      width="min(520px, 94vw)"
      destroy-on-close
      :close-on-click-modal="!creating"
    >
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-position="top" @submit.prevent>
        <el-form-item label="账号名（登录名）" prop="username">
          <el-input v-model="createForm.username" maxlength="50" placeholder="例如 student6 或 organizer_wang" autocomplete="off" />
        </el-form-item>
        <el-form-item label="初始口令" prop="password">
          <el-input
            v-model="createForm.password"
            type="password"
            show-password
            maxlength="64"
            placeholder="8–64 个字符，请线下告知本人"
            autocomplete="new-password"
          />
        </el-form-item>
        <el-form-item label="账号角色" prop="role">
          <el-radio-group v-model="createForm.role">
            <el-radio-button value="STUDENT">学生</el-radio-button>
            <el-radio-button value="ORGANIZER">活动主办方</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="createForm.role === 'STUDENT'" label="年级" prop="grade">
          <el-select v-model="createForm.grade" placeholder="请选择年级" style="width: 100%">
            <el-option v-for="g in gradeOptions" :key="g" :label="gradeNames[g]" :value="g" />
          </el-select>
        </el-form-item>
        <p class="dialog-hint">
          新账号归属于 <b>{{ authState.user?.campusName }}</b>，创建后即可登录。学生可维护兴趣与报名；主办方可创建活动并提交审核。管理员账号不能在此创建。
        </p>
      </el-form>
      <template #footer>
        <el-button :disabled="creating" @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreate">创建账号</el-button>
      </template>
    </el-dialog>

    <!-- 编辑账号 -->
    <el-dialog
      v-model="editVisible"
      title="编辑账号"
      width="min(500px, 94vw)"
      destroy-on-close
      :close-on-click-modal="!savingEdit"
    >
      <template v-if="editTarget">
        <div class="dialog-account">
          <span class="user-avatar">{{ editTarget.username.slice(0, 1).toUpperCase() }}</span>
          <div>
            <strong>{{ editTarget.username }}</strong>
            <small>{{ roleNames[editTarget.role] }} · {{ editTarget.campusName }}</small>
          </div>
        </div>
        <el-form ref="editFormRef" :model="editForm" :rules="editRules" label-position="top" @submit.prevent>
          <el-form-item label="账号名（登录名）" prop="username">
            <el-input v-model="editForm.username" maxlength="50" autocomplete="off" />
          </el-form-item>
          <el-form-item v-if="editTarget.role === 'STUDENT'" label="年级" prop="grade">
            <el-select v-model="editForm.grade" placeholder="请选择年级" style="width: 100%">
              <el-option v-for="g in gradeOptions" :key="g" :label="gradeNames[g]" :value="g" />
            </el-select>
          </el-form-item>
          <el-form-item label="账号状态">
            <el-switch v-model="editForm.enabled" active-text="启用" inactive-text="停用" />
          </el-form-item>
        </el-form>
        <p class="dialog-hint">修改账号名后需使用新账号名登录；停用账号会使该账号现有登录会话立即失效，但不会自动取消其已有报名记录。</p>
      </template>
      <template #footer>
        <el-button :disabled="savingEdit" @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingEdit" @click="submitEdit">保存修改</el-button>
      </template>
    </el-dialog>

    <!-- 重置口令 -->
    <el-dialog
      v-model="resetVisible"
      title="重置登录口令"
      width="min(460px, 92vw)"
      destroy-on-close
      :close-on-click-modal="!resetting"
    >
      <template v-if="resetTarget">
        <p class="dialog-hint reset-warning">
          将为账号 <b>{{ resetTarget.username }}</b> 设置新口令。重置后该账号所有已登录会话立即失效，需使用新口令重新登录。
        </p>
        <el-form ref="resetFormRef" :model="resetForm" :rules="resetRules" label-position="top" @submit.prevent>
          <el-form-item label="新口令" prop="password">
            <el-input
              v-model="resetForm.password"
              type="password"
              show-password
              maxlength="64"
              placeholder="8–64 个字符"
              autocomplete="new-password"
            />
          </el-form-item>
          <el-form-item label="确认新口令" prop="confirmPassword">
            <el-input
              v-model="resetForm.confirmPassword"
              type="password"
              show-password
              maxlength="64"
              placeholder="请再次输入新口令"
              autocomplete="new-password"
            />
          </el-form-item>
        </el-form>
      </template>
      <template #footer>
        <el-button :disabled="resetting" @click="resetVisible = false">取消</el-button>
        <el-button type="primary" :loading="resetting" @click="submitReset">确认重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { InfoFilled, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { http, errorMessage } from '../api/http'
import { authState, gradeNames, roleNames } from '../auth'
import type { CreateUserPayload, ManagedUser, Role, UpdateUserPayload } from '../types'
import { fmtDateTime, gradeLabel } from '../utils'

type ManageableRole = 'STUDENT' | 'ORGANIZER'

const gradeOptions = [1, 2, 3, 4]

const users = ref<ManagedUser[]>([])
const loading = ref(true)
const loadError = ref('')
const keyword = ref('')
const roleFilter = ref<'' | ManageableRole>('')
const statusFilter = ref<'' | 'enabled' | 'disabled'>('')
const rowBusy = ref<number | null>(null)
const page = ref(1)
const pageSize = 10

let requestSeq = 0
let keywordTimer: number | undefined

const hasFilters = computed(() => Boolean(keyword.value.trim() || roleFilter.value || statusFilter.value))
const counts = computed(() => ({
  total: users.value.length,
  enabled: users.value.filter((user) => user.enabled).length,
  disabled: users.value.filter((user) => !user.enabled).length,
  students: users.value.filter((user) => user.role === 'STUDENT').length,
  organizers: users.value.filter((user) => user.role === 'ORGANIZER').length,
}))
const pagedUsers = computed(() => {
  const start = (page.value - 1) * pageSize
  return users.value.slice(start, start + pageSize)
})

async function load() {
  const seq = ++requestSeq
  loading.value = true
  loadError.value = ''
  try {
    const params: Record<string, string> = {}
    const kw = keyword.value.trim()
    if (kw) params.keyword = kw
    if (roleFilter.value) params.role = roleFilter.value
    if (statusFilter.value) params.enabled = statusFilter.value === 'enabled' ? 'true' : 'false'
    const { data } = await http.get<ManagedUser[]>('/admin/users', { params })
    if (seq === requestSeq) {
      users.value = data
      const maxPage = Math.max(1, Math.ceil(data.length / pageSize))
      if (page.value > maxPage) page.value = maxPage
    }
  } catch (error) {
    if (seq === requestSeq) {
      users.value = []
      loadError.value = errorMessage(error)
    }
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

function clearFilters() {
  keyword.value = ''
  roleFilter.value = ''
  statusFilter.value = ''
}

watch([roleFilter, statusFilter], () => {
  page.value = 1
  void load()
})

watch(keyword, () => {
  window.clearTimeout(keywordTimer)
  keywordTimer = window.setTimeout(() => {
    page.value = 1
    void load()
  }, 300)
})

onMounted(load)
onBeforeUnmount(() => window.clearTimeout(keywordTimer))

// ---------- 新建账号 ----------
const createVisible = ref(false)
const creating = ref(false)
const createFormRef = ref<FormInstance>()
const createForm = reactive<{ username: string; password: string; role: ManageableRole; grade?: number }>({
  username: '',
  password: '',
  role: 'STUDENT',
  grade: undefined,
})

function validateCreateGrade(_rule: unknown, value: unknown, callback: (error?: Error) => void) {
  if (createForm.role === 'STUDENT' && (value === undefined || value === null || value === '')) {
    callback(new Error('请选择年级'))
  } else {
    callback()
  }
}

const createRules: FormRules = {
  username: [
    { required: true, message: '请输入账号名', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]{3,50}$/, message: '账号需为 3–50 位字母、数字或下划线', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入初始口令', trigger: 'blur' },
    { min: 8, max: 64, message: '口令长度需为 8–64 个字符', trigger: 'blur' },
  ],
  role: [{ required: true, message: '请选择账号角色', trigger: 'change' }],
  grade: [{ validator: validateCreateGrade, trigger: 'change' }],
}

watch(
  () => createForm.role,
  (role) => {
    if (role === 'ORGANIZER') createForm.grade = undefined
  },
)

function openCreate() {
  createForm.username = ''
  createForm.password = ''
  createForm.role = 'STUDENT'
  createForm.grade = undefined
  createVisible.value = true
}

async function submitCreate() {
  const valid = await createFormRef.value?.validate().catch(() => false)
  if (!valid) return
  creating.value = true
  try {
    const payload: CreateUserPayload = {
      username: createForm.username.trim(),
      password: createForm.password,
      role: createForm.role,
    }
    if (createForm.role === 'STUDENT') payload.grade = createForm.grade
    await http.post('/admin/users', payload)
    ElMessage.success(`账号 ${payload.username} 已创建`)
    createVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    creating.value = false
  }
}

// ---------- 编辑账号 ----------
const editVisible = ref(false)
const savingEdit = ref(false)
const editFormRef = ref<FormInstance>()
const editTarget = ref<ManagedUser | null>(null)
const editForm = reactive<{ username: string; grade?: number; enabled: boolean }>({
  username: '',
  grade: undefined,
  enabled: true,
})

function validateEditGrade(_rule: unknown, value: unknown, callback: (error?: Error) => void) {
  if (editTarget.value?.role === 'STUDENT' && (value === undefined || value === null || value === '')) {
    callback(new Error('请选择年级'))
  } else {
    callback()
  }
}

const editRules: FormRules = {
  username: [
    { required: true, message: '请输入账号名', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9_]{3,50}$/, message: '账号需为 3–50 位字母、数字或下划线', trigger: 'blur' },
  ],
  grade: [{ validator: validateEditGrade, trigger: 'change' }],
}

function openEdit(user: ManagedUser) {
  editTarget.value = user
  editForm.username = user.username
  editForm.grade = user.grade
  editForm.enabled = user.enabled
  editVisible.value = true
}

async function submitEdit() {
  const target = editTarget.value
  if (!target) return
  const valid = await editFormRef.value?.validate().catch(() => false)
  if (!valid) return
  savingEdit.value = true
  try {
    const payload: UpdateUserPayload = {
      username: editForm.username.trim(),
      enabled: editForm.enabled,
    }
    if (target.role === 'STUDENT') payload.grade = editForm.grade
    await http.put(`/admin/users/${target.id}`, payload)
    ElMessage.success('账号信息已更新')
    editVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    savingEdit.value = false
  }
}

// ---------- 重置口令 ----------
const resetVisible = ref(false)
const resetting = ref(false)
const resetFormRef = ref<FormInstance>()
const resetTarget = ref<ManagedUser | null>(null)
const resetForm = reactive({ password: '', confirmPassword: '' })

function validateResetConfirm(_rule: unknown, value: unknown, callback: (error?: Error) => void) {
  if (value !== resetForm.password) callback(new Error('两次输入的新口令不一致'))
  else callback()
}

const resetRules: FormRules = {
  password: [
    { required: true, message: '请输入新口令', trigger: 'blur' },
    { min: 8, max: 64, message: '口令长度需为 8–64 个字符', trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新口令', trigger: 'blur' },
    { validator: validateResetConfirm, trigger: 'blur' },
  ],
}

function openReset(user: ManagedUser) {
  resetTarget.value = user
  resetForm.password = ''
  resetForm.confirmPassword = ''
  resetVisible.value = true
}

async function submitReset() {
  const target = resetTarget.value
  if (!target) return
  const valid = await resetFormRef.value?.validate().catch(() => false)
  if (!valid) return
  resetting.value = true
  try {
    await http.post(`/admin/users/${target.id}/reset-password`, { password: resetForm.password })
    ElMessage.success(`已重置 ${target.username} 的登录口令`)
    resetVisible.value = false
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    resetting.value = false
  }
}

// ---------- 启用 / 停用 ----------
async function toggleEnabled(user: ManagedUser) {
  if (rowBusy.value !== null) return
  const next = !user.enabled
  if (!next) {
    try {
      await ElMessageBox.confirm(
        `停用后“${user.username}”将无法登录，现有登录会话会立即失效。其已有报名记录不会被自动取消。确定停用吗？`,
        '停用账号',
        { confirmButtonText: '确认停用', cancelButtonText: '取消', type: 'warning' },
      )
    } catch {
      return
    }
  }
  rowBusy.value = user.id
  try {
    const payload: UpdateUserPayload = { username: user.username, enabled: next }
    if (user.role === 'STUDENT') payload.grade = user.grade
    await http.put(`/admin/users/${user.id}`, payload)
    ElMessage.success(next ? '账号已启用' : '账号已停用')
    await load()
  } catch (error) {
    ElMessage.error(errorMessage(error))
  } finally {
    rowBusy.value = null
  }
}
</script>

<style scoped>
.user-summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  flex-wrap: wrap;
  padding: 18px 20px;
  margin-bottom: 16px;
}

.summary-copy strong {
  display: block;
  font-size: 15px;
  font-weight: 800;
  color: var(--ink);
  margin-bottom: 4px;
}

.summary-copy span {
  font-size: 11.5px;
  line-height: 1.6;
  color: #8a9d91;
}

.summary-stats {
  display: flex;
  gap: 26px;
  flex-wrap: wrap;
}

.summary-stats div {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.summary-stats span {
  font-size: 11px;
  color: #8a9d91;
}

.summary-stats b {
  font-size: 20px;
  font-weight: 800;
  color: var(--brand-dark);
  letter-spacing: -0.02em;
  font-variant-numeric: tabular-nums;
}

.table-panel {
  padding: 20px 22px 16px;
}

.toolbar {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 14px;
}

.search-input {
  width: 250px;
}

.search-input :deep(.el-input__wrapper),
.filter-select :deep(.el-select__wrapper) {
  border-radius: 9px;
  box-shadow: 0 0 0 1px #dfe9e1 inset;
  background: #fafcfa;
}

.filter-select {
  width: 138px;
}

.loading-box {
  padding: 14px 4px;
}

.users-table :deep(.el-table__cell) {
  padding: 9px 0;
}

.user-cell {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 2px 0;
}

.user-avatar {
  width: 30px;
  height: 30px;
  border-radius: 9px;
  background: var(--brand-soft);
  color: var(--brand);
  display: grid;
  place-items: center;
  font-weight: 800;
  font-size: 12px;
  flex-shrink: 0;
}

.user-cell strong {
  display: block;
  font-size: 12.5px;
  font-weight: 700;
  color: var(--ink);
  line-height: 1.35;
}

.user-cell small {
  display: block;
  margin-top: 2px;
  font-size: 10.5px;
  color: #95a69b;
}

.muted-cell {
  font-size: 11.5px;
  color: #7e9287;
}

.row-actions {
  display: flex;
  align-items: center;
  gap: 2px;
  flex-wrap: nowrap;
}

.table-footnote {
  display: flex;
  align-items: flex-start;
  gap: 5px;
  margin: 14px 0 0;
  padding-top: 12px;
  border-top: 1px dashed #e4ebe5;
  font-size: 10.5px;
  line-height: 1.65;
  color: #91a196;
}

.table-footnote .el-icon {
  margin-top: 2px;
  flex-shrink: 0;
}

.dialog-account {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 10px 12px;
  margin-bottom: 14px;
  background: var(--brand-mist);
  border: 1px solid var(--line);
  border-radius: 11px;
}

.dialog-account strong {
  display: block;
  font-size: 13px;
  color: var(--ink);
}

.dialog-account small {
  display: block;
  margin-top: 2px;
  font-size: 11px;
  color: #8a9d91;
}

.dialog-hint {
  margin: 2px 0 0;
  font-size: 11.5px;
  line-height: 1.7;
  color: #8a9d91;
}

.reset-warning {
  margin-bottom: 14px;
  padding: 10px 12px;
  background: var(--amber-soft);
  border-radius: 10px;
  color: #8a5a2b;
}

@media (max-width: 760px) {
  .user-summary {
    align-items: flex-start;
  }

  .summary-stats {
    gap: 18px;
  }

  .table-panel {
    padding: 16px 14px 12px;
  }

  .search-input {
    width: 100%;
  }

  .filter-select {
    flex: 1;
    min-width: 120px;
  }
}

.pagination-wrap {
  display: flex;
  justify-content: flex-end;
  margin-top: 14px;
}
</style>
