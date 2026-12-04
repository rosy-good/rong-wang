<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(defineProps<{ percent: number; size?: number }>(), { size: 150 })

const clamped = computed(() => Math.min(100, Math.max(0, props.percent)))
const radius = computed(() => (props.size - 12) / 2)
const circumference = computed(() => 2 * Math.PI * radius.value)
const offset = computed(() => circumference.value * (1 - clamped.value / 100))
</script>

<template>
  <div class="progress-ring" :style="{ width: `${size}px`, height: `${size}px` }">
    <svg :width="size" :height="size" :viewBox="`0 0 ${size} ${size}`" role="img" aria-label="答题进度">
      <defs>
        <linearGradient id="rw-ring-grad" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stop-color="#f6c445" />
          <stop offset="100%" stop-color="#12a182" />
        </linearGradient>
      </defs>
      <circle class="ring-bg" :cx="size / 2" :cy="size / 2" :r="radius" fill="none" stroke-width="11" />
      <circle class="ring-fill" :cx="size / 2" :cy="size / 2" :r="radius" fill="none" stroke-width="11" stroke-linecap="round"
        :stroke-dasharray="circumference" :stroke-dashoffset="offset" :transform="`rotate(-90 ${size / 2} ${size / 2})`" />
    </svg>
    <div class="ring-label"><strong>{{ percent }}%</strong><small>已完成</small></div>
  </div>
</template>
