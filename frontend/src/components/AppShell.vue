<template>
  <div class="shell">
    <header class="topbar">
      <div class="topbar-inner">
        <router-link :to="homeFor(authState.user!.role)" class="brand">
          <svg class="brand-mark" viewBox="0 0 52 52" aria-hidden="true">
            <rect width="52" height="52" rx="15" fill="#176b57" />
            <path d="M11 22.5L26 11l15 11.5V41H11z" fill="#f6f1e3" />
            <path d="M21 41V29h10v12" fill="#e69a70" />
            <circle cx="38" cy="15" r="6" fill="#f2c76b" />
          </svg>
          <span class="brand-text">
            <strong>CampusFlow</strong>
            <small>校园活动平台</small>
          </span>
        </router-link>

        <nav class="main-nav" aria-label="主导航">
          <router-link
            v-for="item in navItems"
            :key="item.to"
            :to="item.to"
            class="nav-link"
            :class="{ active: isActive(item.to) }"
          >
            <span class="nav-dot"></span>{{ item.label }}
          </router-link>
        </nav>

        <div class="user-area">
          <div class="avatar">{{ initial }}</div>
          <div class="user-meta">
            <div class="user-name">
              {{ displayName }}
              <span v-if="authState.user?.grade" class="grade-dot">· {{ gradeLabel(authState.user.grade) }}</span>
            </div>
            <div class="user-role">{{ roleNames[authState.user!.role] }} · {{ authState.user!.campusName }}</div>
          </div>
          <el-tooltip content="退出登录" placement="bottom">
            <button class="logout-btn" aria-label="退出登录" @click="handleLogout">
              <el-icon><SwitchButton /></el-icon>
            </button>
          </el-tooltip>
        </div>
      </div>
    </header>
    <main class="shell-main">
      <router-view v-slot="{ Component }">
        <transition name="fade-up" mode="out-in">
          <component :is="Component" />
        </transition>
      </router-view>
    </main>
    <footer class="shell-footer">
      <span>CampusFlow · 多校区校园活动推荐与名额分配系统</span>
      <span>规则公开，推荐可解释，每一个名额都可追溯</span>
    </footer>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { SwitchButton } from '@element-plus/icons-vue'
import { authState, roleNames, logout, homeFor } from '../auth'
import { gradeLabel } from '../utils'

const route = useRoute()
const router = useRouter()

const studentNames: Record<string, string> = {
  student1: '林知夏',
  student2: '陈屿',
  student3: '周小满',
  student4: '沈星河',
  student5: '许嘉木',
  organizer_zhou: '周老师',
  organizer_lin: '林老师',
  admin_main: '主校区管理员',
  admin_east: '东校区管理员',
}
const displayName = computed(() => studentNames[authState.user?.username || ''] || authState.user?.username || '')
const initial = computed(() => displayName.value.slice(0, 1))

const navItems = computed(() => {
  const role = authState.user?.role
  if (role === 'STUDENT') {
    return [
      { to: '/student/recommend', label: '为你推荐' },
      { to: '/student/participations', label: '我的参与' },
      { to: '/student/preferences', label: '偏好设置' },
    ]
  }
  if (role === 'ORGANIZER') {
    return [{ to: '/organizer/activities', label: '我的活动' }]
  }
  return [
    { to: '/admin/review', label: '活动审核' },
    { to: '/admin/stats', label: '数据统计' },
  ]
})

function isActive(to: string) {
  return route.path === to || route.path.startsWith(to + '/')
}

async function handleLogout() {
  try {
    await ElMessageBox.confirm('确定退出当前账号吗？', '退出登录', {
      confirmButtonText: '退出',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  await logout()
  router.replace({ name: 'login' })
}
</script>

<style scoped>
.shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}

.topbar {
  position: sticky;
  top: 0;
  z-index: 30;
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(16px);
  border-bottom: 1px solid var(--line);
}

.topbar-inner {
  max-width: 1180px;
  margin: 0 auto;
  height: 76px;
  padding: 0 28px;
  display: flex;
  align-items: center;
  gap: 32px;
}

.brand {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.brand-mark {
  width: 40px;
  height: 40px;
  border-radius: 12px;
}

.brand-text {
  display: flex;
  flex-direction: column;
  line-height: 1.12;
}

.brand-text strong {
  font-size: 17px;
  letter-spacing: -0.02em;
  color: var(--brand-deep);
  font-weight: 800;
}

.brand-text small {
  font-size: 10.5px;
  color: var(--muted);
  letter-spacing: 0.12em;
  margin-top: 4px;
}

.main-nav {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-right: auto;
  overflow-x: auto;
  scrollbar-width: none;
}

.nav-link {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 9px 15px;
  border-radius: 99px;
  font-size: 13.5px;
  font-weight: 600;
  color: var(--muted);
  transition: all 0.18s ease;
  white-space: nowrap;
}

.nav-link:hover {
  color: var(--brand);
  background: var(--brand-mist);
}

.nav-link.active {
  color: var(--brand-dark);
  background: var(--brand-soft);
}

.nav-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: currentColor;
  opacity: 0.45;
}

.nav-link.active .nav-dot {
  opacity: 1;
}

.user-area {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.avatar {
  width: 36px;
  height: 36px;
  border-radius: 12px;
  background: linear-gradient(135deg, #176b57, #2e8c73);
  color: #fff;
  display: grid;
  place-items: center;
  font-weight: 700;
  font-size: 14px;
  box-shadow: inset 0 0 0 2px rgba(255, 255, 255, 0.22);
}

.user-meta {
  line-height: 1.35;
}

.user-name {
  font-size: 13px;
  font-weight: 700;
  color: var(--ink);
}

.grade-dot {
  font-weight: 500;
  color: var(--muted);
}

.user-role {
  font-size: 11px;
  color: var(--muted);
}

.logout-btn {
  margin-left: 4px;
  width: 32px;
  height: 32px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  border: 1px solid var(--line);
  background: transparent;
  color: var(--muted);
  cursor: pointer;
  transition: all 0.18s ease;
}

.logout-btn:hover {
  color: var(--red);
  border-color: #efc7c2;
  background: var(--red-soft);
}

.shell-main {
  flex: 1;
}

.shell-footer {
  border-top: 1px solid var(--line);
  padding: 18px 28px 24px;
  display: flex;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  color: #8c9c95;
  font-size: 11.5px;
  background: rgba(255, 255, 255, 0.35);
}

@media (max-width: 980px) {
  .topbar-inner {
    gap: 16px;
  }
  .brand-text small {
    display: none;
  }
  .user-meta {
    display: none;
  }
}

@media (max-width: 720px) {
  .topbar-inner {
    height: auto;
    min-height: 64px;
    padding: 10px 16px;
    flex-wrap: wrap;
    row-gap: 8px;
  }
  .brand {
    order: 1;
  }
  .user-area {
    order: 2;
    margin-left: auto;
  }
  .main-nav {
    order: 3;
    flex-basis: 100%;
    margin-right: 0;
    padding-bottom: 2px;
  }
  .nav-link {
    padding: 7px 12px;
    font-size: 12.5px;
  }
  .shell-footer {
    display: block;
    padding: 16px;
  }
  .shell-footer span {
    display: block;
    margin-bottom: 4px;
  }
}
</style>
