<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()
const loading = ref(false)
const form = reactive({ username: 'admin', password: '' })

async function submit() {
  loading.value = true
  try {
    await userStore.login(form)
    ElMessage.success('登录成功')
    router.push('/home')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <el-form :model="form" label-position="top" @submit.prevent="submit">
    <el-form-item label="账号">
      <el-input v-model="form.username" placeholder="请输入账号" />
    </el-form-item>
    <el-form-item label="密码">
      <el-input v-model="form.password" type="password" show-password placeholder="请输入密码" />
    </el-form-item>
    <el-button type="primary" :loading="loading" style="width: 100%" @click="submit">登录</el-button>
  </el-form>
</template>
