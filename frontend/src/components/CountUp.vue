<script setup lang="ts">
import { ref, watch } from 'vue'

const props = withDefaults(defineProps<{ value: string | number | null; duration?: number }>(), { duration: 700 })

const display = ref('—')
let raf = 0
let from = 0

function parse(value: string | number | null): { num: number | null; suffix: string; decimals: number } {
  if (value == null) return { num: null, suffix: '', decimals: 0 }
  const match = String(value).trim().match(/^(-?\d+\.?\d*)(.*)$/)
  if (!match) return { num: null, suffix: '', decimals: 0 }
  const raw = match[1]
  return { num: Number(raw), suffix: match[2], decimals: raw.includes('.') ? raw.split('.')[1].length : 0 }
}

function animate(value: string | number | null) {
  cancelAnimationFrame(raf)
  const parsed = parse(value)
  if (parsed.num == null) { display.value = value == null ? '—' : String(value); return }
  const target = parsed.num
  const start = performance.now()
  const startValue = from
  const delta = target - startValue
  if (delta === 0) { display.value = String(value); return }
  const step = (now: number) => {
    const t = Math.min(1, (now - start) / props.duration)
    const eased = 1 - Math.pow(1 - t, 3)
    display.value = (startValue + delta * eased).toFixed(parsed.decimals) + parsed.suffix
    if (t < 1) raf = requestAnimationFrame(step)
    else from = target
  }
  raf = requestAnimationFrame(step)
}

watch(() => props.value, animate, { immediate: true })
</script>

<template>
  <span class="count-up" aria-live="off">{{ display }}</span>
</template>
