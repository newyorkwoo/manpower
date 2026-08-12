<script setup>
defineProps({
  status: { type: String, required: true },
  labels: { type: Object, required: true },
  badgeClasses: { type: Object, required: true },
})
</script>

<template>
  <span class="badge" :class="badgeClasses[status]">{{ labels[status] || status }}</span>
</template>
