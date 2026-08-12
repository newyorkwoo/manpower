<script setup>
import ServerErrorView from './shared/views/ServerErrorView.vue'
import { fatalError } from './shared/errorBoundary'
</script>

<template>
  <ServerErrorView v-if="fatalError" />
  <router-view v-else />
</template>
