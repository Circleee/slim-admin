<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'

const router = useRouter()
const { t } = useI18n()
</script>

<template>
  <div class="slim-card err-page">
    <div class="err-code">404</div>
    <h2 class="err-title">{{ t('error.notFoundTitle') }}</h2>
    <p class="err-desc">{{ t('error.notFoundDesc') }}</p>
    <div class="err-actions">
      <el-button @click="router.back()">{{ t('error.goBack') }}</el-button>
      <el-button type="primary" @click="router.replace('/home')">{{ t('error.backHome') }}</el-button>
    </div>
  </div>
</template>

<style lang="scss" scoped>
.err-page {
  min-height: calc(100vh - 160px);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 40px 24px;
  text-align: center;
}
.err-code {
  font-size: 64px;
  font-weight: 700;
  line-height: 1;
  color: var(--slim-text-muted);
  letter-spacing: 2px;
}
.err-title {
  margin: 16px 0 8px;
  font-size: 20px;
  color: var(--slim-text-primary);
}
.err-desc {
  margin: 0 0 24px;
  font-size: 14px;
  color: var(--slim-text-muted);
  max-width: 440px;
}
.err-actions {
  display: flex;
  gap: 12px;
}
</style>
