<script setup lang="ts">
const props = withDefaults(defineProps<{ name: 'book' | 'pencil' | 'star' | 'plane' | 'bulb' | 'trophy' | 'sprout' | 'sun'; size?: number }>(), { size: 28 })
</script>

<template>
  <svg :width="props.size" :height="props.size" viewBox="0 0 24 24" fill="none" stroke="currentColor"
    stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
    <template v-if="name === 'book'">
      <path d="M4.5 5.2A1.7 1.7 0 0 1 6.2 3.5H19v15.8H6.2A1.7 1.7 0 0 0 4.5 21z" />
      <path d="M4.5 19.3c0 .9.8 1.7 1.7 1.7H19" />
      <path d="M8.5 3.5v15.8" />
    </template>
    <template v-else-if="name === 'pencil'">
      <path d="M4.5 19.5l1-3.8L15.8 5.4a1.8 1.8 0 0 1 2.6 0l.4.4a1.8 1.8 0 0 1 0 2.6L8.5 18.6z" />
      <path d="M14.5 6.6l3 3" />
      <path d="M5.5 19.5l4.5-.8" />
    </template>
    <template v-else-if="name === 'star'">
      <path d="M12 3.4l2.4 4.9 5.4.8-3.9 3.8.9 5.4-4.8-2.5-4.8 2.5.9-5.4-3.9-3.8 5.4-.8z" fill="#f6c445" stroke="none" />
      <path d="M12 3.4l2.4 4.9 5.4.8-3.9 3.8.9 5.4-4.8-2.5-4.8 2.5.9-5.4-3.9-3.8 5.4-.8z" stroke="currentColor" fill="none" />
    </template>
    <template v-else-if="name === 'plane'">
      <path d="M20.5 4.5c.2 2.5-1.7 8.5-5.2 12S7.8 20.3 5.3 20.5l-.7-1.2c1.8-.3 3.6-1 5-2.1" />
      <path d="M9.6 17.2c-.4-2.9.3-5.5 1.9-7.7" />
      <path d="M13.5 4.2l4.8 4.8-4.8 2.4-2.4-2.4z" fill="#f6c445" stroke="currentColor" />
    </template>
    <template v-else-if="name === 'bulb'">
      <path d="M9 18.5h6M9.8 21h4.4" />
      <path d="M12 3.5a5.5 5.5 0 0 1 3.7 9.6c-.9.8-1.2 1.7-1.2 2.9v.5h-5v-.5c0-1.2-.3-2.1-1.2-2.9A5.5 5.5 0 0 1 12 3.5z" />
      <path d="M10.5 9.5c.4-.9 1-1.5 2-1.7" />
    </template>
    <template v-else-if="name === 'trophy'">
      <path d="M8 4.5h8v5a4 4 0 0 1-8 0z" />
      <path d="M8 6H5a2 2 0 0 0 2.6 3.6M16 6h3a2 2 0 0 1-2.6 3.6" />
      <path d="M12 13.5V16M8.5 19.5h7M10 16h4l.6 3.5H9.4z" />
      <path d="M12 7.6l.5 1 1 .1-.7.7.2 1-.9-.5-.9.5.2-1-.7-.7 1-.1z" fill="#f6c445" stroke="none" />
    </template>
    <template v-else-if="name === 'sprout'">
      <path d="M12 21v-8" />
      <path d="M12 13c0-4.5 3-8 8-8-.3 5-3.7 8-8 8z" />
      <path d="M12 15.5C9.8 15.5 5 14.4 4 9c3.6-.6 6.6 1.3 8 4" />
      <path d="M6 21h12" />
    </template>
    <template v-else-if="name === 'sun'">
      <circle cx="12" cy="12" r="3.6" fill="#f6c445" stroke="currentColor" />
      <path d="M12 3.5v1.8M12 18.7v1.8M3.5 12h1.8M18.7 12h1.8M6 6l1.3 1.3M16.7 16.7L18 18M18 6l-1.3 1.3M7.3 16.7L6 18" />
    </template>
  </svg>
</template>
