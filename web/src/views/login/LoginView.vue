<script setup lang="ts">
import LoginBasicForm from './components/LoginBasicForm.vue'
</script>

<template>
  <div class="login-shell">
    <el-card class="login-card" shadow="always">
      <h2>SlimAdmin</h2>
      <LoginBasicForm />
    </el-card>
  </div>
</template>

<style scoped>
.login-shell {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #f1f5f9;
}
.login-card {
  width: 380px;
}
</style>
