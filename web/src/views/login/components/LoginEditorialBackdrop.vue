<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import type { EditorialThemePalette } from '../loginTheme'

const props = defineProps<{
  palette: EditorialThemePalette
}>()

const canvasRef = ref<HTMLCanvasElement | null>(null)

function drawScene() {
  const canvas = canvasRef.value
  if (!canvas) return
  const ctx = canvas.getContext('2d')
  if (!ctx) return

  const dpr = Math.min(window.devicePixelRatio || 1, 2)
  const w = Math.max(window.innerWidth, 320)
  const h = Math.max(window.innerHeight, 480)
  canvas.width = Math.round(w * dpr)
  canvas.height = Math.round(h * dpr)
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0)

  const sx = w / 1920
  const sy = h / 1080
  const p = props.palette

  // 1. 低饱和建筑天空底色
  const sky = ctx.createLinearGradient(0, 0, w, h)
  sky.addColorStop(0, p.skyTop)
  sky.addColorStop(0.45, p.skyMid)
  sky.addColorStop(0.8, p.skyGlow)
  sky.addColorStop(1, p.skyBot)
  ctx.fillStyle = sky
  ctx.fillRect(0, 0, w, h)

  // 2. 极简现代玻璃幕墙建筑立面（仰拍几何透视）
  function drawTower(pts: [number, number][], cTop: string, cBot: string, mullionCount: number) {
    if (!ctx) return
    const scaled = pts.map(([x, y]) => [x * sx, y * sy] as [number, number])
    ctx.save()
    ctx.beginPath()
    ctx.moveTo(scaled[0][0], scaled[0][1])
    for (let i = 1; i < scaled.length; i++) {
      ctx.lineTo(scaled[i][0], scaled[i][1])
    }
    ctx.closePath()
    const g = ctx.createLinearGradient(scaled[0][0], scaled[0][1], scaled[2][0], scaled[2][1])
    g.addColorStop(0, cTop)
    g.addColorStop(1, cBot)
    ctx.fillStyle = g
    ctx.fill()
    ctx.clip()

    // 竖向与横向金属龙骨线
    ctx.strokeStyle = 'rgba(220, 234, 248, 0.13)'
    ctx.lineWidth = 1.15
    for (let i = 1; i < mullionCount; i++) {
      const t = i / mullionCount
      const x1 = scaled[0][0] + (scaled[1][0] - scaled[0][0]) * t
      const y1 = scaled[0][1] + (scaled[1][1] - scaled[0][1]) * t
      const x2 = scaled[3][0] + (scaled[2][0] - scaled[3][0]) * t
      const y2 = scaled[3][1] + (scaled[2][1] - scaled[3][1]) * t
      ctx.beginPath()
      ctx.moveTo(x1, y1)
      ctx.lineTo(x2, y2)
      ctx.stroke()
    }
    for (let j = 1; j < 18; j++) {
      const t = j / 18
      const x1 = scaled[0][0] + (scaled[3][0] - scaled[0][0]) * t
      const y1 = scaled[0][1] + (scaled[3][1] - scaled[0][1]) * t
      const x2 = scaled[1][0] + (scaled[2][0] - scaled[1][0]) * t
      const y2 = scaled[1][1] + (scaled[2][1] - scaled[1][1]) * t
      ctx.beginPath()
      ctx.moveTo(x1, y1)
      ctx.lineTo(x2, y2)
      ctx.stroke()
    }

    // 幕墙斜向天光反光带
    const sheen = ctx.createLinearGradient(scaled[0][0], scaled[0][1], scaled[2][0], scaled[2][1])
    sheen.addColorStop(0, 'rgba(255, 246, 224, 0.16)')
    sheen.addColorStop(0.35, 'rgba(255, 246, 224, 0.03)')
    sheen.addColorStop(0.7, 'rgba(186, 214, 240, 0.12)')
    sheen.addColorStop(1, 'rgba(12, 22, 36, 0.25)')
    ctx.fillStyle = sheen
    ctx.fillRect(0, 0, w, h)
    ctx.restore()
  }

  drawTower(
    [
      [720, -40],
      [1160, 120],
      [1160, 1120],
      [660, 1120]
    ],
    p.towerBackTop,
    p.towerBackBot,
    14
  )
  drawTower(
    [
      [1160, 120],
      [1640, -60],
      [1740, 1120],
      [1160, 1120]
    ],
    p.towerLitTop,
    p.towerLitBot,
    16
  )
  drawTower(
    [
      [1610, -40],
      [1980, 110],
      [1980, 1120],
      [1700, 1120]
    ],
    p.towerDarkTop,
    p.towerDarkBot,
    8
  )

  // 3. 左下前景极简清水混凝土几何切面
  ctx.save()
  ctx.beginPath()
  ctx.moveTo(-40 * sx, 620 * sy)
  ctx.lineTo(540 * sx, 1120 * sy)
  ctx.lineTo(-40 * sx, 1120 * sy)
  ctx.closePath()
  const concrete = ctx.createLinearGradient(0, 620 * sy, 480 * sx, h)
  concrete.addColorStop(0, p.concreteTop)
  concrete.addColorStop(1, p.concreteBot)
  ctx.fillStyle = concrete
  ctx.fill()
  ctx.beginPath()
  ctx.moveTo(-40 * sx, 620 * sy)
  ctx.lineTo(540 * sx, 1120 * sy)
  ctx.strokeStyle = 'rgba(235, 218, 186, 0.34)'
  ctx.lineWidth = 1.8
  ctx.stroke()
  ctx.restore()

  // 4. 斜射暖金晨光光柱
  ctx.save()
  ctx.globalCompositeOperation = 'screen'
  function drawBeam(x0: number, y0: number, x1: number, y1: number, bw: number, alpha: number) {
    if (!ctx) return
    const grad = ctx.createLinearGradient(x0 * sx, y0 * sy, x1 * sx, y1 * sy)
    grad.addColorStop(0, `rgba(246, 224, 182, ${alpha})`)
    grad.addColorStop(0.55, `rgba(216, 206, 192, ${alpha * 0.45})`)
    grad.addColorStop(1, 'rgba(216, 206, 192, 0)')
    ctx.fillStyle = grad
    ctx.beginPath()
    ctx.moveTo(x0 * sx, y0 * sy)
    ctx.lineTo((x0 + bw) * sx, y0 * sy)
    ctx.lineTo((x1 + bw * 1.45) * sx, y1 * sy)
    ctx.lineTo(x1 * sx, y1 * sy)
    ctx.closePath()
    ctx.fill()
  }
  drawBeam(1260, -20, 480, 1100, 190, 0.19)
  drawBeam(1520, -20, 880, 1100, 110, 0.13)
  drawBeam(960, -20, 260, 1100, 85, 0.08)
  ctx.restore()

  // 5. 左侧自然低反差暗部，确保大字排印对比度清晰
  const leftScrim = ctx.createLinearGradient(0, 0, w * 0.62, 0)
  leftScrim.addColorStop(0, 'rgba(10, 19, 31, 0.78)')
  leftScrim.addColorStop(0.6, 'rgba(13, 24, 39, 0.48)')
  leftScrim.addColorStop(1, 'rgba(13, 24, 39, 0)')
  ctx.fillStyle = leftScrim
  ctx.fillRect(0, 0, w, h)

  // 电影暗角
  const vig = ctx.createRadialGradient(w * 0.55, h * 0.48, Math.min(w, h) * 0.24, w * 0.52, h * 0.5, w * 0.75)
  vig.addColorStop(0, 'rgba(0, 0, 0, 0)')
  vig.addColorStop(1, 'rgba(6, 12, 22, 0.44)')
  ctx.fillStyle = vig
  ctx.fillRect(0, 0, w, h)
}

let resizeTimer = 0
function handleResize() {
  window.clearTimeout(resizeTimer)
  resizeTimer = window.setTimeout(drawScene, 80)
}

onMounted(() => {
  drawScene()
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.clearTimeout(resizeTimer)
  window.removeEventListener('resize', handleResize)
})
</script>

<template>
  <div class="editorial-backdrop" aria-hidden="true">
    <canvas ref="canvasRef" class="arch-canvas" />
    <div class="film-grain" />
  </div>
</template>

<style lang="scss" scoped>
.editorial-backdrop {
  position: fixed;
  inset: 0;
  z-index: 0;
  pointer-events: none;
  overflow: hidden;
}

.arch-canvas {
  display: block;
  width: 100%;
  height: 100%;
}

.film-grain {
  position: absolute;
  inset: 0;
  opacity: 0.14;
  mix-blend-mode: overlay;
  background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='180' height='180'%3E%3Cfilter id='g'%3E%3CfeTurbulence type='fractalNoise' baseFrequency='0.95' numOctaves='2' stitchTiles='stitch'/%3E%3CfeColorMatrix type='saturate' values='0'/%3E%3C/filter%3E%3Crect width='180' height='180' filter='url(%23g)'/%3E%3C/svg%3E");
}
</style>
