<script setup lang="ts">
import { nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type InputInstance } from 'element-plus'
import { Lock, Right, User, WarningFilled } from '@element-plus/icons-vue'
import {
  fetchExternalAuthorizeUrlApi,
  fetchExternalAuthProvidersApi,
  type ExternalAuthProviderMeta
} from '@/api/system'
import { useUserStore } from '@/stores/user'
import type { LoginVisualMode } from '../loginTheme'

withDefaults(
  defineProps<{
    visualMode?: LoginVisualMode
  }>(),
  {
    visualMode: 'isometric'
  }
)

const REMEMBER_KEY = 'slim-admin-remember-username'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const submitting = ref(false)
const externalLoadingCode = ref('')
const externalProviders = ref<ExternalAuthProviderMeta[]>([])
const errorText = ref('')
const rememberUsername = ref(true)
const capsLockOn = ref(false)

const usernameInputRef = ref<InputInstance | null>(null)
const passwordInputRef = ref<InputInstance | null>(null)

const form = reactive({
  username: '',
  password: ''
})

function resolveSafeRedirect(raw: unknown): string {
  if (typeof raw !== 'string') return '/home'
  const clean = raw.trim()
  if (!clean.startsWith('/') || clean.startsWith('//') || clean.startsWith('/login')) {
    return '/home'
  }
  return clean
}

onMounted(async () => {
  let hasSavedUser = false
  try {
    const saved = localStorage.getItem(REMEMBER_KEY)
    if (saved) {
      form.username = saved
      rememberUsername.value = true
      hasSavedUser = true
    }
  } catch {
    // ignore storage errors
  }

  // 加载已启用的外部身份认证方式（如 SSO / OAuth2 / 企微 / 钉钉 / LDAP）
  fetchExternalAuthProvidersApi()
    .then((list) => {
      externalProviders.value = list
    })
    .catch(() => {
      externalProviders.value = []
    })

  // 处理第三方认证回调（如 ?provider=sso&ticket=xxx 或 ?provider=oauth2&code=xxx）
  const qProvider = typeof route.query.provider === 'string' ? route.query.provider.trim() : ''
  const qCode = typeof route.query.code === 'string' ? route.query.code.trim() : ''
  const qTicket = typeof route.query.ticket === 'string' ? route.query.ticket.trim() : ''
  const qState = typeof route.query.state === 'string' ? route.query.state.trim() : ''
  if (qProvider && (qCode || qTicket)) {
    await completeExternalLogin(qProvider, {
      code: qCode || undefined,
      ticket: qTicket || undefined,
      state: qState || undefined
    })
    return
  }

  // 仅在桌面宽屏自动聚焦，避免移动端首屏顶起软键盘
  if (typeof window !== 'undefined' && window.innerWidth > 960) {
    nextTick(() => {
      if (hasSavedUser) {
        passwordInputRef.value?.focus()
      } else {
        usernameInputRef.value?.focus()
      }
    })
  }
})

watch(
  () => [form.username, form.password],
  () => {
    if (errorText.value) {
      errorText.value = ''
    }
  }
)

function handleCapsLock(event: Event) {
  if (event instanceof KeyboardEvent) {
    capsLockOn.value = event.getModifierState('CapsLock')
  }
}

function handleUsernameEnter(event: Event) {
  if (!form.password.trim()) {
    event.preventDefault()
    passwordInputRef.value?.focus()
  }
}

function handleForgotPassword() {
  ElMessage.info('请联系系统管理员重置登录密码')
}

async function completeExternalLogin(
  providerCode: string,
  payload: { code?: string; ticket?: string; state?: string; redirectUri?: string }
) {
  submitting.value = true
  externalLoadingCode.value = providerCode
  errorText.value = ''
  try {
    const res = await userStore.loginExternal(providerCode, payload)
    ElMessage.success(`欢迎回来，${res.realName}`)
    router.replace(resolveSafeRedirect(route.query.redirect))
  } catch (err: unknown) {
    errorText.value = err instanceof Error && err.message.trim() ? err.message : '第三方身份认证失败'
  } finally {
    submitting.value = false
    externalLoadingCode.value = ''
  }
}

async function handleExternalProvider(provider: ExternalAuthProviderMeta) {
  if (submitting.value) return
  if (provider.hasAuthorizeUrl) {
    externalLoadingCode.value = provider.code
    try {
      const callbackUrl = `${window.location.origin}${window.location.pathname}#/login?provider=${encodeURIComponent(provider.code)}`
      const authorizeUrl = await fetchExternalAuthorizeUrlApi(provider.code, callbackUrl)
      if (!authorizeUrl) {
        ElMessage.warning(`认证方式「${provider.name}」尚未配置授权跳转地址`)
        return
      }
      window.location.href = authorizeUrl
    } catch (err: unknown) {
      errorText.value = err instanceof Error ? err.message : '获取授权地址失败'
    } finally {
      externalLoadingCode.value = ''
    }
    return
  }

  try {
    const { value } = await ElMessageBox.prompt(`请输入「${provider.name}」签发的登录票据`, provider.name, {
      confirmButtonText: '验证并登录',
      cancelButtonText: '取消',
      inputPlaceholder: '请输入 SSO 票据 / 令牌'
    })
    const ticket = value.trim()
    if (!ticket) return
    await completeExternalLogin(provider.code, { ticket })
  } catch {
    // user cancelled
  }
}

async function handleLogin() {
  if (submitting.value) return
  errorText.value = ''
  const username = form.username.trim()
  if (!username) {
    errorText.value = '请输入登录账号'
    usernameInputRef.value?.focus()
    return
  }
  if (!form.password.trim()) {
    errorText.value = '请输入登录密码'
    passwordInputRef.value?.focus()
    return
  }
  submitting.value = true
  try {
    const res = await userStore.login(username, form.password)
    try {
      if (rememberUsername.value) {
        localStorage.setItem(REMEMBER_KEY, username)
      } else {
        localStorage.removeItem(REMEMBER_KEY)
      }
    } catch {
      // ignore storage errors
    }
    ElMessage.success(`欢迎回来，${res.realName}`)
    router.replace(resolveSafeRedirect(route.query.redirect))
  } catch (err: unknown) {
    errorText.value = err instanceof Error && err.message.trim() ? err.message : '登录失败，请检查账号或密码'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <section class="auth-panel" :class="{ 'is-editorial': visualMode === 'editorial' }">
    <div class="auth-frame">
      <div class="auth-card">
        <div class="auth-head">
          <h1 class="auth-title">系统登录</h1>
          <p class="auth-subtitle">
            {{ visualMode === 'editorial' ? '企业统一身份认证入口' : '请使用您的企业账号登录工作台' }}
          </p>
        </div>

        <el-form class="auth-form" label-position="top" @submit.prevent="handleLogin">
          <el-form-item label="账号">
            <el-input
              ref="usernameInputRef"
              v-model="form.username"
              name="username"
              clearable
              :disabled="submitting"
              autocomplete="username"
              spellcheck="false"
              autocorrect="off"
              autocapitalize="none"
              enterkeyhint="next"
              placeholder="请输入登录账号"
              @keydown.enter="handleUsernameEnter"
            >
              <template #prefix>
                <el-icon class="input-icon"><User /></el-icon>
              </template>
            </el-input>
          </el-form-item>

          <el-form-item label="密码">
            <el-input
              ref="passwordInputRef"
              v-model="form.password"
              name="password"
              type="password"
              show-password
              :disabled="submitting"
              autocomplete="current-password"
              enterkeyhint="done"
              placeholder="请输入登录密码"
              @keydown="handleCapsLock"
              @keyup="handleCapsLock"
              @blur="capsLockOn = false"
            >
              <template #prefix>
                <el-icon class="input-icon"><Lock /></el-icon>
              </template>
            </el-input>
          </el-form-item>

          <transition name="err-fade">
            <div v-if="capsLockOn" class="caps-hint" role="status">
              <el-icon class="caps-icon"><WarningFilled /></el-icon>
              <span>大写锁定已开启</span>
            </div>
          </transition>

          <div class="form-extra">
            <el-checkbox v-model="rememberUsername" :disabled="submitting" class="remember-check">
              记住账号
            </el-checkbox>
            <button type="button" class="forgot-btn" @click="handleForgotPassword">忘记密码？</button>
          </div>

          <transition name="err-fade">
            <div v-if="errorText" class="err-banner" role="alert">
              <el-icon class="err-icon"><WarningFilled /></el-icon>
              <span>{{ errorText }}</span>
            </div>
          </transition>

          <el-button type="primary" native-type="submit" class="submit-btn" :loading="submitting">
            <span class="btn-content">
              <span>{{ submitting ? '登录中...' : '登录' }}</span>
              <el-icon v-if="!submitting" class="btn-arrow"><Right /></el-icon>
            </span>
          </el-button>

          <div v-if="externalProviders.length > 0" class="external-auth">
            <div class="external-divider"><span>其他登录方式</span></div>
            <div class="external-list">
              <button
                v-for="p in externalProviders"
                :key="p.code"
                type="button"
                class="external-btn"
                :disabled="submitting"
                @click="handleExternalProvider(p)"
              >
                <el-icon v-if="p.icon"><component :is="p.icon" /></el-icon>
                <span>{{ externalLoadingCode === p.code ? '认证中...' : p.name }}</span>
              </button>
            </div>
          </div>
        </el-form>
      </div>
    </div>
  </section>
</template>

<style lang="scss" scoped>
.auth-panel {
  width: 100%;
  display: flex;
  justify-content: flex-end;
  animation: cardIn 0.72s cubic-bezier(0.22, 1, 0.36, 1) 0.08s both;
}

.auth-frame {
  position: relative;
  width: 100%;
  padding: 9px;
  border-radius: var(--lg-frame-radius);
  background: linear-gradient(155deg, rgba(255, 255, 255, 0.28) 0%, rgba(255, 255, 255, 0.09) 100%);
  border: 1px solid rgba(255, 255, 255, 0.28);
  backdrop-filter: blur(14px);
  -webkit-backdrop-filter: blur(14px);
  box-shadow:
    0 32px 72px -16px var(--lg-frame-shadow-strong),
    0 12px 28px -8px var(--lg-frame-shadow-soft);
}

.auth-card {
  --el-color-primary: var(--lg-primary);
  position: relative;
  width: 100%;
  padding: 40px 40px 36px;
  border-radius: var(--lg-card-radius);
  background: var(--lg-card-surface);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.9);
  overflow: hidden;
  transition: background-color 0.25s ease;

  &::before {
    content: '';
    position: absolute;
    top: 0;
    left: 40px;
    right: 40px;
    height: 3px;
    border-radius: 0 0 4px 4px;
    background: var(--lg-card-top-bar);
  }
}

.auth-head {
  margin-bottom: 24px;
}

.auth-title {
  margin: 0;
  font-size: 26px;
  font-weight: 700;
  color: #0f172a;
  letter-spacing: 0.01em;
}

.auth-subtitle {
  margin: 6px 0 0;
  font-size: 13.5px;
  color: #64748b;
}

.auth-form :deep(.el-form-item) {
  margin-bottom: 20px;
}

.auth-form :deep(.el-form-item__label) {
  font-size: 13.5px;
  font-weight: 600;
  color: #334155;
  padding-bottom: 6px;
  line-height: 1.4;
}

.auth-form :deep(.el-input__wrapper) {
  height: 46px;
  padding: 0 14px;
  background-color: var(--lg-input-bg);
  border-radius: var(--lg-control-radius) !important;
  box-shadow: 0 0 0 1px var(--lg-input-border) inset !important;
  transition:
    background-color 0.2s ease,
    box-shadow 0.2s ease;

  &:hover {
    background-color: var(--lg-input-bg-hover);
    box-shadow: 0 0 0 1px var(--lg-input-border-hover) inset !important;
  }

  &.is-focus {
    background-color: #ffffff;
    box-shadow:
      0 0 0 1.5px var(--lg-primary) inset,
      0 0 0 4px var(--lg-primary-ring) !important;

    .input-icon {
      color: var(--lg-primary);
    }
  }
}

.input-icon {
  font-size: 16px;
  color: #94a3b8;
  transition: color 0.2s ease;
}

.auth-form :deep(.el-input__inner) {
  font-size: 14.5px;
  color: #0f172a;

  &::placeholder {
    color: #94a3b8;
  }
}

.caps-hint {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin: -10px 0 12px;
  font-size: 12.5px;
  color: #b45309;
}

.caps-icon {
  font-size: 14px;
  color: #d97706;
}

.form-extra {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: -4px 0 20px;
}

.remember-check :deep(.el-checkbox__label) {
  font-size: 13.5px;
  color: #475569;
}

.forgot-btn {
  border: 0;
  min-height: 26px;
  padding: 4px 6px;
  background: transparent;
  color: var(--lg-primary);
  font-family: var(--fa-font-sans);
  font-size: 13.5px;
  font-weight: 500;
  cursor: pointer;
  transition: opacity 0.16s ease;

  &:hover {
    opacity: 0.78;
    text-decoration: underline;
    text-underline-offset: 3px;
  }

  &:focus-visible {
    outline: 2px solid var(--lg-primary);
    outline-offset: 2px;
    border-radius: 3px;
  }
}

.err-banner {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 16px;
  padding: 10px 12px;
  border-radius: 9px;
  background: #fff1f2;
  border: 1px solid #fecdd3;
  color: #be123c;
  font-size: 13px;
  line-height: 1.45;
}

.err-icon {
  flex-shrink: 0;
  font-size: 15px;
  color: #e11d48;
}

.submit-btn {
  position: relative;
  width: 100%;
  height: 48px;
  margin-top: 2px;
  border: none;
  border-radius: var(--lg-control-radius);
  font-size: 15.5px;
  font-weight: 600;
  letter-spacing: 0.16em;
  background: var(--lg-btn-gradient);
  box-shadow:
    0 12px 26px -6px var(--lg-btn-shadow),
    inset 0 1px 0 rgba(255, 255, 255, 0.28);
  overflow: hidden;
  transition:
    transform 0.18s ease,
    box-shadow 0.2s ease,
    filter 0.2s ease;

  &::after {
    content: '';
    position: absolute;
    top: 0;
    left: -120%;
    width: 52%;
    height: 100%;
    background: linear-gradient(90deg, transparent, rgba(255, 255, 255, 0.3), transparent);
    transform: skewX(-20deg);
    transition: left 0.55s ease;
  }

  &:hover,
  &:focus-visible {
    background: var(--lg-btn-gradient);
    transform: translateY(-1px);
    box-shadow:
      0 16px 32px -6px var(--lg-btn-shadow-hover),
      inset 0 1px 0 rgba(255, 255, 255, 0.35);
    filter: brightness(1.04);
  }

  &:hover::after {
    left: 145%;
  }

  &:hover .btn-arrow {
    transform: translateX(3px);
  }

  &:active {
    transform: translateY(0);
  }
}

.btn-content {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
}

.btn-arrow {
  font-size: 16px;
  transition: transform 0.2s ease;
}

.external-auth {
  margin-top: 20px;
}

.external-divider {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
  color: #64748b;
  font-size: 12px;

  &::before,
  &::after {
    content: '';
    flex: 1;
    height: 1px;
    background: #e2e8f0;
  }
}

.external-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.external-btn {
  flex: 1 1 130px;
  height: 36px;
  padding: 0 12px;
  border-radius: var(--lg-control-radius);
  border: 1px solid #cbd5e1;
  background: #f8fafc;
  color: #334155;
  font-family: var(--fa-font-sans);
  font-size: 13px;
  font-weight: 500;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  cursor: pointer;
  transition:
    border-color 0.16s ease,
    color 0.16s ease,
    background-color 0.16s ease;

  &:hover:not(:disabled) {
    border-color: var(--lg-primary);
    color: var(--lg-primary);
    background: #ffffff;
  }

  &:disabled {
    opacity: 0.6;
    cursor: not-allowed;
  }
}

/* ==========================================
   建筑光影大字排印模式登录卡（克制锐利纯白卡）
   ========================================== */
.auth-panel.is-editorial {
  .auth-frame {
    padding: 0;
    border-radius: 6px;
    background: transparent;
    border: 0;
    backdrop-filter: none;
    -webkit-backdrop-filter: none;
    box-shadow: none;
  }

  .auth-card {
    --el-color-primary: var(--ed-cta);
    padding: 46px 42px 40px;
    border-radius: 6px;
    background: #ffffff;
    box-shadow:
      0 40px 80px -24px rgba(5, 12, 24, 0.56),
      0 14px 32px -12px rgba(5, 12, 24, 0.32);

    &::before {
      display: none;
    }
  }

  .auth-head {
    margin-bottom: 28px;
  }

  .auth-title {
    letter-spacing: 0.02em;
  }

  .auth-form :deep(.el-input__wrapper) {
    height: 46px;
    border-radius: 4px !important;
    background-color: #f8fafc;
    box-shadow: 0 0 0 1px #d5dde7 inset !important;

    &:hover {
      background-color: #ffffff;
      box-shadow: 0 0 0 1px #94a3b8 inset !important;
    }

    &.is-focus {
      background-color: #ffffff;
      box-shadow:
        0 0 0 1.5px var(--ed-cta) inset,
        0 0 0 3px var(--ed-focus-ring) !important;

      .input-icon {
        color: var(--ed-cta);
      }
    }
  }

  .remember-check :deep(.el-checkbox__inner) {
    border-radius: 3px;
  }

  .forgot-btn {
    color: var(--ed-accent);
  }

  .err-banner {
    border-radius: 4px;
  }

  .submit-btn {
    height: 48px;
    border-radius: 4px;
    background: var(--ed-cta);
    letter-spacing: 0.2em;
    box-shadow: 0 12px 24px -10px rgba(15, 23, 42, 0.45);

    &::after {
      display: none;
    }

    &:hover,
    &:focus-visible {
      background: var(--ed-cta-hover);
      filter: none;
      transform: translateY(-1px);
      box-shadow: 0 16px 28px -10px rgba(15, 23, 42, 0.52);
    }
  }
}

.err-fade-enter-active,
.err-fade-leave-active {
  transition:
    opacity 0.2s ease,
    transform 0.2s ease;
}

.err-fade-enter-from,
.err-fade-leave-to {
  opacity: 0;
  transform: translateY(-4px);
}

@keyframes cardIn {
  from {
    opacity: 0;
    transform: translateY(18px) scale(0.985);
  }
  to {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}

@media (max-height: 780px) {
  .auth-card {
    padding: 34px 36px 30px;
  }

  .auth-panel.is-editorial .auth-card {
    padding: 36px 36px 32px;
  }

  .auth-head {
    margin-bottom: 20px;
  }

  .auth-form :deep(.el-form-item) {
    margin-bottom: 16px;
  }

  .form-extra {
    margin: -4px 0 16px;
  }
}

@media (max-height: 660px) {
  .auth-frame {
    padding: 7px;
  }

  .auth-card,
  .auth-panel.is-editorial .auth-card {
    padding: 26px 32px 24px;
  }

  .auth-head {
    margin-bottom: 16px;
  }

  .auth-title {
    font-size: 22px;
  }

  .auth-form :deep(.el-form-item) {
    margin-bottom: 14px;
  }

  .auth-form :deep(.el-input__wrapper) {
    height: 41px;
  }

  .form-extra {
    margin: -2px 0 14px;
  }

  .submit-btn {
    height: 43px;
  }
}

@media (max-width: 960px) {
  .auth-panel {
    max-width: 430px;
    justify-content: center;
  }

  .auth-card,
  .auth-panel.is-editorial .auth-card {
    padding: 32px 26px 28px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .auth-panel {
    animation: none !important;
  }
}
</style>
