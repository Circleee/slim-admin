<script setup lang="ts">
import { watch } from 'vue'
import { useRoute } from 'vue-router'
import {
  closeAllDialogs,
  closeDialog,
  dialogStack,
  removeDialogEntry,
  type DialogContentExposed,
  type InternalDialogEntry
} from './index'

const route = useRoute()
const contentRefs = new Map<number, DialogContentExposed | null>()

function setContentRef(id: number, el: unknown) {
  if (el) {
    contentRefs.set(id, el as DialogContentExposed)
  } else {
    contentRefs.delete(id)
  }
}

function handleCancel(entry: InternalDialogEntry) {
  if (entry.confirmLoading) return
  if (!entry.settled) {
    entry.settled = true
    entry.options.onCancel?.()
    entry.resolvePromise(undefined)
  }
  entry.visible = false
}

async function handleConfirm(entry: InternalDialogEntry) {
  if (entry.confirmLoading) return
  const instance = contentRefs.get(entry.id) ?? null
  const close = (result?: unknown) => closeDialog(entry.id, result)

  entry.confirmLoading = true
  try {
    if (typeof entry.options.onConfirm === 'function') {
      const ret = await entry.options.onConfirm(instance, close)
      if (entry.visible && ret !== false) {
        close(ret)
      }
    } else if (typeof instance?.submit === 'function') {
      const ret = await instance.submit()
      if (entry.visible && ret !== false) {
        close(ret)
      }
    } else {
      close(true)
    }
  } catch {
    // 业务校验或接口异常由调用方提示，弹窗保持打开等待修正
  } finally {
    entry.confirmLoading = false
  }
}

function handleClosed(id: number) {
  contentRefs.delete(id)
  removeDialogEntry(id)
}

// 切换页面路由时自动关闭残余弹窗，避免浏览器后退导致弹窗悬空在新页面上
watch(
  () => route.path,
  () => {
    if (dialogStack.value.length > 0) {
      closeAllDialogs()
    }
  }
)
</script>

<template>
  <el-dialog
    v-for="entry in dialogStack"
    :key="entry.id"
    v-model="entry.visible"
    :title="entry.options.title"
    :width="entry.options.width"
    :top="entry.options.top"
    :draggable="entry.options.draggable"
    :close-on-click-modal="entry.options.closeOnClickModal"
    :close-on-press-escape="entry.options.closeOnPressEscape"
    :show-close="entry.options.showClose"
    append-to-body
    destroy-on-close
    @closed="handleClosed(entry.id)"
  >
    <component
      :is="entry.options.component"
      :ref="(el: unknown) => setContentRef(entry.id, el)"
      v-bind="entry.options.props"
      @close="(val?: unknown) => closeDialog(entry.id, val)"
      @confirm="(val?: unknown) => closeDialog(entry.id, val)"
    />

    <template v-if="!entry.options.hideFooter" #footer>
      <el-button :disabled="entry.confirmLoading" @click="handleCancel(entry)">
        {{ entry.options.cancelText }}
      </el-button>
      <el-button
        :type="entry.options.confirmType"
        :loading="entry.confirmLoading"
        @click="handleConfirm(entry)"
      >
        {{ entry.options.confirmText }}
      </el-button>
    </template>
  </el-dialog>
</template>
