<script setup lang="ts">
import { computed, defineAsyncComponent, type Component } from 'vue'
import { useRoute } from 'vue-router'

type HelpSection = 'dict' | 'lstab' | 'dialog' | 'upload' | 'menu' | 'flow' | 'directive' | 'uikit' | 'perm'

const SECTION_COMPONENTS: Record<HelpSection, Component> = {
  dict: defineAsyncComponent(() => import('./components/HelpDictSection.vue')),
  lstab: defineAsyncComponent(() => import('./components/HelpLsTabSection.vue')),
  dialog: defineAsyncComponent(() => import('./components/HelpDialogSection.vue')),
  upload: defineAsyncComponent(() => import('./components/HelpUploadSection.vue')),
  menu: defineAsyncComponent(() => import('./components/HelpMenuSection.vue')),
  directive: defineAsyncComponent(() => import('./components/HelpDirectiveSection.vue')),
  uikit: defineAsyncComponent(() => import('./components/HelpUiKitSection.vue')),
  perm: defineAsyncComponent(() => import('./components/HelpPermSection.vue')),
  flow: defineAsyncComponent(() => import('./components/HelpFlowSection.vue'))
}

const SECTION_META: Record<HelpSection, { title: string; desc: string }> = {
  dict: {
    title: '字典组件（SlimDictSelect / SlimDictTag）',
    desc: '基于平台数据字典（支持静态字典、动态表字典与树形字典）的前后端联动组件，开箱支持平铺/树形表单选择与表格语义标签自动翻译。'
  },
  lstab: {
    title: '低代码列表组件（SlimLsTab）',
    desc: '前后端一体化低代码列表组件，传入列表模型编码即可自动驱动查询栏、快捷筛选、行级数据权限、排序、分页、字典翻译与导出。'
  },
  dialog: {
    title: '自定义选择弹窗组件（SlimDialogPicker）',
    desc: '面向业务表单的数据选择放大镜组件，按「常用组件 → 选择弹窗」中的模型编码驱动单选/多选分页弹窗与编辑态名称自动回显。'
  },
  upload: {
    title: '通用上传与预览组件（SlimUpload）',
    desc: '内置附件列表、拖拽上传、照片墙、头像上传、按钮触发与只读预览模式，自动对接平台文件中心并支持文件名与大小回显。'
  },
  menu: {
    title: '多模块导航菜单组件（SlimMenu）',
    desc: '支持横版与竖版一键切换的通用导航菜单组件，传入菜单模块编码即可按当前用户权限自动渲染多级菜单、动态列表页、内嵌页面与外部链接。'
  },
  flow: {
    title: '审批流组件（SlimFlowDesigner / SlimFlowStartButton / SlimFlowPanel / SlimFlowTimeline）',
    desc: '独立解耦的企业级审批引擎前端组件体系，无需绑定动态表单，任意业务页面一行标签即可嵌入流程设计、一键发起审批、待办处理与进度高亮图。'
  },
  directive: {
    title: '内置指令帮助（v-copy / v-debounce / v-throttle / v-perm）',
    desc: '汇总平台全局注册的全部 Vue 自定义指令，涵盖一键/双击复制、防抖防连点、固定间隔节流与按钮级 RBAC 权限控制，提供在线试测与标准写法速查。'
  },
  uikit: {
    title: '表格工具栏与函数式弹窗（SlimTableToolbar / openDialog）',
    desc: '为普通管理页提供统一的刷新、单表密度切换、列显隐持久化与区域全屏工具栏，并提供零样板代码的函数式弹窗调用引擎。'
  },
  perm: {
    title: '权限控制使用指南（按钮 / 路由 / 接口 / 数据范围）',
    desc: '说明平台按钮指令 v-perm、脚本鉴权、路由守卫、后端接口注解与行级数据范围的标准接入方式。'
  }
}

const route = useRoute()

const activeTab = computed<HelpSection>(() => {
  const sec = route.meta?.helpSection
  if (
    sec === 'lstab' ||
    sec === 'dialog' ||
    sec === 'upload' ||
    sec === 'menu' ||
    sec === 'flow' ||
    sec === 'directive' ||
    sec === 'uikit' ||
    sec === 'perm'
  ) {
    return sec
  }
  return 'dict'
})

const currentMeta = computed(() => SECTION_META[activeTab.value])
const currentSectionComponent = computed(() => SECTION_COMPONENTS[activeTab.value])
</script>

<template>
  <div class="help-page">
    <div class="slim-card help-banner">
      <div>
        <h2 class="help-title">{{ currentMeta.title }}</h2>
        <p class="help-desc">{{ currentMeta.desc }}</p>
      </div>
    </div>

    <component :is="currentSectionComponent" />
  </div>
</template>

<style lang="scss" scoped>
.help-page {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.help-banner {
  padding: 20px 24px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 16px;
}
.help-title {
  margin: 0 0 6px;
  font-size: 19px;
  font-weight: 700;
  color: var(--slim-text-primary);
}
.help-desc {
  margin: 0;
  font-size: 13.5px;
  color: var(--slim-text-secondary);
}
</style>
