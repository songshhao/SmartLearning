/**
 * 文件说明：Vite 构建配置，处理双端输出目录、代理、代码分包和 Vue/Tailwind 插件。
 */

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import tailwindcss from '@tailwindcss/vite'

const proxy = {
  '/api': {
    target: 'http://localhost:8080',
    changeOrigin: true
  },
  '/uploads': {
    target: 'http://localhost:8080',
    changeOrigin: true
  },
  '/ws': {
    target: 'http://localhost:8080',
    ws: true,
    changeOrigin: true
  }
}

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  const isAdminMode = mode === 'admin'
  const packageChunks = [
    ['vue', ['vue', 'vue-router', 'pinia']],
    ['network', ['axios', 'sockjs-client', '@stomp/stompjs']],
    ['markdown', ['marked', 'markdown-it', 'dompurify']],
    ['media', ['html-to-image', 'medium-zoom']],
    ['icons', ['lucide-vue-next']]
  ]

  const isNodeModuleOf = (id, pkg) =>
    id.includes(`/node_modules/${pkg}/`) || id.includes(`\\node_modules\\${pkg}\\`)

  return {
    define: {
      global: 'window'
    },
    build: {
      outDir: isAdminMode ? 'dist-admin' : 'dist-user',
      rollupOptions: {
        output: {
          manualChunks(id) {
            if (!id.includes('node_modules')) return

            for (const [chunkName, packages] of packageChunks) {
              if (packages.some((pkg) => isNodeModuleOf(id, pkg))) {
                return chunkName
              }
            }
          }
        }
      }
    },
    plugins: [
      vue(),
      tailwindcss()
    ],
    server: {
      proxy
    },
    preview: {
      proxy
    }
  }
})
