import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

export default defineConfig({
  plugins: [vue()],
  css: {
    preprocessorOptions: {
      scss: {
        additionalData(source, filename) {
          const norm = filename.replace(/\\/g, '/')
          if (norm.includes('/src/theme/styles/')) {
            return source
          }
          return `@use '@/theme/styles/mixins' as *;\n${source}`
        }
      }
    }
  },
  resolve: {
    alias: [
      { find: '@', replacement: fileURLToPath(new URL('./src', import.meta.url)) },
      {
        find: /^element-plus$/,
        replacement: fileURLToPath(new URL('./src/plugins/elementPlusExports.ts', import.meta.url))
      }
    ]
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:2929',
        changeOrigin: true
      }
    }
  }
})
