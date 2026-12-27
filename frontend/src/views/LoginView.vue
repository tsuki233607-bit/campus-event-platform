<template>
  <div class="login-page">
    <div class="login-card">
      <section class="hero">
        <div class="hero-deco deco-one"></div>
        <div class="hero-deco deco-two"></div>
        <div class="hero-deco deco-three"></div>
        <div class="hero-top">
          <div class="hero-brand">
            <svg viewBox="0 0 52 52" aria-hidden="true">
              <rect width="52" height="52" rx="15" fill="#f6f1e3" />
              <path d="M11 22.5L26 11l15 11.5V41H11z" fill="#176b57" />
              <path d="M21 41V29h10v12" fill="#e69a70" />
              <circle cx="38" cy="15" r="6" fill="#f2c76b" />
            </svg>
            <span>CampusFlow</span>
          </div>
          <span class="hero-pill">Web 开发课程项目 · 第七题</span>
        </div>

        <div class="hero-copy">
          <p class="hero-kicker">多校区校园活动平台</p>
          <h1>让每一场校园活动，<br />遇到真正合适的人。</h1>
          <p class="hero-desc">从活动发布、审核到推荐与候补递补，一条清晰、公平、可验证的参与路径。</p>
        </div>

        <div class="feature-list">
          <div class="feature">
            <span class="feature-no">01</span>
            <div>
              <strong>可解释的个性化推荐</strong>
              <p>兴趣、校区、空闲时间三项透明计分，推荐理由一目了然。</p>
            </div>
          </div>
          <div class="feature">
            <span class="feature-no">02</span>
            <div>
              <strong>有序、可追溯的候补递补</strong>
              <p>名额释放后按序复核，跳过原因完整记录，不超额、不重复占用。</p>
            </div>
          </div>
          <div class="feature">
            <span class="feature-no">03</span>
            <div>
              <strong>面向真实场景的权限边界</strong>
              <p>学生、主办方与校区管理员各自可见、可做，边界由后端强制校验。</p>
            </div>
          </div>
        </div>

        <div class="hero-bottom">
          <span class="pulse"></span>
          <span>Vue 3 · Spring Boot · MySQL</span>
          <span class="hero-bottom-sep">/</span>
          <span>多校区 · 三类角色 · 一个单体</span>
        </div>
      </section>

      <section class="form-side">
        <div class="form-wrap">
          <div class="form-top-mark">WELCOME BACK</div>
          <h2>欢迎回来</h2>
          <p class="form-sub">登录你的校园活动账号，看看下一次精彩在哪里。</p>

          <el-form class="login-form" @submit.prevent="submit">
            <label class="field-label" for="username">账号</label>
            <el-input
              id="username"
              v-model="form.username"
              size="large"
              placeholder="请输入用户名"
              autocomplete="username"
              :prefix-icon="User"
              clearable
            />
            <label class="field-label second" for="password">密码</label>
            <el-input
              id="password"
              v-model="form.password"
              size="large"
              type="password"
              placeholder="请输入登录密码"
              autocomplete="current-password"
              :prefix-icon="Lock"
              show-password
              @keyup.enter="submit"
            />
            <p v-if="errorText" class="login-error">{{ errorText }}</p>
            <el-button class="submit-btn" type="primary" size="large" native-type="submit" :loading="loading" @click="submit">
              {{ loading ? '正在登录…' : '进入平台' }}
              <el-icon v-if="!loading" class="arrow-icon"><Right /></el-icon>
            </el-button>
          </el-form>

          <div class="demo-box">
            <div class="demo-head">
              <span class="dot"></span>
              <span>演示账号</span>
              <small>点击快速填入用户名</small>
            </div>
            <div class="demo-groups">
              <div v-for="group in demoGroups" :key="group.role" class="demo-group">
                <span class="demo-role">{{ group.role }}</span>
                <div class="demo-chips">
                  <button
                    v-for="acc in group.accounts"
                    :key="acc.id"
                    type="button"
                    class="demo-chip"
                    :class="{ chosen: form.username === acc.id }"
                    @click="fillAccount(acc.id)"
                  >{{ acc.label }} <code>{{ acc.id }}</code></button>
                </div>
              </div>
            </div>
            <p class="demo-tip">演示口令由首次启动时的配置 <code>APP_DEMO_PASSWORD</code> 指定；未配置时查看启动日志生成的一次性口令。</p>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock, Right } from '@element-plus/icons-vue'
import { login, homeFor } from '../auth'
import { errorMessage } from '../api/http'

const router = useRouter()
const route = useRoute()
const form = reactive({ username: '', password: '' })
const loading = ref(false)
const errorText = ref('')

const demoGroups = [
  { role: '学生', accounts: [{ id: 'student1', label: '林知夏' }, { id: 'student2', label: '陈屿' }, { id: 'student4', label: '沈星河' }] },
  { role: '主办方', accounts: [{ id: 'organizer_zhou', label: '周老师' }, { id: 'organizer_lin', label: '林老师' }] },
  { role: '管理员', accounts: [{ id: 'admin_main', label: '主校区' }, { id: 'admin_east', label: '东校区' }] },
]

function fillAccount(id: string) {
  form.username = id
  form.password = ''
  errorText.value = ''
  document.getElementById('password')?.focus()
}

async function submit() {
  if (loading.value) return
  errorText.value = ''
  if (!form.username.trim() || !form.password) {
    errorText.value = '请填写账号和密码'
    return
  }
  loading.value = true
  try {
    const user = await login(form.username.trim(), form.password)
    ElMessage.success(`欢迎回来，${form.username.trim()}`)
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
    const allowedPrefix = user.role === 'STUDENT' ? '/student' : user.role === 'ORGANIZER' ? '/organizer' : '/admin'
    await router.replace(redirect.startsWith(allowedPrefix) ? redirect : homeFor(user.role))
  } catch (error) {
    errorText.value = errorMessage(error)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 28px;
  background:
    radial-gradient(circle at 8% 12%, rgba(223, 191, 125, 0.16), transparent 28%),
    radial-gradient(circle at 94% 82%, rgba(42, 137, 112, 0.14), transparent 30%),
    #eef2ec;
}

.login-card {
  width: min(1120px, 100%);
  min-height: 690px;
  display: grid;
  grid-template-columns: 1.04fr 0.96fr;
  background: #fff;
  border-radius: 30px;
  overflow: hidden;
  box-shadow: 0 30px 80px rgba(17, 65, 50, 0.16);
  border: 1px solid rgba(255, 255, 255, 0.6);
}

.hero {
  position: relative;
  overflow: hidden;
  padding: 40px 44px 34px;
  background:
    linear-gradient(160deg, rgba(255, 255, 255, 0.035), transparent 45%),
    linear-gradient(150deg, #0f5142 0%, #0d493b 48%, #0a3b30 100%);
  color: #f1f6f1;
  display: flex;
  flex-direction: column;
}

.hero::before {
  content: '';
  position: absolute;
  inset: 0;
  opacity: 0.06;
  background-image: linear-gradient(#fff 1px, transparent 1px), linear-gradient(90deg, #fff 1px, transparent 1px);
  background-size: 44px 44px;
  mask-image: linear-gradient(160deg, #000, transparent 72%);
}

.hero-deco {
  position: absolute;
  border-radius: 50%;
  pointer-events: none;
}

.deco-one {
  width: 360px;
  height: 360px;
  right: -150px;
  top: -120px;
  border: 1px solid rgba(246, 241, 227, 0.17);
  box-shadow: 0 0 0 36px rgba(246, 241, 227, 0.035), 0 0 0 78px rgba(246, 241, 227, 0.022);
}

.deco-two {
  width: 210px;
  height: 210px;
  left: -95px;
  bottom: 100px;
  background: radial-gradient(circle at 35% 30%, rgba(242, 199, 107, 0.18), rgba(230, 154, 112, 0.03) 68%);
  border: 1px solid rgba(242, 199, 107, 0.1);
}

.deco-three {
  width: 76px;
  height: 76px;
  right: 70px;
  bottom: 84px;
  border: 14px solid rgba(230, 154, 112, 0.13);
}

.hero-top,
.hero-copy,
.feature-list,
.hero-bottom {
  position: relative;
  z-index: 1;
}

.hero-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 58px;
}

.hero-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 800;
  font-size: 17px;
  letter-spacing: 0.01em;
}

.hero-brand svg {
  width: 34px;
  height: 34px;
}

.hero-pill {
  font-size: 10.5px;
  letter-spacing: 0.04em;
  padding: 5px 10px;
  border-radius: 99px;
  border: 1px solid rgba(255, 255, 255, 0.2);
  color: rgba(255, 255, 255, 0.72);
  white-space: nowrap;
}

.hero-kicker {
  color: #edcf95;
  letter-spacing: 0.18em;
  font-size: 12px;
  font-weight: 700;
  margin-bottom: 14px;
}

.hero-copy h1 {
  font-size: clamp(31px, 3.2vw, 42px);
  line-height: 1.32;
  letter-spacing: -0.025em;
  font-weight: 800;
  margin: 0 0 18px;
  color: #fbfcf8;
}

.hero-desc {
  margin: 0 0 44px;
  max-width: 390px;
  line-height: 1.85;
  font-size: 14px;
  color: rgba(235, 244, 237, 0.72);
}

.feature-list {
  display: flex;
  flex-direction: column;
  gap: 18px;
  max-width: 415px;
}

.feature {
  display: flex;
  gap: 14px;
  align-items: flex-start;
}

.feature-no {
  font-family: Georgia, serif;
  font-size: 13px;
  color: #e9c787;
  padding-top: 2px;
  letter-spacing: 0.03em;
  min-width: 22px;
}

.feature strong {
  display: block;
  font-size: 14px;
  color: #f5f9f4;
  margin-bottom: 4px;
  font-weight: 650;
}

.feature p {
  margin: 0;
  font-size: 12px;
  color: rgba(224, 238, 230, 0.62);
  line-height: 1.7;
}

.hero-bottom {
  margin-top: auto;
  padding-top: 32px;
  display: flex;
  align-items: center;
  gap: 8px;
  color: rgba(228, 240, 233, 0.52);
  font-size: 11px;
  letter-spacing: 0.02em;
}

.pulse {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #e9c787;
  box-shadow: 0 0 0 4px rgba(233, 199, 135, 0.15);
}

.hero-bottom-sep {
  opacity: 0.4;
}

.form-side {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 44px 48px;
  background: #fff;
}

.form-wrap {
  width: 100%;
  max-width: 355px;
}

.form-top-mark {
  color: var(--brand);
  font-size: 11px;
  font-weight: 800;
  letter-spacing: 0.16em;
  margin-bottom: 10px;
}

.form-wrap h2 {
  font-size: 30px;
  margin: 0 0 8px;
  font-weight: 800;
  letter-spacing: -0.025em;
  color: var(--ink);
}

.form-sub {
  color: var(--muted);
  line-height: 1.7;
  font-size: 13.5px;
  margin-bottom: 28px;
}

.field-label {
  display: block;
  font-size: 12.5px;
  color: var(--ink-soft);
  font-weight: 650;
  margin-bottom: 7px;
}

.field-label.second {
  margin-top: 17px;
}

.login-form :deep(.el-input__wrapper) {
  border-radius: 12px;
  box-shadow: 0 0 0 1px var(--line) inset;
  padding: 3px 14px;
  background: #fbfcfa;
  transition: all 0.2s ease;
}

.login-form :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1.5px var(--brand) inset, 0 0 0 4px rgba(23, 107, 87, 0.07);
  background: #fff;
}

.login-form :deep(.el-input__inner) {
  height: 42px;
  color: var(--ink);
}

.login-error {
  margin: 11px 2px 0;
  font-size: 12.5px;
  color: var(--red);
  background: var(--red-soft);
  padding: 8px 11px;
  border-radius: 9px;
}

.submit-btn {
  width: 100%;
  height: 48px;
  margin-top: 22px;
  border-radius: 12px;
  font-size: 14.5px;
  font-weight: 700;
  letter-spacing: 0.02em;
  background: linear-gradient(135deg, #176b57, #125746);
  border: none;
  box-shadow: 0 11px 24px rgba(18, 87, 70, 0.24);
}

.submit-btn:hover {
  background: linear-gradient(135deg, #1d7a64, #176b57);
  transform: translateY(-1px);
}

.arrow-icon {
  margin-left: 7px;
}

.demo-box {
  margin-top: 30px;
  background: #f6f9f5;
  border: 1px solid #e6ede5;
  border-radius: 15px;
  padding: 15px 15px 13px;
}

.demo-head {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 12.5px;
  font-weight: 700;
  color: var(--ink-soft);
  margin-bottom: 11px;
}

.demo-head small {
  margin-left: auto;
  color: #91a197;
  font-weight: 500;
  font-size: 10.5px;
}

.demo-groups {
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.demo-group {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.demo-role {
  font-size: 10.5px;
  color: #85968c;
  width: 39px;
  flex-shrink: 0;
  padding-top: 4px;
}

.demo-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
}

.demo-chip {
  border: 1px solid #dbe6dd;
  background: #fff;
  border-radius: 7px;
  padding: 3px 7px;
  font-size: 10.5px;
  color: #40584d;
  cursor: pointer;
  transition: all 0.15s ease;
  line-height: 1.5;
}

.demo-chip code {
  font-family: "SFMono-Regular", Consolas, monospace;
  font-size: 9.5px;
  color: #87998e;
  margin-left: 2px;
}

.demo-chip:hover,
.demo-chip.chosen {
  border-color: #9fc6b7;
  background: #e9f4ef;
  color: var(--brand-dark);
}

.demo-tip {
  margin: 11px 0 0;
  padding-top: 9px;
  border-top: 1px dashed #dce7de;
  font-size: 10.5px;
  line-height: 1.65;
  color: #86978e;
}

.demo-tip code {
  font-family: "SFMono-Regular", Consolas, monospace;
  font-size: 10px;
  color: #5e786b;
}

@media (max-width: 920px) {
  .login-page {
    padding: 16px;
    align-items: start;
  }
  .login-card {
    grid-template-columns: 1fr;
    min-height: auto;
    border-radius: 22px;
  }
  .hero {
    padding: 28px 26px 26px;
    min-height: 270px;
  }
  .hero-top {
    margin-bottom: 28px;
  }
  .hero-copy h1 {
    font-size: 28px;
  }
  .hero-desc {
    margin-bottom: 0;
  }
  .feature-list,
  .hero-bottom {
    display: none;
  }
  .form-side {
    padding: 30px 26px 34px;
  }
}
</style>
