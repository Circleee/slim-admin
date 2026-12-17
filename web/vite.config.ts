import { defineConfig, type Plugin } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'

const BUILD_VERSION = String(Date.now())

function emitBuildVersionPlugin(version: string): Plugin {
  return {
    name: 'slim-emit-build-version',
    apply: 'build',
    generateBundle() {
      this.emitFile({
        type: 'asset',
        fileName: 'version.json',
        source: JSON.stringify({ version, builtAt: new Date().toISOString() }, null, 2)
      })
    }
  }
}

export default defineConfig({
  plugins: [vue(), emitBuildVersionPlugin(BUILD_VERSION)],
  define: {
    __APP_BUILD_TIME__: JSON.stringify(BUILD_VERSION)
  },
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
  },
  build: {
    rollupOptions: {
      output: {
        manualChunks(id) {
          const norm = id.replace(/\\/g, '/')
          if (!norm.includes('/node_modules/')) return undefined
          if (norm.includes('/node_modules/@element-plus/icons-vue/')) return 'element-icons'
          if (norm.includes('/node_modules/element-plus/') || norm.includes('/node_modules/@element-plus/')) {
            return 'element-plus'
          }
          if (
            norm.includes('/node_modules/vue/') ||
            norm.includes('/node_modules/@vue/') ||
            norm.includes('/node_modules/vue-router/') ||
            norm.includes('/node_modules/pinia/')
          ) {
            return 'vue-vendor'
          }
          return undefined
        }
      }
    }
  }
})
