<script setup lang="ts">
import { computed } from 'vue'

export type BarItem = { label: string; value: number | null; hint?: string }

const props = withDefaults(defineProps<{
  items: BarItem[]
  unit?: string
  max?: number
  height?: number
  rotateLabels?: boolean
}>(), { unit: '%', height: 200, rotateLabels: false })

const chartMax = computed(() => props.max ?? Math.max(1, ...props.items.map(i => i.value ?? 0)))
const slot = computed(() => Math.min(64, Math.max(30, Math.floor(640 / Math.max(1, props.items.length)))))
const width = computed(() => Math.max(300, props.items.length * slot.value))
const innerTop = 24
const innerBottom = computed(() => (props.rotateLabels ? 34 : 14))
const plotHeight = computed(() => props.height - innerTop - innerBottom.value)
const ticks = computed(() => {
  if (chartMax.value <= 8) {
    const list: { y: number; label: string }[] = []
    for (let v = 0; v <= chartMax.value; v++) list.push({ y: innerTop + plotHeight.value * (1 - v / chartMax.value), label: String(v) })
    return list
  }
  return [0, 0.25, 0.5, 0.75, 1].map(t => ({ y: innerTop + plotHeight.value * (1 - t), label: String(Math.round(t * chartMax.value)) }))
})
const barWidth = computed(() => Math.min(38, slot.value * 0.6))

function barY(value: number | null) { return innerTop + plotHeight.value * (1 - (value ?? 0) / chartMax.value) }
function barHeight(value: number | null) { return plotHeight.value * ((value ?? 0) / chartMax.value) }
function barCenterX(index: number) { return width.value * (index + 0.5) / Math.max(1, props.items.length) }
function formatValue(value: number | null) { return value == null ? '—' : `${value}${props.unit}` }
</script>

<template>
  <div v-if="items.length" class="bar-chart">
    <svg :viewBox="`0 0 ${width} ${height}`" class="bar-chart-svg" role="img" :aria-label="`柱状图，共 ${items.length} 项`">
      <defs>
        <linearGradient id="rw-bar-grad" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stop-color="#57e0b5" />
          <stop offset="100%" stop-color="#12a182" />
        </linearGradient>
      </defs>
      <g v-for="t in ticks" :key="t.y">
        <line :x1="0" :x2="width" :y1="t.y" :y2="t.y" class="bar-grid" />
        <text x="4" :y="t.y - 4" class="bar-axis">{{ t.label }}</text>
      </g>
      <g v-for="(item, i) in items" :key="i" class="bar-group">
        <title>{{ item.label }}：{{ formatValue(item.value) }}{{ item.hint ? `（${item.hint}）` : '' }}</title>
        <rect :x="barCenterX(i) - barWidth / 2" :y="barY(item.value)" :width="barWidth" :height="Math.max(0, barHeight(item.value))" rx="5" class="bar-rect" :class="{ 'is-empty': item.value == null }" />
        <text v-if="item.value != null && item.value !== 0" :x="barCenterX(i)" :y="barY(item.value) - 7" class="bar-value" text-anchor="middle">{{ item.value }}{{ unit }}</text>
        <text v-if="rotateLabels" :x="barCenterX(i)" :y="height - 12" class="bar-label" text-anchor="middle"
          :transform="`rotate(-40 ${barCenterX(i)} ${height - 12})`">{{ item.label }}</text>
      </g>
    </svg>
    <div v-if="!rotateLabels" class="bar-labels">
      <div v-for="(item, i) in items" :key="i" class="bar-label-cell" :title="item.label + (item.hint ? `（${item.hint}）` : '')"><span>{{ item.label }}</span></div>
    </div>
  </div>
</template>
