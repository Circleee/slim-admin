<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, type UploadRequestOptions } from 'element-plus'
import { changePasswordApi, updateProfileApi, uploadAvatarApi } from '@/api/system'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()
const savingProfile = ref(false)
const savingPwd = ref(false)
const uploadingAvatar = ref(false)

async function handleAvatarUpload(opt: UploadRequestOptions) {
  uploadingAvatar.value = true
  try {
    await uploadAvatarApi(opt.file)
    await userStore.refreshAccess()
    ElMessage.success('头像已更新')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '头像上传失败')
  } finally {
    uploadingAvatar.value = false
  }
}

const profileForm = reactive({
  realName: '',
  phone: '',
  email: '',
  gender: '1',
  remark: ''
})

const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

function syncFromStore() {
  const u = userStore.userInfo
  if (!u) return
  profileForm.realName = u.realName || ''
  profileForm.phone = u.phone || ''
  profileForm.email = u.email || ''
  profileForm.gender = u.gender || '1'
  profileForm.remark = u.remark || ''
}

async function submitProfile() {
  if (!profileForm.realName.trim()) {
    ElMessage.warning('姓名不能为空')
    return
  }
  savingProfile.value = true
  try {
    await updateProfileApi({ ...profileForm })
    await userStore.refreshAccess()
    syncFromStore()
    ElMessage.success('个人资料已保存')
  } catch (err: unknown) {
    ElMessage.error(err instanceof Error ? err.message : '保存失败')
  } finally {
    savingProfile.value = false
  }
}

async function submitPassword() {
  if (!pwdForm.oldPassword || !pwdForm.newPassword) {
    ElMessage.warning('请填写原密码与新密码')
    return
  }
  if (pwdForm.newPassword !== pwdForm.confirmPassword) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }
  savingPwd.value = true
  try {
    await changePasswordApi(pwdForm.oldPassword, pwdForm.newPassword)
    pwdForm.oldPassword = ''
    pwdForm.newPassword = ''
    pwdForm.confirmPassword = ''
    ElMessage.success('密码修改成功，请使用新密码重新登录')
    await userStore.logout()
    router.replace('/login')
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : '修改密码失败'
    if (msg) ElMessage.error(msg)
  } finally {
    savingPwd.value = false
  }
}

onMounted(async () => {
  await userStore.refreshAccess()
  syncFromStore()
})
</script>

<template>
  <div class="profile-grid">
    <!-- 左侧个人名片 + 基本资料编辑 -->
    <div class="slim-card panel">
      <div class="profile-banner">
        <el-upload
          :show-file-list="false"
          accept="image/png,image/jpeg,image/gif,image/webp"
          :http-request="handleAvatarUpload"
        >
          <div class="avatar-upload-box" title="点击更换头像">
            <img
              v-if="userStore.userInfo?.avatar"
              :src="userStore.userInfo.avatar"
              class="big-avatar-img"
              alt="avatar"
            />
            <div v-else class="big-avatar">{{ (userStore.userInfo?.realName || '管').slice(0, 1) }}</div>
            <span class="avatar-mask">{{ uploadingAvatar ? '上传中' : '更换' }}</span>
          </div>
        </el-upload>
        <div>
          <h2 class="slim-display-title">{{ userStore.userInfo?.realName || '管理员' }}</h2>
          <div class="sub-line slim-mono">
            {{ userStore.userInfo?.username }} · {{ userStore.userInfo?.orgName || '未分配机构' }}
          </div>
          <div class="role-row">
            <el-tag v-for="r in userStore.roles" :key="r" size="small" effect="light">{{ r }}</el-tag>
          </div>
        </div>
      </div>

      <el-divider />

      <h3 class="sec-title">基本资料编辑</h3>
      <el-form label-position="top" class="form-grid">
        <el-form-item label="姓名" required>
          <el-input v-model="profileForm.realName" placeholder="请输入姓名" />
        </el-form-item>
        <el-form-item label="性别">
          <el-radio-group v-model="profileForm.gender">
            <el-radio value="1">男</el-radio>
            <el-radio value="2">女</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="profileForm.phone" placeholder="请输入手机号" />
        </el-form-item>
        <el-form-item label="电子邮箱">
          <el-input v-model="profileForm.email" placeholder="请输入邮箱" />
        </el-form-item>
        <el-form-item label="个人备注" class="full">
          <el-input v-model="profileForm.remark" type="textarea" :rows="3" placeholder="选填" />
        </el-form-item>
      </el-form>
      <div class="form-foot">
        <el-button type="primary" :loading="savingProfile" @click="submitProfile">保存</el-button>
      </div>
    </div>

    <!-- 右侧安全设置：修改密码 -->
    <div class="slim-card panel">
      <h3 class="sec-title">修改登录密码</h3>
      <p class="sec-desc">建议定期更新登录密码以保障账号安全。</p>
      <el-form label-position="top">
        <el-form-item label="原密码" required>
          <el-input
            v-model="pwdForm.oldPassword"
            type="password"
            show-password
            placeholder="请输入当前密码"
          />
        </el-form-item>
        <el-form-item label="新密码" required>
          <el-input v-model="pwdForm.newPassword" type="password" show-password placeholder="请输入新密码" />
        </el-form-item>
        <el-form-item label="确认新密码" required>
          <el-input
            v-model="pwdForm.confirmPassword"
            type="password"
            show-password
            placeholder="请再次输入新密码"
          />
        </el-form-item>
        <el-button type="primary" :loading="savingPwd" @click="submitPassword">保存</el-button>
      </el-form>
    </div>
  </div>
</template>

<style lang="scss" scoped>
.profile-grid {
  width: 100%;
  display: grid;
  grid-template-columns: 1.5fr 1fr;
  gap: 18px;
}
.panel {
  padding: 24px 28px;
}
.profile-banner {
  display: flex;
  align-items: center;
  gap: 16px;
}
.avatar-upload-box {
  position: relative;
  width: 60px;
  height: 60px;
  border-radius: 50%;
  overflow: hidden;
  cursor: pointer;
  flex-shrink: 0;
}
.big-avatar-img {
  width: 60px;
  height: 60px;
  object-fit: cover;
  display: block;
}
.avatar-mask {
  position: absolute;
  inset: 0;
  background: rgba(15, 23, 42, 0.55);
  color: #fff;
  font-size: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  opacity: 0;
  transition: opacity 0.15s;
}
.avatar-upload-box:hover .avatar-mask {
  opacity: 1;
}
.big-avatar {
  width: 60px;
  height: 60px;
  border-radius: 50%;
  background: var(--slim-primary);
  color: #fff;
  font-size: 22px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.profile-banner h2 {
  margin: 0 0 4px;
  font-size: 18px;
}
.sub-line {
  font-size: 12px;
  color: var(--slim-text-muted);
  margin-bottom: 6px;
}
.role-row {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
.sec-title {
  margin: 0 0 12px;
  font-size: 14px;
  font-weight: 600;
}
.sec-desc {
  margin: -6px 0 14px;
  font-size: 12px;
  color: var(--slim-text-muted);
}
.form-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 0 14px;
}
.form-grid .full {
  grid-column: span 2;
}
.form-foot {
  margin-top: 6px;
}
@media (max-width: 900px) {
  .profile-grid {
    grid-template-columns: 1fr;
  }
}
</style>
