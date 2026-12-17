<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import en from 'element-plus/es/locale/lang/en'
import SlimDialogHost from '@/components/common/SlimDialog/SlimDialogHost.vue'
import RouteProgressBar from '@/layout/components/RouteProgressBar.vue'
import { useThemeStore } from '@/stores/theme'

useThemeStore()
const { locale } = useI18n()
const elLocale = computed(() => (locale.value === 'en-US' ? en : zhCn))
</script>

<template>
  <el-config-provider :locale="elLocale">
    <RouteProgressBar />
    <router-view />
    <SlimDialogHost />
  </el-config-provider>
</template>
