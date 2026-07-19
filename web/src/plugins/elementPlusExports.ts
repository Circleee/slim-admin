/**
 * Element Plus 精简导出表（供 Vite 将 `from 'element-plus'` 重定向至组件子路径）。
 *
 * 原因：element-plus@2.14 的根目录入口 `es/index.mjs` 在顶层执行 `defaults.mjs` 的
 * `makeInstaller([...全量组件])`，只要任意文件从 `'element-plus'` 导入 `ElMessage`
 * 就会导致 Rollup 无法 tree-shake 未使用的重型组件（TableV2/Calendar/Tour/Cascader 等）。
 * 通过精确子路径导出，业务代码可继续使用标准的 `import { ElMessage } from 'element-plus'`
 *（TypeScript 类型仍来自官方声明），同时打包产物只包含项目实际用到的组件。
 */
export { ElAlert } from 'element-plus/es/components/alert/index'
export { ElButton } from 'element-plus/es/components/button/index'
export { ElCheckbox, ElCheckboxGroup } from 'element-plus/es/components/checkbox/index'
export { ElColorPicker } from 'element-plus/es/components/color-picker/index'
export { ElConfigProvider } from 'element-plus/es/components/config-provider/index'
export { ElDatePicker } from 'element-plus/es/components/date-picker/index'
export { ElDescriptions, ElDescriptionsItem } from 'element-plus/es/components/descriptions/index'
export { ElDialog } from 'element-plus/es/components/dialog/index'
export { ElDivider } from 'element-plus/es/components/divider/index'
export { ElDrawer } from 'element-plus/es/components/drawer/index'
export { ElDropdown, ElDropdownItem, ElDropdownMenu } from 'element-plus/es/components/dropdown/index'
export { ElEmpty } from 'element-plus/es/components/empty/index'
export { ElForm, ElFormItem } from 'element-plus/es/components/form/index'
export { ElIcon } from 'element-plus/es/components/icon/index'
export { ElImage } from 'element-plus/es/components/image/index'
export { ElImageViewer } from 'element-plus/es/components/image-viewer/index'
export { ElInput } from 'element-plus/es/components/input/index'
export { ElInputNumber } from 'element-plus/es/components/input-number/index'
export { ElLoading } from 'element-plus/es/components/loading/index'
export { ElMenu, ElMenuItem, ElSubMenu } from 'element-plus/es/components/menu/index'
export { ElMessage } from 'element-plus/es/components/message/index'
export { ElMessageBox } from 'element-plus/es/components/message-box/index'
export { ElNotification } from 'element-plus/es/components/notification/index'
export { ElPagination } from 'element-plus/es/components/pagination/index'
export { ElPopover } from 'element-plus/es/components/popover/index'
export { ElRadio, ElRadioButton, ElRadioGroup } from 'element-plus/es/components/radio/index'
export { ElOption, ElSelect } from 'element-plus/es/components/select/index'
export { ElSwitch } from 'element-plus/es/components/switch/index'
export { ElTable, ElTableColumn } from 'element-plus/es/components/table/index'
export { ElTabPane, ElTabs } from 'element-plus/es/components/tabs/index'
export { ElTag } from 'element-plus/es/components/tag/index'
export { ElTimeline, ElTimelineItem } from 'element-plus/es/components/timeline/index'
export { ElTooltip } from 'element-plus/es/components/tooltip/index'
export { ElTree } from 'element-plus/es/components/tree/index'
export { ElTreeSelect } from 'element-plus/es/components/tree-select/index'
export { ElUpload } from 'element-plus/es/components/upload/index'
